package helium314.keyboard.latin.sequence;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.content.ClipDescription;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.MimeTypeMap;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.inputmethod.InputConnectionCompat;
import androidx.core.view.inputmethod.InputContentInfoCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.nityam.imagesequencekeyboard.CloudSyncManager;
import helium314.keyboard.latin.LatinIME;
import helium314.keyboard.latin.R;

public class SequenceShortcutController {
    private static final String PACKAGE_WHATSAPP = "com.whatsapp";
    private static final String PACKAGE_ARATTAI = "com.zoho.chat";

    private final LatinIME ime;
    private final SequenceImageRepository repository;
    private final CloudSyncManager cloudSync;
    private final ExecutorService cloudExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private View boundRoot;

    public SequenceShortcutController(LatinIME ime) {
        this.ime = ime;
        this.repository = new SequenceImageRepository(ime);
        // The prior My Keyboard update stored this session under the same package, so it reconnects silently.
        this.cloudSync = new CloudSyncManager(ime);
    }

    public void bind(View root) {
        boundRoot = root;
        bindClick(root, R.id.sequenceShortcutWhatsapp, () -> sendNextImage(SequenceImageRepository.TARGET_WHATSAPP, PACKAGE_WHATSAPP));
        bindClick(root, R.id.sequenceShortcutArattai, () -> sendNextImage(SequenceImageRepository.TARGET_ARATTAI, PACKAGE_ARATTAI));
        bindClick(root, R.id.sequenceShortcutText, () -> insertPresetText(repository.getPresetText(), R.string.sequence_no_preset_saved));
        bindClick(root, R.id.sequenceShortcutTextTwo, () -> insertPresetText(repository.getPresetTextTwo(), R.string.sequence_no_preset_two_saved));
        bindClick(root, R.id.sequenceShortcutChart, () -> sendNextImage(SequenceImageRepository.TARGET_CHART, null));
        updateStatus(root);
    }

    private void bindClick(View root, int id, Runnable action) {
        View target = root.findViewById(id);
        if (target != null) {
            target.setOnClickListener(v -> action.run());
        }
    }

    private void insertPresetText(String text, int emptyMessageRes) {
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(ime, emptyMessageRes, Toast.LENGTH_SHORT).show();
            return;
        }
        InputConnection inputConnection = ime.getCurrentInputConnection();
        if (inputConnection == null) {
            Toast.makeText(ime, R.string.sequence_editor_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        inputConnection.commitText(text, 1);
    }

    private void sendNextImage(String target, String packageName) {
        if (cloudSync.isSignedIn()) {
            cloudExecutor.execute(() -> {
                try {
                    CloudSyncManager.CloudImage cloudImage = cloudSync.reserveNext(target, repository.getImageDir());
                    File image = new File(repository.getImageDir(), cloudImage.fileName());
                    mainHandler.post(() -> deliverImage(image, target, packageName, cloudImage.reservationId));
                } catch (Exception ignored) {
                    mainHandler.post(() -> deliverImage(repository.getNextImageFile(target), target, packageName, 0));
                }
            });
            return;
        }
        deliverImage(repository.getNextImageFile(target), target, packageName, 0);
    }

    private void deliverImage(File imageFile, String target, String packageName, long reservationId) {
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(ime, ime.getString(R.string.sequence_no_more_images_for_target, targetLabel(target)), Toast.LENGTH_SHORT).show();
            return;
        }

        InputConnection inputConnection = ime.getCurrentInputConnection();
        EditorInfo editorInfo = ime.getCurrentInputEditorInfo();
        int displayNumber = repository.getNextImageDisplayNumber(target);
        File outboundFile = prepareOutboundFile(imageFile, packageName, displayNumber);
        if (outboundFile == null || !outboundFile.exists()) {
            outboundFile = imageFile;
        }
        String extension = MimeTypeMap.getFileExtensionFromUrl(outboundFile.getName());
        String mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension == null ? "" : extension.toLowerCase());
        if (mimeType == null) {
            mimeType = "image/*";
        }

        Uri contentUri = FileProvider.getUriForFile(ime, ime.getPackageName() + ".sequenceprovider", outboundFile);
        boolean committed = false;

        if (inputConnection != null && editorInfo != null) {
            ClipDescription description = new ClipDescription(outboundFile.getName(), new String[]{mimeType});
            InputContentInfoCompat info = new InputContentInfoCompat(contentUri, description, null);
            committed = InputConnectionCompat.commitContent(
                    inputConnection,
                    editorInfo,
                    info,
                    InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                    new Bundle()
            );
        }

        if (!committed) {
            committed = launchShareFlow(contentUri, mimeType, packageName, targetLabel(target));
        }

        if (!committed) {
            Toast.makeText(ime, R.string.sequence_target_not_supported, Toast.LENGTH_LONG).show();
            return;
        }

        if (reservationId > 0) {
            cloudExecutor.execute(() -> {
                try {
                    cloudSync.markHandedOff(reservationId);
                } catch (Exception ignored) {
                    // The reservation remains server-side and cannot be selected again in this round.
                }
            });
        } else {
            repository.advanceLooping(target);
        }
        if (boundRoot != null) {
            updateStatus(boundRoot);
        }
        Toast.makeText(ime, ime.getString(R.string.sequence_image_sent_to_target, targetLabel(target)), Toast.LENGTH_SHORT).show();
    }

    private File prepareOutboundFile(File imageFile, String packageName, int displayNumber) {
        try {
            Bitmap source = BitmapFactory.decodeFile(imageFile.getAbsolutePath());
            if (source == null) {
                return imageFile;
            }

            float density = ime.getResources().getDisplayMetrics().density;
            int headerHeight = Math.round(56f * density);
            int targetWidth = source.getWidth();
            int targetHeight = source.getHeight() + headerHeight;
            if (PACKAGE_WHATSAPP.equals(packageName)) {
                targetWidth = 1080;
                targetHeight = 1920;
            }
            Bitmap flattened = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(flattened);
            canvas.drawColor(Color.WHITE);

            int imageAreaHeight = targetHeight - headerHeight;
            float scale = Math.min((float) targetWidth / source.getWidth(), (float) imageAreaHeight / source.getHeight());
            int drawWidth = Math.round(source.getWidth() * scale);
            int drawHeight = Math.round(source.getHeight() * scale);
            int left = (targetWidth - drawWidth) / 2;
            int top = headerHeight + Math.max(0, (imageAreaHeight - drawHeight) / 2);
            Rect destination = new Rect(left, top, left + drawWidth, top + drawHeight);
            canvas.drawBitmap(source, null, destination, null);
            drawSequenceNumber(canvas, displayNumber, targetWidth, headerHeight);

            File sendDir = new File(ime.getCacheDir(), "sequence_send");
            if (!sendDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                sendDir.mkdirs();
            }
            File outputFile = new File(sendDir, imageFile.getName().replaceAll("\\.[^.]+$", "") + "_send.jpg");
            try (FileOutputStream outputStream = new FileOutputStream(outputFile)) {
                flattened.compress(Bitmap.CompressFormat.JPEG, 100, outputStream);
            }

            source.recycle();
            flattened.recycle();
            return outputFile;
        } catch (Exception e) {
            return imageFile;
        }
    }

    private void drawSequenceNumber(Canvas canvas, int displayNumber, int width, int headerHeight) {
        if (displayNumber <= 0) {
            return;
        }

        float density = ime.getResources().getDisplayMetrics().density;
        float circleRadius = 18f * density;
        float margin = 14f * density;
        float cx = width - margin - circleRadius;
        float cy = headerHeight / 2f;

        Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        circlePaint.setColor(Color.parseColor("#1E88E5"));
        circlePaint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, circleRadius, circlePaint);

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setColor(Color.WHITE);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f * density);
        canvas.drawCircle(cx, cy, circleRadius, borderPaint);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextSize(16f * density);
        float textY = cy - ((textPaint.descent() + textPaint.ascent()) / 2f);
        canvas.drawText(String.valueOf(displayNumber), cx, textY, textPaint);

        Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(Color.parseColor("#333333"));
        labelPaint.setTextAlign(Paint.Align.LEFT);
        labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        labelPaint.setTextSize(14f * density);
        float labelX = margin;
        float labelY = cy - ((labelPaint.descent() + labelPaint.ascent()) / 2f);
        canvas.drawText("Sent #" + displayNumber, labelX, labelY, labelPaint);
    }

    private boolean launchShareFlow(Uri contentUri, String mimeType, String packageName, String label) {
        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(mimeType);
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (packageName != null) {
                shareIntent.setPackage(packageName);
            }

            Intent launchIntent = shareIntent;
            if (packageName == null) {
                launchIntent = Intent.createChooser(shareIntent, ime.getString(R.string.sequence_share_image_to, label));
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            ime.startActivity(launchIntent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void updateStatus(View root) {
        TextView status = root.findViewById(R.id.sequenceShortcutStatus);
        if (status != null) {
            int w = repository.getImageNames(SequenceImageRepository.TARGET_WHATSAPP).size();
            int a = repository.getImageNames(SequenceImageRepository.TARGET_ARATTAI).size();
            int c = repository.getImageNames(SequenceImageRepository.TARGET_CHART).size();
            status.setText(ime.getString(R.string.sequence_keyboard_backend_status, w, a, c));
        }
    }

    private String targetLabel(String target) {
        if (SequenceImageRepository.TARGET_ARATTAI.equals(target)) {
            return ime.getString(R.string.sequence_arattai_label);
        }
        if (SequenceImageRepository.TARGET_CHART.equals(target)) {
            return ime.getString(R.string.sequence_chart_label);
        }
        return ime.getString(R.string.sequence_whatsapp_label);
    }
}
