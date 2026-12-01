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

    private SequenceImageRepository repository;
    private TextView statusText;
    private TextView helperText;
    private TextView whatsappSummary;
    private TextView arattaiSummary;
    private TextView chartSummary;
    private GridLayout whatsappPreviewGrid;
    private GridLayout arattaiPreviewGrid;
    private GridLayout chartPreviewGrid;
    private EditText presetTextInput;
    private EditText presetTextTwoInput;
    private Button bAutoModeButton;
    private Button bFixQrModeButton;
    private Button syncAllPhonesToggleButton;
    private Button applyFixToAllPhonesButton;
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
        whatsappPreviewGrid = findViewById(R.id.whatsappPreviewGrid);
        arattaiPreviewGrid = findViewById(R.id.arattaiPreviewGrid);
        chartPreviewGrid = findViewById(R.id.chartPreviewGrid);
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

        syncAllPhonesToggleButton.setOnClickListener(v -> {
            boolean next = !repository.isSyncAllPhonesEnabled();
            repository.setSyncAllPhonesEnabled(next);
            refreshUi();
            Toast.makeText(this, next ? "🌐 Auto-Sync All Phones ON" : "🌐 Auto-Sync All Phones OFF", Toast.LENGTH_SHORT).show();
        });
        applyFixToAllPhonesButton.setOnClickListener(v -> {
            repository.publishCurrentBStateToAllPhones();
            Toast.makeText(this, R.string.sequence_synced_all_toast, Toast.LENGTH_SHORT).show();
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
        QrSyncClient.ensureListenerStarted(repository, this::refreshUi);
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
        syncAllPhonesToggleButton.setText(syncAllOn ? R.string.sequence_sync_all_on : R.string.sequence_sync_all_off);
        syncAllPhonesToggleButton.setBackgroundColor(syncAllOn ? 0xFF7C3AED : 0xFFE5E7EB);
        syncAllPhonesToggleButton.setTextColor(syncAllOn ? 0xFFFFFFFF : 0xFF111827);
        applyFixToAllPhonesButton.setBackgroundColor(0xFF0EA5E9);
        applyFixToAllPhonesButton.setTextColor(0xFFFFFFFF);
        renderPreviewGrid(whatsappPreviewGrid, SequenceImageRepository.TARGET_WHATSAPP, "b");
        renderPreviewGrid(arattaiPreviewGrid, SequenceImageRepository.TARGET_ARATTAI, "n");
        renderPreviewGrid(chartPreviewGrid, SequenceImageRepository.TARGET_CHART, "c");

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
            previewImage.setImageResource(android.R.drawable.ic_menu_report_image);
            previewName.setText(getString(R.string.sequence_no_images_for_target, displayName(target)));
            deleteButton.setVisibility(View.GONE);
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
