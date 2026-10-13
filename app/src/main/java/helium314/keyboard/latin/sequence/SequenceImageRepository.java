package helium314.keyboard.latin.sequence;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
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
    private static final String KEY_BUSINESS_FIXED_IMAGE = "business_fixed_image";
    private static final String IMAGE_DIR = "sequence_images";
    private static final String SENT_NAMES_SUFFIX = "_sent_names";
    private static final String RESERVED_NAME_SUFFIX = "_reserved_name";
    private static final String LEGACY_PREFS_NAME = "image_sequence_keyboard_prefs";
    private static final String KEY_LEGACY_MIGRATED = "legacy_my_keyboard_migrated";

    private final SharedPreferences prefs;
    private final SharedPreferences legacyPrefs;
    private final File imageDir;

    public SequenceImageRepository(Context context) {
        Context appContext = context.getApplicationContext();
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        legacyPrefs = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE);
        imageDir = new File(appContext.getFilesDir(), IMAGE_DIR);
        if (!imageDir.exists()) {
            imageDir.mkdirs();
        }
        migrateFromPreviousMyKeyboard(appContext);
    }

    public File getImageDir() {
        return imageDir;
    }

    /** Recovers image list references kept by the app version installed before the HeliBoard update. */
    public void recoverLegacyImagesIfNeeded() {
        SharedPreferences.Editor editor = prefs.edit();
        migrateTargetIfMissing(legacyPrefs, editor, TARGET_WHATSAPP);
        migrateTargetIfMissing(legacyPrefs, editor, TARGET_ARATTAI);
        migrateTargetIfMissing(legacyPrefs, editor, TARGET_CHART);
        recoverUntrackedImagesForNormalTarget(editor);
        if (getPresetText().isEmpty()) editor.putString(KEY_PRESET_TEXT, legacyPrefs.getString(KEY_PRESET_TEXT, ""));
        if (getPresetTextTwo().isEmpty()) editor.putString(KEY_PRESET_TEXT_TWO, legacyPrefs.getString(KEY_PRESET_TEXT_TWO, ""));
        editor.apply();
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

    /** Imports the data owned by the earlier My Keyboard app after the in-place update. */
    private void migrateFromPreviousMyKeyboard(Context context) {
        if (prefs.getBoolean(KEY_LEGACY_MIGRATED, false)) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        migrateTarget(legacyPrefs, editor, TARGET_WHATSAPP);
        migrateTarget(legacyPrefs, editor, TARGET_ARATTAI);
        migrateTarget(legacyPrefs, editor, TARGET_CHART);
        editor.putString(KEY_PRESET_TEXT, legacyPrefs.getString(KEY_PRESET_TEXT, ""));
        editor.putString(KEY_PRESET_TEXT_TWO, legacyPrefs.getString(KEY_PRESET_TEXT_TWO, ""));
        editor.putBoolean(KEY_LEGACY_MIGRATED, true).apply();
    }

    private void migrateTarget(SharedPreferences legacy, SharedPreferences.Editor editor, String target) {
        String images = legacy.getString(imagesKey(target), "[]");
        editor.putString(imagesKey(target), images);
        Set<String> sentNames = legacy.getStringSet(target + SENT_NAMES_SUFFIX, new HashSet<>());
        editor.putStringSet(sentNamesKey(target), new HashSet<>(sentNames));
    }

    private void migrateTargetIfMissing(SharedPreferences legacy, SharedPreferences.Editor editor, String target) {
        if (getImageNames(target).isEmpty()) {
            migrateTarget(legacy, editor, target);
        }
    }

    /**
     * Old builds stored every target in the same private folder. If only their list was
     * interrupted during an upgrade, retain the files by restoring unlisted images to Normal.
     */
    private void recoverUntrackedImagesForNormalTarget(SharedPreferences.Editor editor) {
        if (!getImageNames(TARGET_ARATTAI).isEmpty()) {
            return;
        }
        Set<String> tracked = new HashSet<>();
        tracked.addAll(getImageNames(TARGET_WHATSAPP));
        tracked.addAll(getImageNames(TARGET_ARATTAI));
        tracked.addAll(getImageNames(TARGET_CHART));
        File[] files = imageDir.listFiles();
        if (files == null) {
            return;
        }
        List<String> restored = new ArrayList<>();
        for (File file : files) {
            if (file.isFile() && file.length() > 0 && !tracked.contains(file.getName())) {
                restored.add(file.getName());
            }
        }
        if (!restored.isEmpty()) {
            Collections.sort(restored);
            JSONArray array = new JSONArray();
            for (String name : restored) array.put(name);
            editor.putString(imagesKey(TARGET_ARATTAI), array.toString());
        }
    }

    public void saveImageNames(String target, List<String> imageNames) {
        JSONArray array = new JSONArray();
        for (String imageName : imageNames) {
            array.put(imageName);
        }
        prefs.edit().putString(imagesKey(target), array.toString()).apply();

        Set<String> validNames = new HashSet<>(imageNames);
        Set<String> sentNames = getSentNames(target);
        sentNames.retainAll(validNames);
        saveSentNames(target, sentNames);
        clearReservedImage(target);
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

        saveImageNames(target, names);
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
        resetSequence(TARGET_WHATSAPP);
        resetSequence(TARGET_ARATTAI);
        resetSequence(TARGET_CHART);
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

    /** B can either rotate through its local queue or always send one selected QR. */
    public String getBusinessFixedImage() {
        String imageName = prefs.getString(KEY_BUSINESS_FIXED_IMAGE, "");
        return getImageNames(TARGET_WHATSAPP).contains(imageName) ? imageName : "";
    }

    public void setBusinessFixedImage(String imageName) {
        if (imageName == null || !getImageNames(TARGET_WHATSAPP).contains(imageName)) {
            prefs.edit().remove(KEY_BUSINESS_FIXED_IMAGE).apply();
            return;
        }
        prefs.edit().putString(KEY_BUSINESS_FIXED_IMAGE, imageName).apply();
    }

    public boolean isBusinessAutoMode() {
        return getBusinessFixedImage().isEmpty();
    }

    public File getBusinessFixedImageFile() {
        String imageName = getBusinessFixedImage();
        return imageName.isEmpty() ? null : new File(imageDir, imageName);
    }

    public int getRemainingCount(String target) {
        return Math.max(getImageNames(target).size() - getSentNames(target).size(), 0);
    }

    public int getSentCount(String target) {
        return getSentNames(target).size();
    }

    public File getNextImageFile(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            return null;
        }
        String reservedName = prefs.getString(reservedNameKey(target), null);
        if (reservedName != null && names.contains(reservedName)) {
            return new File(imageDir, reservedName);
        }
        Set<String> sentNames = getSentNames(target);
        if (sentNames.size() >= names.size()) {
            sentNames.clear();
            saveSentNames(target, sentNames);
        }
        List<String> available = new ArrayList<>();
        for (String name : names) {
            if (!sentNames.contains(name)) {
                available.add(name);
            }
        }
        Collections.shuffle(available);
        if (available.isEmpty()) {
            return null;
        }
        String nextName = available.get(0);
        prefs.edit().putString(reservedNameKey(target), nextName).apply();
        return new File(imageDir, nextName);
    }

    public int getNextImageDisplayNumber(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            return 0;
        }
        File next = getNextImageFile(target);
        return next == null ? 0 : names.indexOf(next.getName()) + 1;
    }

    public void clearTarget(String target) {
        List<String> names = getImageNames(target);
        for (String name : names) {
            File file = new File(imageDir, name);
            if (file.exists()) {
                file.delete();
            }
        }
        prefs.edit()
                .putString(imagesKey(target), "[]")
                .putInt(indexKey(target), 0)
                .remove(sentNamesKey(target))
                .remove(reservedNameKey(target))
                .apply();
        if (TARGET_WHATSAPP.equals(target)) {
            prefs.edit().remove(KEY_BUSINESS_FIXED_IMAGE).apply();
        }
    }

    public void clearAll() {
        clearTarget(TARGET_WHATSAPP);
        clearTarget(TARGET_ARATTAI);
        clearTarget(TARGET_CHART);
    }

    public void advanceLooping(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            setCurrentIndex(target, 0);
            saveSentNames(target, new HashSet<>());
            clearReservedImage(target);
            return;
        }
        String reservedName = prefs.getString(reservedNameKey(target), null);
        if (reservedName != null && names.contains(reservedName)) {
            Set<String> sentNames = getSentNames(target);
            sentNames.add(reservedName);
            saveSentNames(target, sentNames);
        }
        clearReservedImage(target);
    }

    public List<String> getDisplayRows(String target, String label) {
        List<String> rows = new ArrayList<>();
        List<String> names = getImageNames(target);
        Set<String> sentNames = getSentNames(target);
        String reservedName = prefs.getString(reservedNameKey(target), null);
        for (int i = 0; i < names.size(); i++) {
            String state = sentNames.contains(names.get(i)) ? "sent" : (names.get(i).equals(reservedName) ? "next" : "queued");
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

    private String sentNamesKey(String target) {
        return target + SENT_NAMES_SUFFIX;
    }

    private String reservedNameKey(String target) {
        return target + RESERVED_NAME_SUFFIX;
    }

    private Set<String> getSentNames(String target) {
        return new HashSet<>(prefs.getStringSet(sentNamesKey(target), new HashSet<>()));
    }

    private void saveSentNames(String target, Set<String> names) {
        prefs.edit().putStringSet(sentNamesKey(target), new HashSet<>(names)).apply();
    }

    private void clearReservedImage(String target) {
        prefs.edit().remove(reservedNameKey(target)).apply();
    }

    private void resetSequence(String target) {
        saveSentNames(target, new HashSet<>());
        clearReservedImage(target);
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
