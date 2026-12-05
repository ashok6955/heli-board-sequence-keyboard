package helium314.keyboard.latin.sequence;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Stamps Business / Normal / AR QR images with the Sunny Khaiwal official header,
 * tilted blue-ink Mohar (9654080647), and 24-hour validity badge without touching QR dots.
 */
public final class QrBrandStamper {

    private static final String STAMP_VERSION = "v1";

    private QrBrandStamper() {}

    public static File stampIfQrTarget(Context context, File srcFile, String target) {
        if (context == null || srcFile == null || !srcFile.exists()) return srcFile;
        boolean isQrTarget = SequenceImageRepository.TARGET_WHATSAPP.equals(target)
                || SequenceImageRepository.TARGET_ARATTAI.equals(target)
                || SequenceImageRepository.TARGET_AR_QR.equals(target);
        if (!isQrTarget) return srcFile;

        try {
            File cacheDir = new File(context.getCacheDir(), "stamped_qr_" + STAMP_VERSION);
            if (!cacheDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                cacheDir.mkdirs();
            }
            File outFile = new File(cacheDir, srcFile.getName() + ".jpg");
            if (outFile.exists() && outFile.lastModified() >= srcFile.lastModified() && outFile.length() > 1024) {
                return outFile;
            }

            Bitmap orig = BitmapFactory.decodeFile(srcFile.getAbsolutePath());
            if (orig == null) return srcFile;

            int w = orig.getWidth();
            int h = orig.getHeight();
            Bitmap outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(outBmp);
            canvas.drawBitmap(orig, 0f, 0f, null);
            orig.recycle();

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float topH = h * 0.117f;
            float botH = h * 0.055f;

            // 1. Clean white cover over "Sent #X" header & bottom strip
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            canvas.drawRect(0f, 0f, w, topH, p);
            canvas.drawRect(0f, h - botH, w, h, p);

            // 2. Top Brand Header: SUNNY KHAIWAL + Phone Pill + 24H line
            Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
            textP.setTextAlign(Paint.Align.CENTER);
            textP.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            textP.setColor(Color.rgb(15, 23, 42));
            textP.setTextSize(w * 0.050f);
            drawCenteredText(canvas, "SUNNY KHAIWAL", w * 0.5f, topH * 0.27f, textP);

            float pillW = w * 0.48f;
            float pillH = topH * 0.28f;
            float pillLeft = (w - pillW) * 0.5f;
            float pillTop = topH * 0.47f;
            RectF pillRect = new RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH);

            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.rgb(240, 253, 250));
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, w * 0.0028f));
            p.setColor(Color.rgb(13, 148, 136));
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, p);

            textP.setColor(Color.rgb(13, 148, 136));
            textP.setTextSize(w * 0.028f);
            drawCenteredText(canvas, "CALL / WA: 96540 80647", w * 0.5f, pillRect.centerY(), textP);

            textP.setColor(Color.rgb(190, 18, 60));
            textP.setTextSize(w * 0.021f);
            drawCenteredText(canvas, "THIS QR USE ONLY 24 HOURS", w * 0.5f, topH * 0.88f, textP);

            // 3. Tilted Blue Ink Mohar / Stamp on Top-Right Margin (never touches QR dots)
            canvas.save();
            canvas.translate(w * 0.835f, h * 0.20f);
            canvas.rotate(-16f);

            float r = w * 0.084f;
            int inkColor = Color.argb(225, 29, 78, 216);

            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb(26, 29, 78, 216));
            canvas.drawCircle(0f, 0f, r, p);

            p.setStyle(Paint.Style.STROKE);
            p.setColor(inkColor);
            p.setStrokeWidth(Math.max(3f, w * 0.0045f));
            canvas.drawCircle(0f, 0f, r, p);

            float r2 = r * 0.86f;
            p.setStrokeWidth(Math.max(1.5f, w * 0.0020f));
            p.setPathEffect(new DashPathEffect(new float[]{6f, 4f}, 0f));
            canvas.drawCircle(0f, 0f, r2, p);
            p.setPathEffect(null);

            float lx = r * 0.75f;
            float ly = r * 0.26f;
            canvas.drawLine(-lx, -ly, lx, -ly, p);
            canvas.drawLine(-lx, ly, lx, ly, p);

            textP.setColor(inkColor);
            textP.setTextSize(w * 0.016f);
            drawCenteredText(canvas, "\u2605 SUNNY \u2605", 0f, -r2 * 0.56f, textP);
            textP.setTextSize(w * 0.021f);
            drawCenteredText(canvas, "KHAIWAL", 0f, 0f, textP);
            textP.setTextSize(w * 0.015f);
            drawCenteredText(canvas, "9654080647", 0f, r2 * 0.54f, textP);
            canvas.restore();

            // 4. Bottom 24H Validity Pill
            float bPillW = w * 0.68f;
            float bPillH = botH * 0.64f;
            float bPillLeft = (w - bPillW) * 0.5f;
            float bPillTop = (h - botH) + (botH - bPillH) * 0.5f;
            RectF bRect = new RectF(bPillLeft, bPillTop, bPillLeft + bPillW, bPillTop + bPillH);

            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.rgb(255, 241, 242));
            canvas.drawRoundRect(bRect, bPillH * 0.5f, bPillH * 0.5f, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, w * 0.0022f));
            p.setColor(Color.rgb(244, 63, 94));
            canvas.drawRoundRect(bRect, bPillH * 0.5f, bPillH * 0.5f, p);

            textP.setColor(Color.rgb(190, 18, 60));
            textP.setTextSize(w * 0.023f);
            drawCenteredText(canvas, "THIS QR USE ONLY 24 HOURS", w * 0.5f, bRect.centerY(), textP);

            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                outBmp.compress(Bitmap.CompressFormat.JPEG, 94, fos);
                fos.flush();
            }
            outBmp.recycle();
            return outFile;
        } catch (Throwable ignored) {
            return srcFile;
        }
    }

    private static void drawCenteredText(Canvas canvas, String text, float cx, float cy, Paint paint) {
        Paint.FontMetrics fm = paint.getFontMetrics();
        float y = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(text, cx, y, paint);
    }
}
