package com.nityam.imagesequencekeyboard;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_PICK_IMAGES = 1001;

    private ImageSequenceRepository repository;
    private ArrayAdapter<String> adapter;
    private TextView statusText;
    private TextView helperText;
    private TextView whatsappSummary;
    private TextView arattaiSummary;
    private TextView chartSummary;
    private EditText presetTextInput;
    private EditText presetTextTwoInput;
    private String activeTarget = ImageSequenceRepository.TARGET_WHATSAPP;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        repository = new ImageSequenceRepository(this);
        statusText = findViewById(R.id.statusText);
        helperText = findViewById(R.id.helperText);
        whatsappSummary = findViewById(R.id.whatsappSummary);
        arattaiSummary = findViewById(R.id.arattaiSummary);
        chartSummary = findViewById(R.id.chartSummary);
        presetTextInput = findViewById(R.id.presetTextInput);
        presetTextTwoInput = findViewById(R.id.presetTextTwoInput);
        ListView listView = findViewById(R.id.imageList);
        Button addWhatsAppButton = findViewById(R.id.addWhatsAppImagesButton);
        Button clearWhatsAppButton = findViewById(R.id.clearWhatsAppImagesButton);
        Button addArattaiButton = findViewById(R.id.addArattaiImagesButton);
        Button clearArattaiButton = findViewById(R.id.clearArattaiImagesButton);
        Button addChartButton = findViewById(R.id.addChartImagesButton);
        Button clearChartButton = findViewById(R.id.clearChartImagesButton);
        Button savePresetButton = findViewById(R.id.savePresetButton);
        Button savePresetTwoButton = findViewById(R.id.savePresetTwoButton);
        Button resetButton = findViewById(R.id.resetSequenceButton);
        Button clearAllButton = findViewById(R.id.clearAllButton);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        listView.setAdapter(adapter);

        addWhatsAppButton.setOnClickListener(v -> openPicker(ImageSequenceRepository.TARGET_WHATSAPP));
        clearWhatsAppButton.setOnClickListener(v -> clearTarget(ImageSequenceRepository.TARGET_WHATSAPP, R.string.whatsapp_label));
        addArattaiButton.setOnClickListener(v -> openPicker(ImageSequenceRepository.TARGET_ARATTAI));
        clearArattaiButton.setOnClickListener(v -> clearTarget(ImageSequenceRepository.TARGET_ARATTAI, R.string.arattai_label));
        addChartButton.setOnClickListener(v -> openPicker(ImageSequenceRepository.TARGET_CHART));
        clearChartButton.setOnClickListener(v -> clearTarget(ImageSequenceRepository.TARGET_CHART, R.string.chart_label));
        savePresetButton.setOnClickListener(v -> {
            repository.setPresetText(presetTextInput.getText().toString().trim());
            refreshUi();
            Toast.makeText(this, R.string.preset_text_saved, Toast.LENGTH_SHORT).show();
        });
        savePresetTwoButton.setOnClickListener(v -> {
            repository.setPresetTextTwo(presetTextTwoInput.getText().toString().trim());
            refreshUi();
            Toast.makeText(this, R.string.preset_text_two_saved, Toast.LENGTH_SHORT).show();
        });
        resetButton.setOnClickListener(v -> {
            repository.resetAllSequences();
            refreshUi();
            Toast.makeText(this, R.string.sequence_restarted, Toast.LENGTH_SHORT).show();
        });
        clearAllButton.setOnClickListener(v -> {
            repository.clearAll();
            refreshUi();
            Toast.makeText(this, R.string.images_cleared, Toast.LENGTH_SHORT).show();
        });

        refreshUi();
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
        Toast.makeText(this, getString(R.string.target_cleared, getString(labelRes)), Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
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
            Toast.makeText(this, getString(R.string.images_added_to_target, savedNames.size(), displayName(activeTarget)), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.images_add_failed, Toast.LENGTH_SHORT).show();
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

    private void refreshUi() {
        String presetText = repository.getPresetText();
        String presetTextTwo = repository.getPresetTextTwo();
        if (!presetText.equals(presetTextInput.getText().toString())) {
            presetTextInput.setText(presetText);
            presetTextInput.setSelection(presetTextInput.getText().length());
        }
        if (!presetTextTwo.equals(presetTextTwoInput.getText().toString())) {
            presetTextTwoInput.setText(presetTextTwo);
            presetTextTwoInput.setSelection(presetTextTwoInput.getText().length());
        }

        whatsappSummary.setText(buildSummary(ImageSequenceRepository.TARGET_WHATSAPP, getString(R.string.whatsapp_label)));
        arattaiSummary.setText(buildSummary(ImageSequenceRepository.TARGET_ARATTAI, getString(R.string.arattai_label)));
        chartSummary.setText(buildSummary(ImageSequenceRepository.TARGET_CHART, getString(R.string.chart_label)));

        List<String> rows = new ArrayList<>();
        rows.addAll(repository.getDisplayRows(ImageSequenceRepository.TARGET_WHATSAPP, "B"));
        rows.addAll(repository.getDisplayRows(ImageSequenceRepository.TARGET_ARATTAI, "N"));
        rows.addAll(repository.getDisplayRows(ImageSequenceRepository.TARGET_CHART, "C"));
        adapter.clear();
        adapter.addAll(rows);
        adapter.notifyDataSetChanged();

        int totalImages = repository.getImageNames(ImageSequenceRepository.TARGET_WHATSAPP).size()
                + repository.getImageNames(ImageSequenceRepository.TARGET_ARATTAI).size()
                + repository.getImageNames(ImageSequenceRepository.TARGET_CHART).size();

        if (totalImages == 0) {
            statusText.setText(R.string.no_images_loaded);
            helperText.setText(R.string.setup_hint);
            return;
        }

        statusText.setText(getString(R.string.backend_ready_status, totalImages));
        String presetState = presetText.isEmpty() && presetTextTwo.isEmpty()
                ? getString(R.string.no_preset_saved)
                : getString(R.string.preset_ready);
        helperText.setText(getString(R.string.keyboard_hint, presetState));
    }

    private String buildSummary(String target, String label) {
        int total = repository.getImageNames(target).size();
        int remaining = repository.getRemainingCount(target);
        return getString(R.string.target_summary, label, total, remaining);
    }

    private String displayName(String target) {
        if (ImageSequenceRepository.TARGET_ARATTAI.equals(target)) {
            return getString(R.string.arattai_label);
        }
        if (ImageSequenceRepository.TARGET_CHART.equals(target)) {
            return getString(R.string.chart_label);
        }
        return getString(R.string.whatsapp_label);
    }
}
