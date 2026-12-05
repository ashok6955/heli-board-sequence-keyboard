package helium314.keyboard.latin.sequence;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.BitmapFactory;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import helium314.keyboard.latin.R;
import helium314.keyboard.settings.SettingsActivity;

public class SequenceSetupActivity extends Activity {
    private static final int REQUEST_PICK_IMAGES = 1001;
    private static final int REQUEST_PICK_AR_QR = 1002;

    private SequenceImageRepository repository;
    private TextView statusText;
    private TextView helperText;
    private TextView whatsappSummary;
    private TextView arattaiSummary;
    private TextView chartSummary;
    private TextView h2hSummary;
    private TextView morningSummary;
    private TextView extraASummary;
    private TextView arSummary;
    private TextView ccSummary;
    private GridLayout whatsappPreviewGrid;
    private GridLayout arattaiPreviewGrid;
    private GridLayout chartPreviewGrid;
    private GridLayout h2hPreviewGrid;
    private GridLayout morningPreviewGrid;
    private GridLayout extraAPreviewGrid;
    private GridLayout arPreviewGrid;
    private EditText presetTextInput;
    private EditText presetTextTwoInput;
    private EditText stTextInput;
    private Button bAutoModeButton;
    private Button bFixQrModeButton;
    private Button syncAllPhonesToggleButton;
    private Button applyFixToAllPhonesButton;
    private String activeTarget = SequenceImageRepository.TARGET_WHATSAPP;
    private String selectedStKey = "DB";
    private final java.util.Map<String, Button> stButtons = new java.util.LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.sequence_activity_main);

        repository = new SequenceImageRepository(this);
        statusText = findViewById(R.id.statusText);
        helperText = findViewById(R.id.helperText);
        whatsappSummary = findViewById(R.id.whatsappSummary);
        arattaiSummary = findViewById(R.id.arattaiSummary);
        chartSummary = findViewById(R.id.chartSummary);
        whatsappPreviewGrid = findViewById(R.id.whatsappPreviewGrid);
        arattaiPreviewGrid = findViewById(R.id.arattaiPreviewGrid);
        chartPreviewGrid = findViewById(R.id.chartPreviewGrid);
        h2hSummary = findViewById(R.id.h2hSummary);
        morningSummary = findViewById(R.id.morningSummary);
        extraASummary = findViewById(R.id.extraASummary);
        h2hPreviewGrid = findViewById(R.id.h2hPreviewGrid);
        morningPreviewGrid = findViewById(R.id.morningPreviewGrid);
        extraAPreviewGrid = findViewById(R.id.extraAPreviewGrid);
        presetTextInput = findViewById(R.id.presetTextInput);
        presetTextTwoInput = findViewById(R.id.presetTextTwoInput);
        Button addWhatsAppButton = findViewById(R.id.addWhatsAppImagesButton);
        Button clearWhatsAppButton = findViewById(R.id.clearWhatsAppImagesButton);
        Button downloadWhatsAppButton = findViewById(R.id.downloadWhatsAppImagesButton);
        Button addArattaiButton = findViewById(R.id.addArattaiImagesButton);
        Button clearArattaiButton = findViewById(R.id.clearArattaiImagesButton);
        Button downloadArattaiButton = findViewById(R.id.downloadArattaiImagesButton);
        Button addChartButton = findViewById(R.id.addChartImagesButton);
        Button clearChartButton = findViewById(R.id.clearChartImagesButton);
        Button downloadChartButton = findViewById(R.id.downloadChartImagesButton);
        Button downloadAllTargetsButton = findViewById(R.id.downloadAllTargetsButton);
        Button savePresetButton = findViewById(R.id.savePresetButton);
        Button savePresetTwoButton = findViewById(R.id.savePresetTwoButton);
        Button resetButton = findViewById(R.id.resetSequenceButton);
        Button clearAllButton = findViewById(R.id.clearAllButton);
        Button openKeyboardSettingsButton = findViewById(R.id.openKeyboardSettingsButton);
        bAutoModeButton = findViewById(R.id.bAutoModeButton);
        bFixQrModeButton = findViewById(R.id.bFixQrModeButton);
        syncAllPhonesToggleButton = findViewById(R.id.syncAllPhonesToggleButton);
        applyFixToAllPhonesButton = findViewById(R.id.applyFixToAllPhonesButton);

        syncAllPhonesToggleButton.setText("🟢 Firebase Live Sync: Always ON");
        syncAllPhonesToggleButton.setOnClickListener(v -> {
            repository.seedAllToFirebase();
            refreshUi();
            Toast.makeText(this, "🟢 Pure Firebase Live Sync Active!", Toast.LENGTH_SHORT).show();
        });
        applyFixToAllPhonesButton.setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_WHATSAPP);
            repository.publishCurrentBStateToAllPhones();
            refreshUi();
            Toast.makeText(this, "🌐 Business / Fix QR synced to all phones!", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.updateArattaiAllPhonesButton).setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_ARATTAI);
            Toast.makeText(this, "🌐 Normal images synced to all phones!", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.updateChartAllPhonesButton).setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_CHART);
            Toast.makeText(this, "🌐 Chart images synced to all phones!", Toast.LENGTH_SHORT).show();
        });

        ccSummary = findViewById(R.id.ccSummary);
        findViewById(R.id.ccEditButton).setOnClickListener(v -> showEditCcChartsDialog());
        findViewById(R.id.ccUpdateAllButton).setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_CHART);
            repository.setCcSelectedImages(repository.getCcSelectedImages(), true);
            Toast.makeText(this, "🌐 CC Charts synced to all phones!", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.updatePresetOneAllPhonesButton).setOnClickListener(v -> {
            repository.setPresetText(presetTextInput.getText().toString().trim());
            refreshUi();
            Toast.makeText(this, "🌐 Text 1 updated on ALL phones!", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.updatePresetTwoAllPhonesButton).setOnClickListener(v -> {
            repository.setPresetTextTwo(presetTextTwoInput.getText().toString().trim());
            refreshUi();
            Toast.makeText(this, "🌐 Text 2 updated on ALL phones!", Toast.LENGTH_SHORT).show();
        });

        stTextInput = findViewById(R.id.stTextInput);
        stButtons.put("DB", findViewById(R.id.stBtnDb));
        stButtons.put("SG", findViewById(R.id.stBtnSg));
        stButtons.put("FB", findViewById(R.id.stBtnFb));
        stButtons.put("GB", findViewById(R.id.stBtnGb));
        stButtons.put("GL", findViewById(R.id.stBtnGl));
        stButtons.put("DS", findViewById(R.id.stBtnDs));
        stButtons.put("OF", findViewById(R.id.stBtnOf));
        stButtons.put("HI", findViewById(R.id.stBtnHi));
        for (java.util.Map.Entry<String, Button> entry : stButtons.entrySet()) {
            final String key = entry.getKey();
            entry.getValue().setOnClickListener(v -> selectStKey(key));
        }
        selectStKey("DB");

        findViewById(R.id.stSaveButton).setOnClickListener(v -> {
            repository.setStatusText(selectedStKey, stTextInput.getText().toString(), false);
            Toast.makeText(this, "✅ " + selectedStKey + " Saved locally!", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.stUpdateAllButton).setOnClickListener(v -> {
            repository.setStatusText(selectedStKey, stTextInput.getText().toString(), true);
            Toast.makeText(this, "🌐 " + selectedStKey + " & ST Texts updated on ALL phones!", Toast.LENGTH_SHORT).show();
        });

        arSummary = findViewById(R.id.arSummary);
        arPreviewGrid = findViewById(R.id.arPreviewGrid);
        findViewById(R.id.addArImagesButton).setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_AR_QR));
        findViewById(R.id.clearArImagesButton).setOnClickListener(v -> {
            repository.clearTarget(SequenceImageRepository.TARGET_AR_QR);
            refreshUi();
            Toast.makeText(this, "AR QR images cleared", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.arUpdateAllButton).setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_AR_QR);
            Toast.makeText(this, "🌐 AR QR images updated on ALL phones!", Toast.LENGTH_SHORT).show();
        });

        bAutoModeButton.setOnClickListener(v -> {
            repository.setBAutoMode(true);
            refreshUi();
            Toast.makeText(this, R.string.sequence_b_auto_enabled_toast, Toast.LENGTH_SHORT).show();
        });
        bFixQrModeButton.setOnClickListener(v -> {
            String fixed = repository.getFixedBImageName();
            if (fixed != null) {
                repository.setBAutoMode(false);
                refreshUi();
                Toast.makeText(this, R.string.sequence_b_fixed_toast, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.sequence_select_fix_qr_hint, Toast.LENGTH_SHORT).show();
            }
        });

        addWhatsAppButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_WHATSAPP));
        clearWhatsAppButton.setOnClickListener(v -> clearTarget(SequenceImageRepository.TARGET_WHATSAPP, R.string.sequence_whatsapp_label));
        downloadWhatsAppButton.setOnClickListener(v -> downloadAllForTarget(SequenceImageRepository.TARGET_WHATSAPP));
        addArattaiButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_ARATTAI));
        clearArattaiButton.setOnClickListener(v -> clearTarget(SequenceImageRepository.TARGET_ARATTAI, R.string.sequence_arattai_label));
        downloadArattaiButton.setOnClickListener(v -> downloadAllForTarget(SequenceImageRepository.TARGET_ARATTAI));
        addChartButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_CHART));
        clearChartButton.setOnClickListener(v -> clearTarget(SequenceImageRepository.TARGET_CHART, R.string.sequence_chart_label));
        downloadChartButton.setOnClickListener(v -> downloadAllForTarget(SequenceImageRepository.TARGET_CHART));
        Button addH2hButton = findViewById(R.id.addH2hImagesButton);
        Button clearH2hButton = findViewById(R.id.clearH2hImagesButton);
        Button updateH2hAllButton = findViewById(R.id.updateH2hAllPhonesButton);
        addH2hButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_H2H));
        clearH2hButton.setOnClickListener(v -> {
            repository.clearTarget(SequenceImageRepository.TARGET_H2H);
            refreshUi();
            Toast.makeText(this, "Cleared H (Hand to Hand)", Toast.LENGTH_SHORT).show();
        });
        updateH2hAllButton.setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_H2H);
            Toast.makeText(this, "🌐 H (Hand to Hand) synced to ALL phones!", Toast.LENGTH_SHORT).show();
        });

        Button addMorningButton = findViewById(R.id.addMorningImagesButton);
        Button clearMorningButton = findViewById(R.id.clearMorningImagesButton);
        Button updateMorningAllButton = findViewById(R.id.updateMorningAllPhonesButton);
        addMorningButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_MORNING));
        clearMorningButton.setOnClickListener(v -> {
            repository.clearTarget(SequenceImageRepository.TARGET_MORNING);
            refreshUi();
            Toast.makeText(this, "Cleared M (Morning)", Toast.LENGTH_SHORT).show();
        });
        updateMorningAllButton.setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_MORNING);
            Toast.makeText(this, "🌐 M (Morning) synced to ALL phones!", Toast.LENGTH_SHORT).show();
        });

        Button addExtraAButton = findViewById(R.id.addExtraAImagesButton);
        Button clearExtraAButton = findViewById(R.id.clearExtraAImagesButton);
        Button updateExtraAAllButton = findViewById(R.id.updateExtraAAllPhonesButton);
        addExtraAButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_A));
        clearExtraAButton.setOnClickListener(v -> {
            repository.clearTarget(SequenceImageRepository.TARGET_A);
            refreshUi();
            Toast.makeText(this, "Cleared A (Category A)", Toast.LENGTH_SHORT).show();
        });
        updateExtraAAllButton.setOnClickListener(v -> {
            repository.publishTargetToAllPhones(SequenceImageRepository.TARGET_A);
            Toast.makeText(this, "🌐 A (Category A) synced to ALL phones!", Toast.LENGTH_SHORT).show();
        });
        downloadAllTargetsButton.setOnClickListener(v -> downloadAllTargets());
        savePresetButton.setOnClickListener(v -> {
            repository.setPresetText(presetTextInput.getText().toString().trim());
            refreshUi();
            Toast.makeText(this, R.string.sequence_preset_text_saved, Toast.LENGTH_SHORT).show();
        });
        savePresetTwoButton.setOnClickListener(v -> {
            repository.setPresetTextTwo(presetTextTwoInput.getText().toString().trim());
            refreshUi();
            Toast.makeText(this, R.string.sequence_preset_text_two_saved, Toast.LENGTH_SHORT).show();
        });
        resetButton.setOnClickListener(v -> {
            repository.resetAllSequences();
            refreshUi();
            Toast.makeText(this, R.string.sequence_sequence_restarted, Toast.LENGTH_SHORT).show();
        });
        clearAllButton.setOnClickListener(v -> {
            repository.clearAll();
            refreshUi();
            Toast.makeText(this, R.string.sequence_images_cleared, Toast.LENGTH_SHORT).show();
        });
        openKeyboardSettingsButton.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        refreshUi();
        QrSyncClient.ensureListenerStarted(repository, () -> runOnUiThread(this::refreshUi));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
        QrSyncClient.ensureListenerStarted(repository, () -> runOnUiThread(this::refreshUi));
        QrSyncClient.fetchBStateNow(repository);
    }

    private void openPicker(String target) {
        activeTarget = target;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, REQUEST_PICK_IMAGES);
    }

    private void clearTarget(String target, int labelRes) {
        repository.clearTarget(target);
        refreshUi();
        Toast.makeText(this, getString(R.string.sequence_target_cleared, getString(labelRes)), Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_AR_QR && resultCode == RESULT_OK && data != null && data.getData() != null) {
            File arDest = new File(repository.getImageDir(), "ar_enterprises_qr.jpg");
            try (InputStream in = getContentResolver().openInputStream(data.getData());
                 OutputStream out = new FileOutputStream(arDest, false)) {
                if (in != null) {
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
                    out.flush();
                }
                repository.publishArQrToAllPhones();
                refreshUi();
                Toast.makeText(this, "✅ AR QR updated & synced to all phones!", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, R.string.sequence_images_add_failed, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (requestCode != REQUEST_PICK_IMAGES || resultCode != RESULT_OK || data == null) {
            return;
        }

        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            ClipData clipData = data.getClipData();
            for (int i = 0; i < clipData.getItemCount(); i++) {
                uris.add(clipData.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }

        if (uris.isEmpty()) {
            return;
        }

        List<String> savedNames = new ArrayList<>();
        for (Uri uri : uris) {
            String savedName = copyUriToInternalStorage(uri);
            if (savedName != null) {
                savedNames.add(savedName);
            }
        }

        if (!savedNames.isEmpty()) {
            repository.addImages(activeTarget, savedNames);
            refreshUi();
            Toast.makeText(this, getString(R.string.sequence_images_added_to_target, savedNames.size(), displayName(activeTarget)), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.sequence_images_add_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private String copyUriToInternalStorage(Uri uri) {
        ContentResolver resolver = getContentResolver();
        String originalName = queryDisplayName(uri);
        String extension = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            extension = originalName.substring(dot);
        }
        String storedName = UUID.randomUUID() + extension;
        File outputFile = new File(repository.getImageDir(), storedName);

        try (InputStream inputStream = resolver.openInputStream(uri);
             OutputStream outputStream = new FileOutputStream(outputFile)) {
            if (inputStream == null) {
                return null;
            }
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, read);
            }
            return storedName;
        } catch (Exception e) {
            if (outputFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outputFile.delete();
            }
            return null;
        }
    }

    private String queryDisplayName(Uri uri) {
        Cursor cursor = getContentResolver().query(uri, null, null, null, null);
        if (cursor != null) {
            try {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    String value = cursor.getString(nameIndex);
                    if (value != null) {
                        return value;
                    }
                }
            } finally {
                cursor.close();
            }
        }
        return "image.jpg";
    }

    private String defaultStTextForKey(String key) {
        if ("OF".equals(key)) {
            return "WhatsApp के बाद अब सनी जी Arattai Messenger पर भी हैं! 🚀\n\n"
                    + "🎁 वेलकम ऑफर: ₹100 के साथ ₹100 की गेम बिल्कुल फ्री (सभी ग्राहकों के लिए) 🎉\n\n"
                    + "📲 डाउनलोड करें: https://play.google.com/store/apps/details?id=com.aratai.chat\n\n"
                    + "Powered by Sunny Ji";
        }
        if ("HI".equals(key)) {
            return "भाई 9654080647 WhatsApp पर एक बार \"HI\" भेज देना। 🙏 👉 https://wa.me/919654080647?text=Hi";
        }
        String header = "📍 DELHI BAZAR";
        if ("SG".equals(key)) header = "🙏 SHREE GANESH 🙏";
        else if ("FB".equals(key)) header = "🙏 FARIDABAD 🙏";
        else if ("GB".equals(key)) header = "📍 GHAZIABAD";
        else if ("GL".equals(key)) header = "📍 GALI";
        else if ("DS".equals(key)) header = "📍 DISAWAR";
        return header
                + "\n\n⏰ LAST TIME — RESULT AANE TAK"
                + "\n\n⚡ JAB TAK RESULT NAHI AATA, TAB TAK KAAM DALO"
                + "\n\n👑 POWERED BY SUNNY JI";
    }

    private void showEditCcChartsDialog() {
        List<String> chartNames = repository.getImageNames(SequenceImageRepository.TARGET_CHART);
        if (chartNames.isEmpty()) {
            Toast.makeText(this, "Pehle Chart images add karein!", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> currentSel = repository.getCcSelectedImages();
        String[] labels = new String[chartNames.size()];
        boolean[] checked = new boolean[chartNames.size()];
        for (int i = 0; i < chartNames.size(); i++) {
            String n = chartNames.get(i);
            labels[i] = "c" + (i + 1) + " — " + n;
            checked[i] = currentSel.contains(n);
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("✏️ Edit CC Charts (Select Images)")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save & Update All", (dialog, which) -> {
                    List<String> next = new ArrayList<>();
                    for (int i = 0; i < chartNames.size(); i++) {
                        if (checked[i]) next.add(chartNames.get(i));
                    }
                    repository.setCcSelectedImages(next, true);
                    refreshUi();
                    Toast.makeText(this, "🌐 CC Charts saved & updated on ALL phones!", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Save Only", (dialog, which) -> {
                    List<String> next = new ArrayList<>();
                    for (int i = 0; i < chartNames.size(); i++) {
                        if (checked[i]) next.add(chartNames.get(i));
                    }
                    repository.setCcSelectedImages(next, false);
                    refreshUi();
                    Toast.makeText(this, "✅ CC Charts saved locally!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void selectStKey(String key) {
        selectedStKey = key;
        for (java.util.Map.Entry<String, Button> entry : stButtons.entrySet()) {
            boolean act = key.equals(entry.getKey());
            entry.getValue().setBackgroundColor(act ? 0xFF0284C7 : 0xFFE5E7EB);
            entry.getValue().setTextColor(act ? 0xFFFFFFFF : 0xFF111827);
        }
        if (stTextInput != null) {
            stTextInput.setText(repository.getStatusText(key, defaultStTextForKey(key)));
            stTextInput.setSelection(stTextInput.getText().length());
        }
    }

    private void refreshUi() {
        String presetText = repository.getPresetText();
        String presetTextTwo = repository.getPresetTextTwo();
        if (!presetTextInput.hasFocus() && !presetText.equals(presetTextInput.getText().toString())) {
            presetTextInput.setText(presetText);
            presetTextInput.setSelection(presetTextInput.getText().length());
        }
        if (!presetTextTwoInput.hasFocus() && !presetTextTwo.equals(presetTextTwoInput.getText().toString())) {
            presetTextTwoInput.setText(presetTextTwo);
            presetTextTwoInput.setSelection(presetTextTwoInput.getText().length());
        }

        whatsappSummary.setText(buildSummary(SequenceImageRepository.TARGET_WHATSAPP, getString(R.string.sequence_whatsapp_label)));
        arattaiSummary.setText(buildSummary(SequenceImageRepository.TARGET_ARATTAI, getString(R.string.sequence_arattai_label)));
        chartSummary.setText(buildSummary(SequenceImageRepository.TARGET_CHART, getString(R.string.sequence_chart_label)));

        boolean isBAuto = repository.isBAutoMode() || repository.getFixedBImageName() == null;
        bAutoModeButton.setBackgroundColor(isBAuto ? 0xFF16A34A : 0xFFE5E7EB);
        bAutoModeButton.setTextColor(isBAuto ? 0xFFFFFFFF : 0xFF111827);
        bFixQrModeButton.setBackgroundColor(!isBAuto ? 0xFF0284C7 : 0xFFE5E7EB);
        bFixQrModeButton.setTextColor(!isBAuto ? 0xFFFFFFFF : 0xFF111827);
        String fixedBName = repository.getFixedBImageName();
        if (!isBAuto && fixedBName != null) {
            int fixedIdx = repository.getImageNames(SequenceImageRepository.TARGET_WHATSAPP).indexOf(fixedBName);
            bFixQrModeButton.setText(fixedIdx >= 0 ? "Fix QR: b" + (fixedIdx + 1) + "_qr" : getString(R.string.sequence_set_fix_qr));
        } else {
            bFixQrModeButton.setText(R.string.sequence_set_fix_qr);
        }
        boolean syncAllOn = repository.isSyncAllPhonesEnabled();
        syncAllPhonesToggleButton.setText("🟢 Pure Firebase Sync: Always ON");
        syncAllPhonesToggleButton.setBackgroundColor(0xFF16A34A);
        syncAllPhonesToggleButton.setTextColor(0xFFFFFFFF);
        applyFixToAllPhonesButton.setBackgroundColor(0xFF0EA5E9);
        applyFixToAllPhonesButton.setTextColor(0xFFFFFFFF);

        if (arSummary != null) {
            arSummary.setText(buildSummary(SequenceImageRepository.TARGET_AR_QR, "AR QR"));
        }
        if (arPreviewGrid != null) {
            renderPreviewGrid(arPreviewGrid, SequenceImageRepository.TARGET_AR_QR, "ar");
        }
        if (ccSummary != null) {
            List<String> chartNames = repository.getImageNames(SequenceImageRepository.TARGET_CHART);
            List<String> ccSel = repository.getCcSelectedImages();
            if (ccSel.isEmpty()) {
                ccSummary.setText("Default: Morning + Hand-to-Hand (" + chartNames.size() + " charts available). Tap Edit CC Charts to customize.");
            } else {
                StringBuilder sb = new StringBuilder("Selected for CC (" + ccSel.size() + "): ");
                for (int i = 0; i < ccSel.size(); i++) {
                    int idx = chartNames.indexOf(ccSel.get(i));
                    if (i > 0) sb.append(", ");
                    sb.append(idx >= 0 ? ("c" + (idx + 1)) : ccSel.get(i));
                }
                ccSummary.setText(sb.toString());
            }
        }
        renderPreviewGrid(whatsappPreviewGrid, SequenceImageRepository.TARGET_WHATSAPP, "b");
        renderPreviewGrid(arattaiPreviewGrid, SequenceImageRepository.TARGET_ARATTAI, "n");
        renderPreviewGrid(chartPreviewGrid, SequenceImageRepository.TARGET_CHART, "c");
        if (h2hSummary != null) {
            h2hSummary.setText(buildSummary(SequenceImageRepository.TARGET_H2H, "H (Hand to Hand)"));
        }
        if (h2hPreviewGrid != null) {
            renderPreviewGrid(h2hPreviewGrid, SequenceImageRepository.TARGET_H2H, "h");
        }
        if (morningSummary != null) {
            morningSummary.setText(buildSummary(SequenceImageRepository.TARGET_MORNING, "M (Morning)"));
        }
        if (morningPreviewGrid != null) {
            renderPreviewGrid(morningPreviewGrid, SequenceImageRepository.TARGET_MORNING, "m");
        }
        if (extraASummary != null) {
            extraASummary.setText(buildSummary(SequenceImageRepository.TARGET_A, "A (Category A)"));
        }
        if (extraAPreviewGrid != null) {
            renderPreviewGrid(extraAPreviewGrid, SequenceImageRepository.TARGET_A, "a");
        }

        int totalImages = repository.getImageNames(SequenceImageRepository.TARGET_WHATSAPP).size()
                + repository.getImageNames(SequenceImageRepository.TARGET_ARATTAI).size()
                + repository.getImageNames(SequenceImageRepository.TARGET_CHART).size();

        if (totalImages == 0) {
            statusText.setText(R.string.sequence_no_images_loaded);
            helperText.setText(R.string.sequence_setup_hint);
            return;
        }

        statusText.setText(getString(R.string.sequence_backend_ready_status, totalImages));
        String presetState = presetText.isEmpty() && presetTextTwo.isEmpty()
                ? getString(R.string.sequence_no_preset_saved)
                : getString(R.string.sequence_preset_ready);
        helperText.setText(getString(R.string.sequence_keyboard_hint, presetState));
    }

    private String buildSummary(String target, String label) {
        int total = repository.getImageNames(target).size();
        int remaining = repository.getRemainingCount(target);
        return getString(R.string.sequence_target_summary, label, total, remaining);
    }

    private String displayName(String target) {
        if (SequenceImageRepository.TARGET_ARATTAI.equals(target)) {
            return getString(R.string.sequence_arattai_label);
        }
        if (SequenceImageRepository.TARGET_CHART.equals(target)) {
            return getString(R.string.sequence_chart_label);
        }
        if (SequenceImageRepository.TARGET_H2H.equals(target)) {
            return "H (Hand to Hand)";
        }
        if (SequenceImageRepository.TARGET_MORNING.equals(target)) {
            return "M (Morning)";
        }
        if (SequenceImageRepository.TARGET_A.equals(target)) {
            return "A (Category A)";
        }
        return getString(R.string.sequence_whatsapp_label);
    }

    private void renderPreviewGrid(GridLayout gridLayout, String target, String shortcutLabel) {
        gridLayout.removeAllViews();
        List<String> imageNames = repository.getImageNames(target);
        LayoutInflater inflater = LayoutInflater.from(this);

        if (imageNames.isEmpty()) {
            View emptyView = inflater.inflate(R.layout.sequence_image_preview_item, gridLayout, false);
            ImageView previewImage = emptyView.findViewById(R.id.previewImage);
            TextView previewName = emptyView.findViewById(R.id.previewName);
            Button deleteButton = emptyView.findViewById(R.id.deleteImageButton);
            Button updateSingleBtn = emptyView.findViewById(R.id.updateSingleImageAllPhonesButton);
            previewImage.setImageResource(android.R.drawable.ic_menu_report_image);
            previewName.setText(getString(R.string.sequence_no_images_for_target, displayName(target)));
            deleteButton.setVisibility(View.GONE);
            if (updateSingleBtn != null) updateSingleBtn.setVisibility(View.GONE);
            gridLayout.addView(emptyView);
            return;
        }

        int currentIndex = repository.getCurrentIndex(target);
        boolean isWhatsappTarget = SequenceImageRepository.TARGET_WHATSAPP.equals(target);
        String fixedBName = isWhatsappTarget ? repository.getFixedBImageName() : null;
        boolean isBAuto = !isWhatsappTarget || repository.isBAutoMode() || fixedBName == null;

        for (int i = 0; i < imageNames.size(); i++) {
            String imageName = imageNames.get(i);
            View itemView = inflater.inflate(R.layout.sequence_image_preview_item, gridLayout, false);
            ImageView previewImage = itemView.findViewById(R.id.previewImage);
            TextView previewName = itemView.findViewById(R.id.previewName);
            Button deleteButton = itemView.findViewById(R.id.deleteImageButton);
            Button updateSingleBtn = itemView.findViewById(R.id.updateSingleImageAllPhonesButton);
            Button setFixQrButton = itemView.findViewById(R.id.setFixQrButton);

            File imageFile = new File(repository.getImageDir(), imageName);
            if (imageFile.exists()) {
                previewImage.setImageBitmap(BitmapFactory.decodeFile(imageFile.getAbsolutePath()));
            } else {
                previewImage.setImageResource(android.R.drawable.ic_menu_report_image);
            }

            boolean isThisFixed = isWhatsappTarget && !isBAuto && imageName.equals(fixedBName);
            String state = isThisFixed
                    ? "FIXED"
                    : (i < currentIndex ? "sent" : (i == currentIndex ? "next" : "queued"));
            String previewTitle = shortcutLabel + (i + 1) + "_qr (" + state + ")";
            previewName.setText(previewTitle);
            if (imageFile.exists()) {
                String downloadPrefix = shortcutLabel + (i + 1) + "_";
                previewImage.setOnClickListener(v -> showFullScreenImageDialog(target, imageFile, previewTitle, downloadPrefix));
            } else {
                previewImage.setOnClickListener(null);
            }
            deleteButton.setOnClickListener(v -> {
                if (repository.removeImage(target, imageName)) {
                    refreshUi();
                    Toast.makeText(this, getString(R.string.sequence_single_image_deleted, displayName(target)), Toast.LENGTH_SHORT).show();
                }
            });
            if (updateSingleBtn != null) {
                final int imgNum = i + 1;
                updateSingleBtn.setOnClickListener(v -> {
                    repository.publishSingleImageToAllPhones(target, imageName);
                    Toast.makeText(this, "🌐 " + shortcutLabel + imgNum + " updated on ALL phones!", Toast.LENGTH_SHORT).show();
                });
            }
            if (isWhatsappTarget) {
                setFixQrButton.setVisibility(View.VISIBLE);
                if (isThisFixed) {
                    setFixQrButton.setText(R.string.sequence_fixed_qr_active);
                    setFixQrButton.setBackgroundColor(0xFF16A34A);
                    setFixQrButton.setTextColor(0xFFFFFFFF);
                } else {
                    setFixQrButton.setText(R.string.sequence_set_fix_qr);
                    setFixQrButton.setBackgroundColor(0xFFE5E7EB);
                    setFixQrButton.setTextColor(0xFF111827);
                }
                setFixQrButton.setOnClickListener(v -> {
                    repository.setFixedBImageName(imageName);
                    refreshUi();
                    Toast.makeText(this, R.string.sequence_b_fixed_toast, Toast.LENGTH_SHORT).show();
                });
            } else {
                setFixQrButton.setVisibility(View.GONE);
            }
            gridLayout.addView(itemView);
        }
    }

    private void showFullScreenImageDialog(String target, File imageFile, String title, String downloadPrefix) {
        if (!imageFile.exists()) {
            Toast.makeText(this, R.string.sequence_image_download_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(32, 24, 24, 24);
        topBar.setBackgroundColor(0xFF111827);

        TextView titleView = new TextView(this);
        titleView.setText(getDownloadFolderName(target) + " • " + title);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(16f);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button closeButton = new Button(this);
        closeButton.setText(R.string.sequence_close);
        closeButton.setAllCaps(false);
        closeButton.setTextColor(Color.WHITE);
        closeButton.setBackgroundColor(0xFF374151);
        closeButton.setOnClickListener(v -> dialog.dismiss());

        topBar.addView(titleView);
        topBar.addView(closeButton);

        ImageView fullImageView = new ImageView(this);
        fullImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fullImageView.setBackgroundColor(Color.BLACK);
        fullImageView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        fullImageView.setImageBitmap(BitmapFactory.decodeFile(imageFile.getAbsolutePath()));

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(32, 20, 32, 28);
        bottomBar.setBackgroundColor(0xFF111827);

        Button downloadButton = new Button(this);
        downloadButton.setText(R.string.sequence_download_image);
        downloadButton.setAllCaps(false);
        downloadButton.setTextColor(Color.WHITE);
        downloadButton.setBackgroundColor(0xFF16A34A);
        downloadButton.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        downloadButton.setOnClickListener(v -> {
            String folderName = getDownloadFolderName(target);
            String exportName = buildExportFileName(downloadPrefix, imageFile.getName());
            if (saveImageToPublicFolder(folderName, imageFile, exportName)) {
                Toast.makeText(this, getString(R.string.sequence_image_downloaded, folderName), Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.sequence_image_download_failed, Toast.LENGTH_SHORT).show();
            }
        });

        bottomBar.addView(downloadButton);

        root.addView(topBar);
        root.addView(fullImageView);
        root.addView(bottomBar);

        dialog.setContentView(root);
        dialog.show();
    }

    private void downloadAllForTarget(String target) {
        List<String> imageNames = repository.getImageNames(target);
        String folderName = getDownloadFolderName(target);
        if (imageNames.isEmpty()) {
            Toast.makeText(this, getString(R.string.sequence_no_images_to_download, folderName), Toast.LENGTH_SHORT).show();
            return;
        }
        int savedCount = exportTargetImages(target, folderName, imageNames);
        if (savedCount > 0) {
            Toast.makeText(this, getString(R.string.sequence_all_images_downloaded, savedCount, folderName), Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, R.string.sequence_image_download_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void downloadAllTargets() {
        int totalSaved = 0;
        String[] targets = {
                SequenceImageRepository.TARGET_WHATSAPP,
                SequenceImageRepository.TARGET_ARATTAI,
                SequenceImageRepository.TARGET_CHART
        };
        for (String target : targets) {
            List<String> imageNames = repository.getImageNames(target);
            if (!imageNames.isEmpty()) {
                totalSaved += exportTargetImages(target, getDownloadFolderName(target), imageNames);
            }
        }
        if (totalSaved > 0) {
            Toast.makeText(this, getString(R.string.sequence_all_targets_downloaded, totalSaved), Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, R.string.sequence_no_images_loaded, Toast.LENGTH_SHORT).show();
        }
    }

    private int exportTargetImages(String target, String folderName, List<String> imageNames) {
        String prefix = shortcutPrefixForTarget(target);
        int savedCount = 0;
        for (int i = 0; i < imageNames.size(); i++) {
            File imageFile = new File(repository.getImageDir(), imageNames.get(i));
            if (!imageFile.exists()) {
                continue;
            }
            String exportName = buildExportFileName(prefix + (i + 1) + "_", imageFile.getName());
            if (saveImageToPublicFolder(folderName, imageFile, exportName)) {
                savedCount++;
            }
        }
        return savedCount;
    }

    private String shortcutPrefixForTarget(String target) {
        if (SequenceImageRepository.TARGET_ARATTAI.equals(target)) {
            return "n";
        }
        if (SequenceImageRepository.TARGET_CHART.equals(target)) {
            return "c";
        }
        if (SequenceImageRepository.TARGET_H2H.equals(target)) {
            return "h";
        }
        if (SequenceImageRepository.TARGET_MORNING.equals(target)) {
            return "m";
        }
        if (SequenceImageRepository.TARGET_A.equals(target)) {
            return "a";
        }
        return "b";
    }

    private String getDownloadFolderName(String target) {
        if (SequenceImageRepository.TARGET_ARATTAI.equals(target)) {
            return "HeliBoard_Normal";
        }
        if (SequenceImageRepository.TARGET_CHART.equals(target)) {
            return "HeliBoard_Chart";
        }
        return "HeliBoard_Business";
    }

    private String buildExportFileName(String prefix, String originalName) {
        String cleanName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!cleanName.toLowerCase(Locale.US).startsWith(prefix.toLowerCase(Locale.US))) {
            return prefix + cleanName;
        }
        return cleanName;
    }

    private String getMimeType(String fileName) {
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    private boolean saveImageToPublicFolder(String folderName, File sourceFile, String exportName) {
        String mimeType = getMimeType(exportName);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, exportName);
            values.put(MediaStore.Images.Media.MIME_TYPE, mimeType);
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + folderName);
            values.put(MediaStore.Images.Media.IS_PENDING, 1);

            Uri itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (itemUri == null) {
                return false;
            }
            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = resolver.openOutputStream(itemUri)) {
                if (out == null) {
                    resolver.delete(itemUri, null, null);
                    return false;
                }
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING, 0);
                resolver.update(itemUri, values, null, null);
                return true;
            } catch (Exception e) {
                resolver.delete(itemUri, null, null);
                return false;
            }
        } else {
            File picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
            File targetDir = new File(picturesDir, folderName);
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                return false;
            }
            File destFile = new File(targetDir, exportName);
            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = new FileOutputStream(destFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                MediaScannerConnection.scanFile(this, new String[]{destFile.getAbsolutePath()}, new String[]{mimeType}, null);
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }
}
