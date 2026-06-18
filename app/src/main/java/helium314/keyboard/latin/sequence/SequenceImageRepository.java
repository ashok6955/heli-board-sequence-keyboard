package helium314.keyboard.latin.sequence;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class SequenceImageRepository {
    public static final String TARGET_WHATSAPP = "whatsapp";
    public static final String TARGET_ARATTAI = "arattai";
    public static final String TARGET_CHART = "chart";

    private static final String PREFS_NAME = "sequence_shortcuts_prefs";
    private static final String KEY_PRESET_TEXT = "preset_text";
    private static final String KEY_PRESET_TEXT_TWO = "preset_text_two";
    private static final String IMAGE_DIR = "sequence_images";

    private final SharedPreferences prefs;
    private final File imageDir;

    public SequenceImageRepository(Context context) {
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

    public File getNextImageFile(String target) {
        List<String> names = getImageNames(target);
        if (names.isEmpty()) {
            return null;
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
        prefs.edit()
                .putString(imagesKey(target), "[]")
                .putInt(indexKey(target), 0)
                .apply();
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
