package helium314.keyboard.latin.sequence;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SequenceImageRepository {
    public static final String TARGET_WHATSAPP = "whatsapp";
    public static final String TARGET_ARATTAI = "arattai";
    public static final String TARGET_CHART = "chart";

    private static final String PREFS_NAME = "sequence_shortcuts_prefs";
    private static final String KEY_PRESET_TEXT = "preset_text";
    private static final String KEY_PRESET_TEXT_TWO = "preset_text_two";
    private static final String KEY_BUNDLED_NORMAL_QR = "bundled_normal_qr_color_v2";
    private static final String KEY_BUNDLED_BUSINESS_QR = "bundled_business_qr_v1";
    private static final String KEY_BUNDLED_CHART_POSTER = "bundled_chart_poster_v4";
    private static final String KEY_DEDUP_QR = "dedup_qr_v1";
    private static final String KEY_B_AUTO_MODE = "b_auto_mode";
    private static final String KEY_B_FIXED_IMAGE = "b_fixed_image_name";
    private static final String KEY_LAST_SYNC_TS = "qr_last_sync_ts";
    private static final String KEY_SYNC_ALL_PHONES = "sync_all_phones_enabled";
    private static final String KEY_SYNC_DEFAULT_ON = "sync_all_phones_default_on_v2";
    private static final String BUNDLED_NORMAL_ASSET_DIR = "normal_qr";
    private static final String BUNDLED_BUSINESS_ASSET_DIR = "business_qr";
    private static final String BUNDLED_CHART_ASSET_DIR = "chart_posters";
    private static final String IMAGE_DIR = "sequence_images";

    private final Context appContext;
    private final SharedPreferences prefs;
    private final File imageDir;

    public SequenceImageRepository(Context context) {
        this.appContext = context.getApplicationContext();
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        imageDir = new File(appContext.getFilesDir(), IMAGE_DIR);
        if (!imageDir.exists()) {
            imageDir.mkdirs();
        }
        seedBundledNormalImagesIfNeeded(appContext);
        seedBundledBusinessImagesIfNeeded(appContext);
        seedBundledChartImagesIfNeeded(appContext);
        deduplicateAllTargetsIfNeeded();
        if (!prefs.getBoolean(KEY_SYNC_DEFAULT_ON, false)) {
            prefs.edit().putBoolean(KEY_SYNC_ALL_PHONES, true).putBoolean(KEY_SYNC_DEFAULT_ON, true).apply();
        }
        QrSyncClient.ensureListenerStarted(this, null);
    }

    public File getArQrFile() {
        File destFile = new File(imageDir, "ar_enterprises_qr.jpg");
        if (destFile.exists() && destFile.length() > 0L) {
            return destFile;
        }
        try (InputStream in = appContext.getAssets().open("ar_qr/ar_enterprises_qr.jpg");
             OutputStream out = new FileOutputStream(destFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return destFile;
        } catch (IOException ignored) {
            return null;
        }
    }

    private void seedBundledNormalImagesIfNeeded(Context appContext) {
        if (prefs.getBoolean(KEY_BUNDLED_NORMAL_QR, false)) {
            return;
        }
        try {
            String[] assetFiles = appContext.getAssets().list(BUNDLED_NORMAL_ASSET_DIR);
            if (assetFiles == null || assetFiles.length == 0) {
                return;
            }
            Arrays.sort(assetFiles);
            clearTarget(TARGET_ARATTAI);
            List<String> importedNames = new ArrayList<>();
            byte[] buffer = new byte[8192];
            for (String assetName : assetFiles) {
                String destName = "n_" + assetName;
                File destFile = new File(imageDir, destName);
                try (InputStream in = appContext.getAssets().open(BUNDLED_NORMAL_ASSET_DIR + "/" + assetName);
                     OutputStream out = new FileOutputStream(destFile)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                    importedNames.add(destName);
                }
            }
            if (!importedNames.isEmpty()) {
                saveImageNames(TARGET_ARATTAI, importedNames);
                setCurrentIndex(TARGET_ARATTAI, 0);
                prefs.edit().putBoolean(KEY_BUNDLED_NORMAL_QR, true).apply();
            }
        } catch (IOException ignored) {
        }
    }

    private void seedBundledBusinessImagesIfNeeded(Context appContext) {
        if (prefs.getBoolean(KEY_BUNDLED_BUSINESS_QR, false)) {
            return;
        }
        try {
            String[] assetFiles = appContext.getAssets().list(BUNDLED_BUSINESS_ASSET_DIR);
            if (assetFiles == null || assetFiles.length == 0) {
                return;
            }
            Arrays.sort(assetFiles);
            List<String> existing = new ArrayList<>(getImageNames(TARGET_WHATSAPP));
            List<String> importedNames = new ArrayList<>();
            byte[] buffer = new byte[8192];
            for (String assetName : assetFiles) {
                String destName = "b_" + assetName;
                if (existing.contains(destName)) {
                    continue;
                }
                File destFile = new File(imageDir, destName);
                try (InputStream in = appContext.getAssets().open(BUNDLED_BUSINESS_ASSET_DIR + "/" + assetName);
                     OutputStream out = new FileOutputStream(destFile)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                    importedNames.add(destName);
                }
            }
            if (!importedNames.isEmpty()) {
                addImages(TARGET_WHATSAPP, importedNames);
            }
            prefs.edit().putBoolean(KEY_BUNDLED_BUSINESS_QR, true).apply();
        } catch (IOException ignored) {
        }
    }

    private void seedBundledChartImagesIfNeeded(Context appContext) {
        if (prefs.getBoolean(KEY_BUNDLED_CHART_POSTER, false)) {
            return;
        }
        try {
            String[] assetFiles = appContext.getAssets().list(BUNDLED_CHART_ASSET_DIR);
            if (assetFiles == null || assetFiles.length == 0) {
                return;
            }
            Arrays.sort(assetFiles);
            clearTarget(TARGET_CHART);
            List<String> existing = new ArrayList<>(getImageNames(TARGET_CHART));
            List<String> importedNames = new ArrayList<>();
            byte[] buffer = new byte[8192];
            for (String assetName : assetFiles) {
                String destName = "c_" + assetName;
                if (existing.contains(destName)) {
                    continue;
                }
                File destFile = new File(imageDir, destName);
                try (InputStream in = appContext.getAssets().open(BUNDLED_CHART_ASSET_DIR + "/" + assetName);
                     OutputStream out = new FileOutputStream(destFile)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                    importedNames.add(destName);
                }
            }
            if (!importedNames.isEmpty()) {
                addImages(TARGET_CHART, importedNames);
            }
            prefs.edit().putBoolean(KEY_BUNDLED_CHART_POSTER, true).apply();
        } catch (IOException ignored) {
        }
    }

    private void deduplicateAllTargetsIfNeeded() {
        if (prefs.getBoolean(KEY_DEDUP_QR, false)) {
            return;
        }
        String[] targets = new String[]{TARGET_WHATSAPP, TARGET_ARATTAI, TARGET_CHART};
        for (String target : targets) {
            List<String> names = getImageNames(target);
            if (names.size() <= 1) continue;
            Set<String> seenHashes = new HashSet<>();
            List<String> uniqueNames = new ArrayList<>();
            boolean changed = false;
            for (String name : names) {
                File f = new File(imageDir, name);
                if (!f.exists()) {
                    changed = true;
                    continue;
                }
                String md5 = computeMd5(f);
                if (md5 != null && seenHashes.contains(md5)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                    changed = true;
                } else {
                    if (md5 != null) seenHashes.add(md5);
                    uniqueNames.add(name);
                }
            }
            if (changed) {
                saveImageNames(target, uniqueNames);
            }
        }
        prefs.edit().putBoolean(KEY_DEDUP_QR, true).apply();
    }

    private String computeMd5(File file) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] buf = new byte[8192];
            try (InputStream in = new FileInputStream(file)) {
                int r;
                while ((r = in.read(buf)) != -1) {
                    md.update(buf, 0, r);
                }
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public File getImageDir() {
        return imageDir;
    }

    public List<String> getImageNames(String target) {
        String raw = prefs.getString(imagesKey(target), "[]");
        try {
            JSONArray array = new JSONArray(raw);
            List<String> results = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                results.add(array.getString(i));
            }
            return results;
        } catch (JSONException e) {
            return new ArrayList<>();
        }
    }

    public void saveImageNames(String target, List<String> imageNames) {
        JSONArray array = new JSONArray();
        for (String imageName : imageNames) {
            array.put(imageName);
        }
        prefs.edit().putString(imagesKey(target), array.toString()).apply();

        int currentIndex = getCurrentIndex(target);
        if (currentIndex > imageNames.size()) {
            setCurrentIndex(target, imageNames.size());
        }
    }

    public void addImages(String target, List<String> newNames) {
        List<String> merged = new ArrayList<>(getImageNames(target));
        merged.addAll(newNames);
        saveImageNames(target, merged);
    }

    public boolean removeImage(String target, String imageName) {
        List<String> names = new ArrayList<>(getImageNames(target));
        int removeIndex = names.indexOf(imageName);
        if (removeIndex < 0) {
            return false;
        }

        names.remove(removeIndex);
        File file = new File(imageDir, imageName);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }

        int currentIndex = getCurrentIndex(target);
        if (removeIndex < currentIndex) {
            currentIndex--;
        } else if (removeIndex == currentIndex && currentIndex >= names.size()) {
            currentIndex = Math.max(0, names.size() - 1);
        }

        saveImageNames(target, names);
        setCurrentIndex(target, Math.max(currentIndex, 0));
        return true;
    }

    public int getCurrentIndex(String target) {
        int imageCount = getImageNames(target).size();
        int index = prefs.getInt(indexKey(target), 0);
        if (index < 0) {
            return 0;
        }
        return Math.min(index, imageCount);
    }

    public void setCurrentIndex(String target, int index) {
        prefs.edit().putInt(indexKey(target), Math.max(index, 0)).apply();
    }

    public void resetAllSequences() {
        setCurrentIndex(TARGET_WHATSAPP, 0);
        setCurrentIndex(TARGET_ARATTAI, 0);
        setCurrentIndex(TARGET_CHART, 0);
    }

    public String getPresetText() {
        return prefs.getString(KEY_PRESET_TEXT, "");
    }

    public void setPresetText(String presetText) {
        prefs.edit().putString(KEY_PRESET_TEXT, presetText == null ? "" : presetText).apply();
    }

    public String getPresetTextTwo() {
        return prefs.getString(KEY_PRESET_TEXT_TWO, "");
    }

    public void setPresetTextTwo(String presetText) {
        prefs.edit().putString(KEY_PRESET_TEXT_TWO, presetText == null ? "" : presetText).apply();
    }

    public int getRemainingCount(String target) {
        return Math.max(getImageNames(target).size() - getCurrentIndex(target), 0);
    }

    public boolean isBAutoMode() {
        return prefs.getBoolean(KEY_B_AUTO_MODE, true);
    }

    public boolean isSyncAllPhonesEnabled() {
        return prefs.getBoolean(KEY_SYNC_ALL_PHONES, true);
    }

    public void setSyncAllPhonesEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SYNC_ALL_PHONES, enabled).apply();
        if (enabled) {
            publishCurrentBStateToAllPhones();
        }
    }

    public void publishCurrentBStateToAllPhones() {
        long ts = System.currentTimeMillis();
        prefs.edit().putLong(KEY_LAST_SYNC_TS, ts).apply();
        String fixed = getFixedBImageName();
        if (isBAutoMode() || fixed == null) {
            QrSyncClient.publishState("auto", "", "", ts);
        } else {
            String md5 = computeMd5(new File(imageDir, fixed));
            QrSyncClient.publishState("fix", md5, fixed, ts);
        }
    }

    public void setBAutoMode(boolean auto) {
        long ts = System.currentTimeMillis();
        prefs.edit().putBoolean(KEY_B_AUTO_MODE, auto).putLong(KEY_LAST_SYNC_TS, ts).apply();
        if (isSyncAllPhonesEnabled()) {
            if (auto) {
                QrSyncClient.publishState("auto", "", "", ts);
            } else {
                String fixed = getFixedBImageName();
                if (fixed != null) {
                    String md5 = computeMd5(new File(imageDir, fixed));
                    QrSyncClient.publishState("fix", md5, fixed, ts);
                }
            }
        }
    }

    public String getFixedBImageName() {
        String fixed = prefs.getString(KEY_B_FIXED_IMAGE, null);
        if (fixed == null || fixed.isEmpty()) {
            return null;
        }
        List<String> names = getImageNames(TARGET_WHATSAPP);
        return names.contains(fixed) ? fixed : null;
    }

    public void setFixedBImageName(String imageName) {
        long ts = System.currentTimeMillis();
        if (imageName == null || imageName.isEmpty()) {
            prefs.edit().remove(KEY_B_FIXED_IMAGE).putBoolean(KEY_B_AUTO_MODE, true).putLong(KEY_LAST_SYNC_TS, ts).apply();
            if (isSyncAllPhonesEnabled()) {
                QrSyncClient.publishState("auto", "", "", ts);
            }
        } else {
            prefs.edit().putString(KEY_B_FIXED_IMAGE, imageName).putBoolean(KEY_B_AUTO_MODE, false).putLong(KEY_LAST_SYNC_TS, ts).apply();
            if (isSyncAllPhonesEnabled()) {
                String md5 = computeMd5(new File(imageDir, imageName));
                QrSyncClient.publishState("fix", md5, imageName, ts);
            }
        }
    }

    public long getLastSyncTs() {
        return prefs.getLong(KEY_LAST_SYNC_TS, 0L);
    }

    public void setBAutoModeFromSync(boolean auto, long ts) {
        prefs.edit().putBoolean(KEY_B_AUTO_MODE, auto).putLong(KEY_LAST_SYNC_TS, ts).apply();
    }

    public void setFixedBImageFromSync(String imageName, long ts) {
        if (imageName == null || imageName.isEmpty()) return;
        prefs.edit().putString(KEY_B_FIXED_IMAGE, imageName).putBoolean(KEY_B_AUTO_MODE, false).putLong(KEY_LAST_SYNC_TS, ts).apply();
    }

    public String findWhatsAppImageByMd5OrName(String md5, String name) {
        List<String> names = getImageNames(TARGET_WHATSAPP);
        if (md5 != null && !md5.isEmpty()) {
            for (String n : names) {
                String m = computeMd5(new File(imageDir, n));
                if (md5.equalsIgnoreCase(m)) {
                    return n;
                }
            }
        }
        if (name != null && !name.isEmpty() && names.contains(name)) {
            return name;
        }
        return null;
    }

    public File getNextImageFile(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            return null;
        }
        if (TARGET_WHATSAPP.equals(target) && !isBAutoMode()) {
            String fixed = getFixedBImageName();
            if (fixed != null) {
                return new File(imageDir, fixed);
            }
        }
        int index = getNormalizedIndex(target, names.size());
        return new File(imageDir, names.get(index));
    }

    public void clearTarget(String target) {
        List<String> names = getImageNames(target);
        for (String name : names) {
            File file = new File(imageDir, name);
            if (file.exists()) {
                file.delete();
            }
        }
        SharedPreferences.Editor editor = prefs.edit()
                .putString(imagesKey(target), "[]")
                .putInt(indexKey(target), 0);
        if (TARGET_WHATSAPP.equals(target)) {
            editor.remove(KEY_B_FIXED_IMAGE).putBoolean(KEY_B_AUTO_MODE, true);
        }
        editor.apply();
    }

    public void clearAll() {
        clearTarget(TARGET_WHATSAPP);
        clearTarget(TARGET_ARATTAI);
        clearTarget(TARGET_CHART);
    }

    public void advanceLooping(String target) {
        if (TARGET_WHATSAPP.equals(target) && !isBAutoMode() && getFixedBImageName() != null) {
            return;
        }
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            setCurrentIndex(target, 0);
            return;
        }
        int nextIndex = (getNormalizedIndex(target, names.size()) + 1) % names.size();
        setCurrentIndex(target, nextIndex);
    }

    public List<String> getDisplayRows(String target, String label) {
        List<String> rows = new ArrayList<>();
        List<String> names = getImageNames(target);
        int currentIndex = getCurrentIndex(target);
        for (int i = 0; i < names.size(); i++) {
            String state = i < currentIndex ? "sent" : (i == currentIndex ? "next" : "queued");
            rows.add(label + " " + (i + 1) + ". " + names.get(i) + " (" + state + ")");
        }
        return rows;
    }

    private String imagesKey(String target) {
        return target + "_images";
    }

    private String indexKey(String target) {
        return target + "_index";
    }

    private int getNormalizedIndex(String target, int size) {
        if (size <= 0) {
            return 0;
        }
        int index = prefs.getInt(indexKey(target), 0);
        if (index < 0) {
            return 0;
        }
        return index % size;
    }
}
