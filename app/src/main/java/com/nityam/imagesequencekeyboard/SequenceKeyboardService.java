package com.nityam.imagesequencekeyboard;

import android.content.ClipDescription;
import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.inputmethod.InputConnectionCompat;
import androidx.core.view.inputmethod.InputContentInfoCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SequenceKeyboardService extends InputMethodService {
    private static final String PACKAGE_WHATSAPP = "com.whatsapp";
    private static final String PACKAGE_ARATTAI = "com.zoho.chat";

    private static final String[][] LETTER_LAYOUT = new String[][]{
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {"SHIFT", "z", "x", "c", "v", "b", "n", "m", "BACK"}
    };

    private static final String[][] SYMBOL_LAYOUT = new String[][]{
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"@", "#", "Rs", "&", "*", "(", ")", "-", "+", "/"},
            {"ABC", ".", ",", "?", "!", "'", "\"", ":", ";", "BACK"}
    };

    private ImageSequenceRepository repository;
    private CloudSyncManager cloudSync;
    private final ExecutorService cloudExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TextView statusText;
    private TextView helperText;
    private Button whatsappShortcut;
    private Button arattaiShortcut;
    private Button textShortcut;
    private Button textTwoShortcut;
    private Button chartShortcut;
    private LinearLayout rowOne;
    private LinearLayout rowTwo;
    private LinearLayout rowThree;
    private Button modeButton;
    private Button emojiButton;
    private Button spaceButton;
    private Button commaButton;
    private Button periodButton;
    private Button enterButton;
    private boolean uppercase = true;
    private boolean symbolsEnabled = false;
    private final List<KeySpec> letterButtons = new ArrayList<>();

    @Override
    public void onCreate() {
        super.onCreate();
        repository = new ImageSequenceRepository(this);
        cloudSync = new CloudSyncManager(this);
    }

    @Override
    public View onCreateInputView() {
        View view = getLayoutInflater().inflate(R.layout.keyboard_view, null);
        statusText = view.findViewById(R.id.keyboardStatus);
        helperText = view.findViewById(R.id.keyboardHelper);
        whatsappShortcut = view.findViewById(R.id.whatsappShortcut);
        arattaiShortcut = view.findViewById(R.id.arattaiShortcut);
        textShortcut = view.findViewById(R.id.textShortcut);
        textTwoShortcut = view.findViewById(R.id.textTwoShortcut);
        chartShortcut = view.findViewById(R.id.chartShortcut);
        rowOne = view.findViewById(R.id.rowOne);
        rowTwo = view.findViewById(R.id.rowTwo);
        rowThree = view.findViewById(R.id.rowThree);
        modeButton = view.findViewById(R.id.modeButton);
        emojiButton = view.findViewById(R.id.emojiButton);
        spaceButton = view.findViewById(R.id.spaceButton);
        commaButton = view.findViewById(R.id.commaButton);
        periodButton = view.findViewById(R.id.periodButton);
        enterButton = view.findViewById(R.id.enterButton);

        attachImmediatePress(whatsappShortcut, () -> sendNextImage(ImageSequenceRepository.TARGET_WHATSAPP, PACKAGE_WHATSAPP));
        attachImmediatePress(arattaiShortcut, () -> sendNextImage(ImageSequenceRepository.TARGET_ARATTAI, PACKAGE_ARATTAI));
        attachImmediatePress(textShortcut, () -> insertPresetText(repository.getPresetText(), R.string.no_preset_saved));
        attachImmediatePress(textTwoShortcut, () -> insertPresetText(repository.getPresetTextTwo(), R.string.no_preset_two_saved));
        attachImmediatePress(chartShortcut, () -> sendNextImage(ImageSequenceRepository.TARGET_CHART, null));
        attachImmediatePress(modeButton, this::toggleSymbols);
        attachImmediatePress(emojiButton, () -> commitText(":)"));
        attachImmediatePress(spaceButton, () -> commitText(" "));
        attachImmediatePress(commaButton, () -> commitText(","));
        attachImmediatePress(periodButton, () -> commitText("."));
        attachImmediatePress(enterButton, this::sendEnter);

        rebuildKeyboard();
        refreshSpecialKeys();
        refreshKeyboardUi();
        return view;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        uppercase = true;
        symbolsEnabled = false;
        rebuildKeyboard();
        refreshSpecialKeys();
        refreshKeyboardUi();
    }

    private void rebuildKeyboard() {
        letterButtons.clear();
        buildRow(rowOne, currentLayout()[0]);
        buildRow(rowTwo, currentLayout()[1]);
        buildRow(rowThree, currentLayout()[2]);
    }

    private void refreshSpecialKeys() {
        modeButton.setText(symbolsEnabled ? "ABC" : getString(R.string.mode_symbols));
        emojiButton.setText(symbolsEnabled ? "=" : getString(R.string.emoji_key));
        spaceButton.setText(getString(R.string.space_key));
        commaButton.setText(",");
        periodButton.setText(".");
        enterButton.setText(symbolsEnabled ? "OK" : "\u21B5");
    }

    private String[][] currentLayout() {
        return symbolsEnabled ? SYMBOL_LAYOUT : LETTER_LAYOUT;
    }

    private void buildRow(LinearLayout container, String[] keys) {
        container.removeAllViews();
        int sideInset = 0;
        if (keys.length == 9 && "a".equals(keys[0])) {
            sideInset = dp(18);
        }
        container.setPadding(sideInset, 0, sideInset, 0);
        for (String key : keys) {
            container.addView(createKeyButton(key));
        }
    }

    private Button createKeyButton(String key) {
        Button button = new Button(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, specialKeyWeight(key));
        params.setMargins(dp(1), dp(2), dp(1), dp(2));
        button.setLayoutParams(params);
        button.setMinHeight(dp(46));
        button.setMinimumHeight(dp(46));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setBackgroundResource(resolveKeyBackground(key));
        button.setText(displayLabel(key));
        button.setTextSize(isDynamicLetterKey(key) ? 19f : 16f);
        button.setTextColor(getColor(R.color.text_primary));
        button.setAllCaps(false);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        button.setSoundEffectsEnabled(false);
        button.setIncludeFontPadding(false);
        attachImmediatePress(button, () -> handleKeyPress(key));

        if (isDynamicLetterKey(key)) {
            letterButtons.add(new KeySpec(button, key));
        }

        return button;
    }

    private int resolveKeyBackground(String key) {
        if ("SHIFT".equals(key) || "BACK".equals(key)) {
            return R.drawable.key_side_bg;
        }
        if ("ABC".equals(key)) {
            return R.drawable.key_round_accent_bg;
        }
        return R.drawable.key_bg;
    }

    private boolean isDynamicLetterKey(String key) {
        return key.length() == 1 && Character.isLetter(key.charAt(0));
    }

    private boolean isAccentKey(String key) {
        return "SHIFT".equals(key) || "BACK".equals(key) || "ABC".equals(key);
    }

    private float specialKeyWeight(String key) {
        if ("SHIFT".equals(key) || "BACK".equals(key) || "ABC".equals(key)) {
            return 1.45f;
        }
        return 1f;
    }

    private String displayLabel(String key) {
        if ("SHIFT".equals(key)) {
            return "\u2191";
        }
        if ("BACK".equals(key)) {
            return "\u232B";
        }
        if ("ABC".equals(key)) {
            return "ABC";
        }
        if (key.length() == 1 && !symbolsEnabled) {
            return uppercase ? key.toUpperCase() : key;
        }
        return key;
    }

    private void handleKeyPress(String key) {
        switch (key) {
            case "SHIFT":
                uppercase = !uppercase;
                updateVisibleKeys();
                return;
            case "BACK":
                backspace();
                return;
            case "ABC":
                symbolsEnabled = false;
                uppercase = true;
                rebuildKeyboard();
                refreshSpecialKeys();
                return;
            default:
                commitText(resolveOutput(key));
                if (!symbolsEnabled && uppercase) {
                    uppercase = false;
                    updateVisibleKeys();
                }
        }
    }

    private String resolveOutput(String key) {
        if (key.length() == 1 && !symbolsEnabled) {
            return uppercase ? key.toUpperCase() : key;
        }
        return key;
    }

    private void toggleSymbols() {
        symbolsEnabled = !symbolsEnabled;
        uppercase = !symbolsEnabled;
        rebuildKeyboard();
        refreshSpecialKeys();
    }

    private void updateVisibleKeys() {
        for (KeySpec spec : letterButtons) {
            spec.button.setText(symbolsEnabled ? spec.baseKey : (uppercase ? spec.baseKey.toUpperCase() : spec.baseKey));
        }
    }

    private void insertPresetText(String presetText, int emptyMessageRes) {
        if (presetText.trim().isEmpty()) {
            Toast.makeText(this, emptyMessageRes, Toast.LENGTH_SHORT).show();
            return;
        }
        commitText(presetText);
        Toast.makeText(this, R.string.preset_text_inserted, Toast.LENGTH_SHORT).show();
    }

    private void commitText(String text) {
        InputConnection inputConnection = getCurrentInputConnection();
        if (inputConnection != null) {
            inputConnection.beginBatchEdit();
            inputConnection.commitText(text, 1);
            inputConnection.endBatchEdit();
        }
    }

    private void backspace() {
        InputConnection inputConnection = getCurrentInputConnection();
        if (inputConnection != null) {
            CharSequence selectedText = inputConnection.getSelectedText(0);
            if (selectedText != null && selectedText.length() > 0) {
                inputConnection.beginBatchEdit();
                inputConnection.commitText("", 1);
                inputConnection.endBatchEdit();
                return;
            }
            inputConnection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
            inputConnection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL));
        }
    }

    private void sendEnter() {
        InputConnection inputConnection = getCurrentInputConnection();
        if (inputConnection != null) {
            inputConnection.beginBatchEdit();
            inputConnection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            inputConnection.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
            inputConnection.endBatchEdit();
        }
    }

    private void attachImmediatePress(View view, Runnable action) {
        view.setOnTouchListener((pressedView, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                pressedView.setPressed(true);
                pressedView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                action.run();
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                pressedView.setPressed(false);
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    pressedView.performClick();
                }
                return true;
            }
            return false;
        });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void sendNextImage(String target, String packageName) {
        if (cloudSync.isSignedIn()) {
            Toast.makeText(this, "Getting the next shared image…", Toast.LENGTH_SHORT).show();
            cloudExecutor.execute(() -> {
                try {
                    CloudSyncManager.CloudImage cloudImage = cloudSync.reserveNext(target, repository.getImageDir());
                    File file = new File(repository.getImageDir(), cloudImage.fileName());
                    mainHandler.post(() -> deliverImage(file, target, packageName, cloudImage.reservationId));
                } catch (Exception error) {
                    mainHandler.post(() -> Toast.makeText(this, "Cloud image error: " + error.getMessage(), Toast.LENGTH_LONG).show());
                }
            });
            return;
        }

        File imageFile = repository.getNextImageFile(target);
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(this, getString(R.string.no_more_images_for_target, targetLabel(target)), Toast.LENGTH_SHORT).show();
            refreshKeyboardUi();
            return;
        }
        deliverImage(imageFile, target, packageName, 0);
    }

    private void deliverImage(File imageFile, String target, String packageName, long reservationId) {
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(this, getString(R.string.no_more_images_for_target, targetLabel(target)), Toast.LENGTH_SHORT).show();
            refreshKeyboardUi();
            return;
        }

        InputConnection inputConnection = getCurrentInputConnection();
        EditorInfo editorInfo = getCurrentInputEditorInfo();
        String extension = MimeTypeMap.getFileExtensionFromUrl(imageFile.getName());
        String mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase());
        if (mimeType == null) {
            mimeType = "image/*";
        }

        Uri contentUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", imageFile);
        boolean committed = false;

        if (inputConnection != null && editorInfo != null) {
            ClipDescription description = new ClipDescription(imageFile.getName(), new String[]{mimeType});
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
            Toast.makeText(this, R.string.target_not_supported, Toast.LENGTH_LONG).show();
            return;
        }

        if (reservationId > 0) {
            cloudExecutor.execute(() -> {
                try {
                    cloudSync.markHandedOff(reservationId);
                } catch (Exception ignored) {
                    // The reservation is already durable; the delivery marker is only informational.
                }
            });
        } else {
            repository.advanceLooping(target);
        }
        refreshKeyboardUi();
        Toast.makeText(this, getString(R.string.image_sent_to_target, targetLabel(target)), Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroy() {
        cloudExecutor.shutdownNow();
        super.onDestroy();
    }

    private boolean launchShareFlow(Uri contentUri, String mimeType, String packageName, String label) {
        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(mimeType);
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (packageName != null) {
                shareIntent.setPackage(packageName);
            }

            Intent launchIntent = shareIntent;
            if (packageName == null) {
                launchIntent = Intent.createChooser(shareIntent, getString(R.string.share_image_to, label));
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }

            startActivity(launchIntent);
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    private void refreshKeyboardUi() {
        if (statusText == null || helperText == null) {
            return;
        }

        int whatsappCount = repository.getImageNames(ImageSequenceRepository.TARGET_WHATSAPP).size();
        int arattaiCount = repository.getImageNames(ImageSequenceRepository.TARGET_ARATTAI).size();
        int chartCount = repository.getImageNames(ImageSequenceRepository.TARGET_CHART).size();
        int totalCount = whatsappCount + arattaiCount + chartCount;

        if (totalCount == 0) {
            statusText.setText(R.string.no_images_loaded);
            helperText.setText(R.string.keyboard_setup_hint);
            statusText.setVisibility(View.GONE);
            helperText.setVisibility(View.GONE);
            return;
        }

        statusText.setText(getString(R.string.keyboard_backend_status, whatsappCount, arattaiCount, chartCount));
        helperText.setText(repository.getPresetText().isEmpty() && repository.getPresetTextTwo().isEmpty()
                ? R.string.tap_send_image_looping
                : R.string.shortcut_help_ready);
        statusText.setVisibility(View.GONE);
        helperText.setVisibility(View.GONE);
    }

    private String targetLabel(String target) {
        if (ImageSequenceRepository.TARGET_ARATTAI.equals(target)) {
            return getString(R.string.arattai_label);
        }
        if (ImageSequenceRepository.TARGET_CHART.equals(target)) {
            return getString(R.string.chart_label);
        }
        return getString(R.string.whatsapp_label);
    }

    private static final class KeySpec {
        final Button button;
        final String baseKey;

        KeySpec(Button button, String baseKey) {
            this.button = button;
            this.baseKey = baseKey;
        }
    }
}
