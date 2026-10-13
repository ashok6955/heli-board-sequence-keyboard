package helium314.keyboard.latin.sequence;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import helium314.keyboard.latin.R;
import helium314.keyboard.settings.SettingsActivity;

public class SequenceSetupActivity extends Activity {
    private static final int REQUEST_PICK_IMAGES = 1001;
    private SequenceImageRepository repository;
    private TextView statusText;
    private TextView helperText;
    private TextView whatsappSummary;
    private TextView arattaiSummary;
    private TextView chartSummary;
    private TextView businessModeText;
    private GridLayout whatsappPreviewGrid;
    private GridLayout arattaiPreviewGrid;
    private GridLayout chartPreviewGrid;
    private EditText presetTextInput;
    private EditText presetTextTwoInput;
    private String activeTarget = SequenceImageRepository.TARGET_WHATSAPP;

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
        businessModeText = findViewById(R.id.businessModeText);
        TextView appVersionText = findViewById(R.id.appVersionText);
        appVersionText.setText(getInstalledVersionLabel());
        whatsappPreviewGrid = findViewById(R.id.whatsappPreviewGrid);
        arattaiPreviewGrid = findViewById(R.id.arattaiPreviewGrid);
        chartPreviewGrid = findViewById(R.id.chartPreviewGrid);
        presetTextInput = findViewById(R.id.presetTextInput);
        presetTextTwoInput = findViewById(R.id.presetTextTwoInput);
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
        Button openKeyboardSettingsButton = findViewById(R.id.openKeyboardSettingsButton);
        Button setBusinessAutoButton = findViewById(R.id.setBusinessAutoButton);
        Button chooseBusinessFixedButton = findViewById(R.id.chooseBusinessFixedButton);

        addWhatsAppButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_WHATSAPP));
        clearWhatsAppButton.setOnClickListener(v -> clearTarget(SequenceImageRepository.TARGET_WHATSAPP, R.string.sequence_whatsapp_label));
        addArattaiButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_ARATTAI));
        clearArattaiButton.setOnClickListener(v -> clearTarget(SequenceImageRepository.TARGET_ARATTAI, R.string.sequence_arattai_label));
        addChartButton.setOnClickListener(v -> openPicker(SequenceImageRepository.TARGET_CHART));
        clearChartButton.setOnClickListener(v -> clearTarget(SequenceImageRepository.TARGET_CHART, R.string.sequence_chart_label));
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
        setBusinessAutoButton.setOnClickListener(v -> {
            repository.setBusinessFixedImage(null);
            refreshUi();
            Toast.makeText(this, R.string.sequence_business_auto_enabled, Toast.LENGTH_SHORT).show();
        });
        chooseBusinessFixedButton.setOnClickListener(v -> chooseBusinessFixedImage());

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
        Toast.makeText(this, getString(R.string.sequence_target_cleared, getString(labelRes)), Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, getString(R.string.sequence_images_added_to_target, savedNames.size(), displayName(activeTarget)), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.sequence_images_add_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private String copyUriToInternalStorage(Uri uri) {
        ContentResolver resolver = getContentResolver();
        String originalName = queryDisplayName(uri);
        String mimeType = resolver.getType(uri);
        String extension = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            extension = originalName.substring(dot);
        }
        boolean convertWebpToPng = ".webp".equalsIgnoreCase(extension) || "image/webp".equalsIgnoreCase(mimeType);
        if (convertWebpToPng) {
            String storedName = UUID.randomUUID() + ".png";
            File outputFile = new File(repository.getImageDir(), storedName);
            try (InputStream inputStream = resolver.openInputStream(uri)) {
                if (inputStream == null) {
                    return null;
                }
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                if (bitmap == null) {
                    return null;
                }
                try (OutputStream outputStream = new FileOutputStream(outputFile)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream);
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

    private void refreshUi() {
        String fixedBusinessImage = repository.getBusinessFixedImage();
        businessModeText.setText(fixedBusinessImage.isEmpty()
                ? getString(R.string.sequence_business_auto_status)
                : getString(R.string.sequence_business_fixed_status,
                repository.getImageNames(SequenceImageRepository.TARGET_WHATSAPP).indexOf(fixedBusinessImage) + 1));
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

        whatsappSummary.setText(buildSummary(SequenceImageRepository.TARGET_WHATSAPP, getString(R.string.sequence_whatsapp_label)));
        arattaiSummary.setText(buildSummary(SequenceImageRepository.TARGET_ARATTAI, getString(R.string.sequence_arattai_label)));
        chartSummary.setText(buildSummary(SequenceImageRepository.TARGET_CHART, getString(R.string.sequence_chart_label)));
        renderPreviewGrid(whatsappPreviewGrid, SequenceImageRepository.TARGET_WHATSAPP, "B");
        renderPreviewGrid(arattaiPreviewGrid, SequenceImageRepository.TARGET_ARATTAI, "N");
        renderPreviewGrid(chartPreviewGrid, SequenceImageRepository.TARGET_CHART, "C");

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

    private void chooseBusinessFixedImage() {
        List<String> names = repository.getImageNames(SequenceImageRepository.TARGET_WHATSAPP);
        if (names.isEmpty()) {
            Toast.makeText(this, R.string.sequence_no_images_loaded, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[names.size()];
        for (int index = 0; index < names.size(); index++) {
            options[index] = getString(R.string.sequence_picker_item, index + 1);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.sequence_choose_business_qr)
                .setItems(options, (dialog, which) -> {
                    repository.setBusinessFixedImage(names.get(which));
                    refreshUi();
                    Toast.makeText(this, getString(R.string.sequence_business_fixed_enabled, which + 1), Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private String getInstalledVersionLabel() {
        try {
            android.content.pm.PackageInfo info = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            long code = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P
                    ? info.getLongVersionCode() : info.versionCode;
            return "Installed version: " + info.versionName + " (build " + code + ")";
        } catch (Exception ignored) {
            return "Installed version: unavailable";
        }
    }

    private String buildSummary(String target, String label) {
        int total = repository.getImageNames(target).size();
        int sent = repository.getSentCount(target);
        int remaining = repository.getRemainingCount(target);
        return getString(R.string.sequence_target_summary, label, total, sent, remaining);
    }

    private String displayName(String target) {
        if (SequenceImageRepository.TARGET_ARATTAI.equals(target)) {
            return getString(R.string.sequence_arattai_label);
        }
        if (SequenceImageRepository.TARGET_CHART.equals(target)) {
            return getString(R.string.sequence_chart_label);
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
            View previewStatusLight = emptyView.findViewById(R.id.previewStatusLight);
            TextView previewName = emptyView.findViewById(R.id.previewName);
            Button deleteButton = emptyView.findViewById(R.id.deleteImageButton);
            previewImage.setImageResource(android.R.drawable.ic_menu_report_image);
            previewStatusLight.setVisibility(View.GONE);
            previewName.setText(getString(R.string.sequence_no_images_for_target, displayName(target)));
            deleteButton.setVisibility(View.GONE);
            gridLayout.addView(emptyView);
            return;
        }

        int currentIndex = repository.getCurrentIndex(target);
        int sentCount = repository.getSentCount(target);
        for (int i = 0; i < imageNames.size(); i++) {
            String imageName = imageNames.get(i);
            int displayIndex = i + 1;
            View itemView = inflater.inflate(R.layout.sequence_image_preview_item, gridLayout, false);
            ImageView previewImage = itemView.findViewById(R.id.previewImage);
            View previewStatusLight = itemView.findViewById(R.id.previewStatusLight);
            TextView previewName = itemView.findViewById(R.id.previewName);
            Button deleteButton = itemView.findViewById(R.id.deleteImageButton);

            File imageFile = new File(repository.getImageDir(), imageName);
            if (imageFile.exists()) {
                previewImage.setImageBitmap(BitmapFactory.decodeFile(imageFile.getAbsolutePath()));
            } else {
                previewImage.setImageResource(android.R.drawable.ic_menu_report_image);
            }

            String state;
            if (sentCount >= imageNames.size()) {
                state = getString(R.string.sequence_state_sent);
            } else if (i < sentCount) {
                state = getString(R.string.sequence_state_sent);
            } else if (i == currentIndex) {
                state = getString(R.string.sequence_state_next);
            } else {
                state = getString(R.string.sequence_state_pending);
            }
            previewName.setText(getString(R.string.sequence_preview_label, shortcutLabel, displayIndex, state));
            previewStatusLight.setBackgroundTintList(ColorStateList.valueOf(statusColor(state)));
            previewImage.setOnClickListener(v -> showFullImagePreview(imageFile, displayName(target), displayIndex));
            itemView.setOnClickListener(v -> showFullImagePreview(imageFile, displayName(target), displayIndex));
            deleteButton.setOnClickListener(v -> {
                if (repository.removeImage(target, imageName)) {
                    refreshUi();
                    Toast.makeText(this, getString(R.string.sequence_single_image_deleted, displayName(target)), Toast.LENGTH_SHORT).show();
                }
            });
            gridLayout.addView(itemView);
        }
    }

    private void showFullImagePreview(File imageFile, String targetLabel, int index) {
        if (!imageFile.exists()) {
            Toast.makeText(this, R.string.sequence_image_preview_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = LayoutInflater.from(this).inflate(R.layout.sequence_full_image_preview, null, false);
        ImageView imageView = dialogView.findViewById(R.id.fullPreviewImage);
        TextView titleView = dialogView.findViewById(R.id.fullPreviewTitle);
        imageView.setImageBitmap(BitmapFactory.decodeFile(imageFile.getAbsolutePath()));
        titleView.setText(getString(R.string.sequence_full_preview_title, targetLabel, index));

        new AlertDialog.Builder(this)
                .setView(dialogView)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private int statusColor(String state) {
        if (getString(R.string.sequence_state_sent).equals(state)) {
            return 0xFF2E7D32;
        }
        if (getString(R.string.sequence_state_next).equals(state)) {
            return 0xFFF9A825;
        }
        return 0xFFC62828;
    }
}
