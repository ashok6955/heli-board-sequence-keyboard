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
    public static final String TARGET_AR_QR = "ar_qr";
    public static final String TARGET_H2H = "hand_to_hand";
    public static final String TARGET_MORNING = "morning";
    public static final String TARGET_A = "extra_a";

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
    private static final String KEY_LAST_TEXTS_SYNC_TS = "kb_texts_sync_ts";
    private static final String KEY_LAST_ST_SYNC_TS = "kb_st_sync_ts";
    private static final String KEY_LAST_AR_SYNC_TS = "kb_ar_sync_ts";
    private static final String KEY_LAST_CC_SYNC_TS = "kb_cc_sync_ts";
    private static final String KEY_STATUS_TEXTS_JSON = "kb_status_texts_json";
    private static final String KEY_CC_SELECTED_JSON = "kb_cc_selected_json";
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
        restoreBundledBusinessHdFilesIfNeeded(appContext);
        seedBundledChartImagesIfNeeded(appContext);
        seedBundledArQrIfNeeded();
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

    public void resetArQrToDefault(boolean pushToFirebase) {
        File destFile = new File(imageDir, "ar_enterprises_qr.jpg");
        if (destFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            destFile.delete();
        }
        File restored = getArQrFile();
        if (pushToFirebase) {
            long ts = System.currentTimeMillis();
            prefs.edit().putLong(KEY_LAST_AR_SYNC_TS, ts).apply();
            QrSyncClient.publishArQr(appContext, restored, ts);
        }
    }

    public void publishArQrToAllPhones() {
        long ts = System.currentTimeMillis();
        prefs.edit().putLong(KEY_LAST_AR_SYNC_TS, ts).apply();
        QrSyncClient.publishArQr(appContext, getArQrFile(), ts);
    }

    public long getLastArQrSyncTs() {
        return prefs.getLong(KEY_LAST_AR_SYNC_TS, 0L);
    }

    public void applyArQrFromSync(String b64, long ts) {
        prefs.edit().putLong(KEY_LAST_AR_SYNC_TS, ts).apply();
        File destFile = new File(imageDir, "ar_enterprises_qr.jpg");
        if (b64 == null || b64.isEmpty()) {
            resetArQrToDefault(false);
        } else {
            QrSyncClient.writeBase64Public(b64, destFile);
        }
    }

    public String getStatusText(String key, String defaultText) {
        try {
            org.json.JSONObject obj = new org.json.JSONObject(prefs.getString(KEY_STATUS_TEXTS_JSON, "{}"));
            String val = obj.optString(key, "");
            return val.isEmpty() ? defaultText : val;
        } catch (Exception e) {
            return defaultText;
        }
    }

    public void setStatusText(String key, String val, boolean pushToFirebase) {
        try {
            org.json.JSONObject obj = new org.json.JSONObject(prefs.getString(KEY_STATUS_TEXTS_JSON, "{}"));
            if (val == null || val.trim().isEmpty()) {
                obj.remove(key);
            } else {
                obj.put(key, val.trim());
            }
            long ts = System.currentTimeMillis();
            prefs.edit().putString(KEY_STATUS_TEXTS_JSON, obj.toString()).putLong(KEY_LAST_ST_SYNC_TS, ts).commit();
            if (pushToFirebase) {
                QrSyncClient.publishStatusTexts(appContext, obj, ts);
            }
        } catch (Exception ignored) {}
    }

    public void publishAllStatusTextsToAllPhones() {
        try {
            org.json.JSONObject obj = new org.json.JSONObject(prefs.getString(KEY_STATUS_TEXTS_JSON, "{}"));
            long ts = System.currentTimeMillis();
            prefs.edit().putLong(KEY_LAST_ST_SYNC_TS, ts).apply();
            QrSyncClient.publishStatusTexts(appContext, obj, ts);
        } catch (Exception ignored) {}
    }

    public long getLastStatusTextsSyncTs() {
        return prefs.getLong(KEY_LAST_ST_SYNC_TS, 0L);
    }

    public void setStatusTextsFromSync(org.json.JSONObject remoteObj, long ts) {
        try {
            org.json.JSONObject clean = new org.json.JSONObject();
            java.util.Iterator<String> keys = remoteObj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                if ("ts".equals(k) || "senderId".equals(k)) continue;
                String v = remoteObj.optString(k, "");
                if (!v.isEmpty()) clean.put(k, v);
            }
            prefs.edit().putString(KEY_STATUS_TEXTS_JSON, clean.toString()).putLong(KEY_LAST_ST_SYNC_TS, ts).commit();
        } catch (Exception ignored) {}
    }

    private void seedBundledArQrIfNeeded() {
        if (!getImageNames(TARGET_AR_QR).isEmpty()) return;
        File def = getArQrFile();
        if (def != null && def.exists()) {
            List<String> list = new ArrayList<>();
            list.add(def.getName());
            saveImageNames(TARGET_AR_QR, list);
            setCurrentIndex(TARGET_AR_QR, 0);
        }
    }

    public List<String> getCcSelectedImages() {
        String raw = prefs.getString(KEY_CC_SELECTED_JSON, "[]");
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public void setCcSelectedImages(List<String> names, boolean pushToFirebase) {
        JSONArray arr = new JSONArray(names == null ? new ArrayList<>() : names);
        long ts = System.currentTimeMillis();
        prefs.edit().putString(KEY_CC_SELECTED_JSON, arr.toString()).putLong(KEY_LAST_CC_SYNC_TS, ts).apply();
        if (pushToFirebase) {
            QrSyncClient.publishCcSelection(appContext, names, ts);
        }
    }

    public long getLastCcSyncTs() {
        return prefs.getLong(KEY_LAST_CC_SYNC_TS, 0L);
    }

    public void setCcSelectedFromSync(List<String> names, long ts) {
        JSONArray arr = new JSONArray(names == null ? new ArrayList<>() : names);
        prefs.edit().putString(KEY_CC_SELECTED_JSON, arr.toString()).putLong(KEY_LAST_CC_SYNC_TS, ts).apply();
    }

    public void publishSingleImageToAllPhones(String target, String imageName) {
        long ts = System.currentTimeMillis();
        setTargetSyncTs(target, ts);
        List<String> order = getImageNames(target);
        List<File> files = new ArrayList<>();
        if (imageName != null && !imageName.isEmpty()) {
            files.add(new File(imageDir, imageName));
        }
        QrSyncClient.publishImagesAdded(appContext, target, order, files, ts);
    }

    public void publishTargetToAllPhones(String target) {
        long ts = System.currentTimeMillis();
        setTargetSyncTs(target, ts);
        List<String> names = getImageNames(target);
        List<File> files = new ArrayList<>();
        for (String n : names) files.add(new File(imageDir, n));
        QrSyncClient.publishImagesAdded(appContext, target, names, files, ts);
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
            clearTargetLocal(TARGET_ARATTAI);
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

    private void restoreBundledBusinessHdFilesIfNeeded(Context appContext) {
        final String key = "bundled_business_qr_hd_v2";
        if (prefs.getBoolean(key, false)) {
            return;
        }
        try {
            String[] assetFiles = appContext.getAssets().list(BUNDLED_BUSINESS_ASSET_DIR);
            if (assetFiles == null || assetFiles.length == 0) {
                return;
            }
            byte[] buffer = new byte[8192];
            for (String assetName : assetFiles) {
                String destName = "b_" + assetName;
                File destFile = new File(imageDir, destName);
                try (InputStream in = appContext.getAssets().open(BUNDLED_BUSINESS_ASSET_DIR + "/" + assetName);
                     OutputStream out = new FileOutputStream(destFile, false)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                }
            }
            prefs.edit().putBoolean(key, true).apply();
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
            clearTargetLocal(TARGET_CHART);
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

    public Context getAppContext() {
        return appContext;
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
        if (isSyncAllPhonesEnabled()) {
            long ts = System.currentTimeMillis();
            setTargetSyncTs(target, ts);
            List<File> addedFiles = new ArrayList<>();
            for (String n : newNames) {
                addedFiles.add(new File(imageDir, n));
            }
            QrSyncClient.publishImagesAdded(appContext, target, merged, addedFiles, ts);
        }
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
        if (isSyncAllPhonesEnabled()) {
            long ts = System.currentTimeMillis();
            setTargetSyncTs(target, ts);
            QrSyncClient.publishImageRemoved(appContext, target, names, imageName, ts);
        }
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
        setCurrentIndex(TARGET_AR_QR, 0);
    }

    public String getPresetText() {
        return prefs.getString(KEY_PRESET_TEXT, "");
    }

    public void setPresetText(String presetText) {
        String val = presetText == null ? "" : presetText;
        long ts = System.currentTimeMillis();
        prefs.edit().putString(KEY_PRESET_TEXT, val).putLong(KEY_LAST_TEXTS_SYNC_TS, ts).commit();
        if (isSyncAllPhonesEnabled()) {
            QrSyncClient.publishTexts(appContext, val, getPresetTextTwo(), ts);
        }
    }

    public String getPresetTextTwo() {
        return prefs.getString(KEY_PRESET_TEXT_TWO, "");
    }

    public void setPresetTextTwo(String presetText) {
        String val = presetText == null ? "" : presetText;
        long ts = System.currentTimeMillis();
        prefs.edit().putString(KEY_PRESET_TEXT_TWO, val).putLong(KEY_LAST_TEXTS_SYNC_TS, ts).commit();
        if (isSyncAllPhonesEnabled()) {
            QrSyncClient.publishTexts(appContext, getPresetText(), val, ts);
        }
    }

    public long getLastTextsSyncTs() {
        return prefs.getLong(KEY_LAST_TEXTS_SYNC_TS, 0L);
    }

    public void setPresetTextsFromSync(String preset1, String preset2, long ts) {
        prefs.edit()
                .putString(KEY_PRESET_TEXT, preset1 == null ? "" : preset1)
                .putString(KEY_PRESET_TEXT_TWO, preset2 == null ? "" : preset2)
                .putLong(KEY_LAST_TEXTS_SYNC_TS, ts)
                .apply();
    }

    public long getTargetSyncTs(String target) {
        return prefs.getLong("target_sync_ts_" + target, 0L);
    }

    private void setTargetSyncTs(String target, long ts) {
        prefs.edit().putLong("target_sync_ts_" + target, ts).apply();
    }

    public void replaceTargetImagesFromSync(String target, List<String> newOrder, long ts) {
        List<String> oldNames = getImageNames(target);
        Set<String> keepSet = new HashSet<>(newOrder);
        for (String old : oldNames) {
            if (!keepSet.contains(old)) {
                File f = new File(imageDir, old);
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
        saveImageNames(target, newOrder);
        setTargetSyncTs(target, ts);
    }

    public void seedAllToFirebase() {
        long ts = System.currentTimeMillis();
        QrSyncClient.publishTexts(appContext, getPresetText(), getPresetTextTwo(), ts);
        publishAllStatusTextsToAllPhones();
        publishArQrToAllPhones();
        for (String target : new String[]{TARGET_WHATSAPP, TARGET_ARATTAI, TARGET_CHART, TARGET_AR_QR, TARGET_H2H, TARGET_MORNING, TARGET_A}) {
            List<String> names = getImageNames(target);
            if (!names.isEmpty()) {
                List<File> files = new ArrayList<>();
                for (String n : names) files.add(new File(imageDir, n));
                QrSyncClient.publishImagesAdded(appContext, target, names, files, ts);
            }
        }
        publishCurrentBStateToAllPhones();
    }

    public int getRemainingCount(String target) {
        return Math.max(getImageNames(target).size() - getCurrentIndex(target), 0);
    }

    public boolean isBAutoMode() {
        return prefs.getBoolean(KEY_B_AUTO_MODE, true);
    }

    public boolean isSyncAllPhonesEnabled() {
        return true;
    }

    public void setSyncAllPhonesEnabled(boolean enabled) {
        publishCurrentBStateToAllPhones();
    }

    public void publishCurrentBStateToAllPhones() {
        long ts = System.currentTimeMillis();
        prefs.edit().putLong(KEY_LAST_SYNC_TS, ts).commit();
        String fixed = getFixedBImageName();
        if (!isBAutoMode() && fixed != null) {
            String md5 = computeMd5(new File(imageDir, fixed));
            QrSyncClient.publishState("fix", md5, fixed, ts);
        } else if (isBAutoMode()) {
            QrSyncClient.publishState("auto", "", "", ts);
        }
    }

    public void setBAutoMode(boolean auto) {
        long ts = System.currentTimeMillis();
        prefs.edit().putBoolean(KEY_B_AUTO_MODE, auto).putLong(KEY_LAST_SYNC_TS, ts).commit();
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
            prefs.edit().remove(KEY_B_FIXED_IMAGE).putBoolean(KEY_B_AUTO_MODE, true).putLong(KEY_LAST_SYNC_TS, ts).commit();
            if (isSyncAllPhonesEnabled()) {
                QrSyncClient.publishState("auto", "", "", ts);
            }
        } else {
            prefs.edit().putString(KEY_B_FIXED_IMAGE, imageName).putBoolean(KEY_B_AUTO_MODE, false).putLong(KEY_LAST_SYNC_TS, ts).commit();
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
        prefs.edit().putBoolean(KEY_B_AUTO_MODE, auto).putLong(KEY_LAST_SYNC_TS, ts).commit();
    }

    public void setFixedBImageFromSync(String imageName, long ts) {
        if (imageName == null || imageName.isEmpty()) return;
        prefs.edit().putString(KEY_B_FIXED_IMAGE, imageName).putBoolean(KEY_B_AUTO_MODE, false).putLong(KEY_LAST_SYNC_TS, ts).commit();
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
        clearTargetLocal(target);
        if (isSyncAllPhonesEnabled()) {
            long ts = System.currentTimeMillis();
            setTargetSyncTs(target, ts);
            QrSyncClient.publishTargetCleared(appContext, target, ts);
        }
    }

    private void clearTargetLocal(String target) {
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
        clearTarget(TARGET_AR_QR);
        clearTarget(TARGET_H2H);
        clearTarget(TARGET_MORNING);
        clearTarget(TARGET_A);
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
