package com.nityam.imagesequencekeyboard;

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

public class ImageSequenceRepository {
    public static final String TARGET_WHATSAPP = "whatsapp";
    public static final String TARGET_ARATTAI = "arattai";
    public static final String TARGET_CHART = "chart";

    private static final String PREFS_NAME = "image_sequence_keyboard_prefs";
    private static final String KEY_PRESET_TEXT = "preset_text";
    private static final String KEY_PRESET_TEXT_TWO = "preset_text_two";
    private static final String IMAGE_DIR = "sequence_images";

    private final SharedPreferences prefs;
    private final File imageDir;

    public ImageSequenceRepository(Context context) {
        Context appContext = context.getApplicationContext();
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        imageDir = new File(appContext.getFilesDir(), IMAGE_DIR);
        if (!imageDir.exists()) {
            imageDir.mkdirs();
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

        // Image lists may change after a queue was started. Keep only still-valid history.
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

    public void resetSequence(String target) {
        saveSentNames(target, new HashSet<>());
        clearReservedImage(target);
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

    public int getRemainingCount(String target) {
        int total = getImageNames(target).size();
        return Math.max(total - getSentNames(target).size(), 0);
    }

    public File getNextImageFile(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            return null;
        }

        String reservedName = prefs.getString(reservedKey(target), null);
        if (reservedName != null && names.contains(reservedName)) {
            return new File(imageDir, reservedName);
        }

        Set<String> sentNames = getSentNames(target);
        if (sentNames.size() >= names.size()) {
            // A complete round has finished. Start a fresh random round.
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
        prefs.edit().putString(reservedKey(target), nextName).apply();
        return new File(imageDir, nextName);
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
                .remove(sentKey(target))
                .remove(reservedKey(target))
                .apply();
    }

    /** Removes one invalid QR from the local list without disturbing the other images. */
    public void deleteImage(String target, String fileName) {
        List<String> names = getImageNames(target);
        if (!names.remove(fileName)) {
            return;
        }
        File file = new File(imageDir, fileName);
        if (file.exists()) {
            file.delete();
        }
        saveImageNames(target, names);
    }

    public void clearAll() {
        clearTarget(TARGET_WHATSAPP);
        clearTarget(TARGET_ARATTAI);
        clearTarget(TARGET_CHART);
    }

    public void advanceLooping(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            clearReservedImage(target);
            return;
        }

        String reservedName = prefs.getString(reservedKey(target), null);
        if (reservedName == null || !names.contains(reservedName)) {
            return;
        }
        Set<String> sentNames = getSentNames(target);
        sentNames.add(reservedName);
        saveSentNames(target, sentNames);
        clearReservedImage(target);
    }

    public List<String> getDisplayRows(String target, String label) {
        List<String> rows = new ArrayList<>();
        List<String> names = getImageNames(target);
        Set<String> sentNames = getSentNames(target);
        String reservedName = prefs.getString(reservedKey(target), null);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            String state = sentNames.contains(name) ? "used this round"
                    : (name.equals(reservedName) ? "next" : "available");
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

    private String sentKey(String target) {
        return target + "_sent_names";
    }

    private String reservedKey(String target) {
        return target + "_reserved_name";
    }

    private Set<String> getSentNames(String target) {
        return new HashSet<>(prefs.getStringSet(sentKey(target), new HashSet<>()));
    }

    private void saveSentNames(String target, Set<String> names) {
        prefs.edit().putStringSet(sentKey(target), new HashSet<>(names)).apply();
    }

    private void clearReservedImage(String target) {
        prefs.edit().remove(reservedKey(target)).apply();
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
