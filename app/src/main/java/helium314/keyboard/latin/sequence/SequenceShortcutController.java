package helium314.keyboard.latin.sequence;

import android.content.ClipDescription;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.MimeTypeMap;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.inputmethod.InputConnectionCompat;
import androidx.core.view.inputmethod.InputContentInfoCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import helium314.keyboard.latin.LatinIME;
import helium314.keyboard.latin.R;

public class SequenceShortcutController {
    private static final String PACKAGE_WHATSAPP = "com.whatsapp";
    private static final String PACKAGE_ARATTAI = "com.zoho.chat";

    private final LatinIME ime;
    private final SequenceImageRepository repository;
    private View boundRoot;

    public SequenceShortcutController(LatinIME ime) {
        this.ime = ime;
        this.repository = new SequenceImageRepository(ime);
    }

    public void bind(View root) {
        boundRoot = root;
        bindClick(root, R.id.sequenceShortcutWhatsapp, () -> sendNextImage(SequenceImageRepository.TARGET_WHATSAPP, PACKAGE_WHATSAPP));
        bindClick(root, R.id.sequenceShortcutArattai, () -> sendNextImage(SequenceImageRepository.TARGET_ARATTAI, PACKAGE_ARATTAI));
        bindClick(root, R.id.sequenceShortcutArQr, this::sendArQrImage);
        bindClick(root, R.id.sequenceShortcutText, () -> insertPresetText(repository.getPresetText(), R.string.sequence_no_preset_saved));
        bindClick(root, R.id.sequenceShortcutTextTwo, () -> insertPresetText(repository.getPresetTextTwo(), R.string.sequence_no_preset_two_saved));
        bindClick(root, R.id.sequenceShortcutChart, () -> sendNextImage(SequenceImageRepository.TARGET_CHART, null));
        bindClick(root, R.id.sequenceShortcutChartBoth, () -> toggleCcBox(true));
        bindClick(root, R.id.sequenceCcClose, () -> toggleCcBox(false));
        bindClick(root, R.id.sequenceCcHandToHand, () -> {
            sendNextImage(SequenceImageRepository.TARGET_H2H, null);
            toggleCcBox(false);
        });
        bindClick(root, R.id.sequenceCcMorning, () -> {
            sendNextImage(SequenceImageRepository.TARGET_MORNING, null);
            toggleCcBox(false);
        });
        bindClick(root, R.id.sequenceCcExtraA, () -> {
            sendNextImage(SequenceImageRepository.TARGET_A, null);
            toggleCcBox(false);
        });
        bindClick(root, R.id.sequenceCcBoth, () -> {
            sendBothCharts();
            toggleCcBox(false);
        });
        bindClick(root, R.id.sequenceShortcutStatusBox, () -> toggleStatusBox(true));
        bindClick(root, R.id.sequenceStatusClose, () -> toggleStatusBox(false));
        bindClick(root, R.id.sequenceStatusDb, () -> insertGameStatus("DB", "📍 DELHI BAZAR"));
        bindClick(root, R.id.sequenceStatusSg, () -> insertGameStatus("SG", "🙏 SHREE GANESH 🙏"));
        bindClick(root, R.id.sequenceStatusFb, () -> insertGameStatus("FB", "🙏 FARIDABAD 🙏"));
        bindClick(root, R.id.sequenceStatusGb, () -> insertGameStatus("GB", "📍 GHAZIABAD"));
        bindClick(root, R.id.sequenceStatusGl, () -> insertGameStatus("GL", "📍 GALI"));
        bindClick(root, R.id.sequenceStatusDs, () -> insertGameStatus("DS", "📍 DISAWAR"));
        bindClick(root, R.id.sequenceStatusAr, this::insertArattaiOffer);
        bindClick(root, R.id.sequenceStatusHi, this::insertWhatsappHi);
        toggleStatusBox(false);
        toggleCcBox(false);
        updateStatus(root);
        setStripVisible(true);
        QrSyncClient.ensureListenerStarted(repository, () -> {
            if (boundRoot != null) {
                updateStatus(boundRoot);
            }
        });
        QrSyncClient.fetchBStateNow(repository);
    }

    public void setStripVisible(boolean visible) {
        if (boundRoot == null) {
            return;
        }
        View strip = boundRoot.findViewById(R.id.sequenceShortcutStripRoot);
        if (strip != null) {
            strip.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        if (visible) {
            QrSyncClient.fetchBStateNow(repository);
        }
    }

    private void bindClick(View root, int id, Runnable action) {
        View target = root.findViewById(id);
        if (target != null) {
            target.setOnClickListener(v -> action.run());
        }
    }

    private void insertPresetText(String text, int emptyMessageRes) {
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(ime, emptyMessageRes, Toast.LENGTH_SHORT).show();
            return;
        }
        InputConnection inputConnection = ime.getCurrentInputConnection();
        if (inputConnection == null) {
            Toast.makeText(ime, R.string.sequence_editor_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        inputConnection.commitText(text, 1);
    }

    private void toggleStatusBox(boolean show) {
        if (boundRoot == null) return;
        View mainRow = boundRoot.findViewById(R.id.sequenceMainShortcutRow);
        View statusRow = boundRoot.findViewById(R.id.sequenceStatusBoxRow);
        View ccRow = boundRoot.findViewById(R.id.sequenceCcBoxRow);
        if (ccRow != null && show) {
            ccRow.setVisibility(View.GONE);
        }
        if (mainRow != null) {
            mainRow.setVisibility(show ? View.GONE : View.VISIBLE);
        }
        if (statusRow != null) {
            statusRow.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    private void toggleCcBox(boolean show) {
        if (boundRoot == null) return;
        View mainRow = boundRoot.findViewById(R.id.sequenceMainShortcutRow);
        View ccRow = boundRoot.findViewById(R.id.sequenceCcBoxRow);
        View statusRow = boundRoot.findViewById(R.id.sequenceStatusBoxRow);
        if (statusRow != null && show) {
            statusRow.setVisibility(View.GONE);
        }
        if (mainRow != null) {
            mainRow.setVisibility(show ? View.GONE : View.VISIBLE);
        }
        if (ccRow != null) {
            ccRow.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    private void insertGameStatus(String key, String header) {
        String defText = header
                + "\n\n⏰ LAST TIME — RESULT AANE TAK"
                + "\n\n⚡ JAB TAK RESULT NAHI AATA, TAB TAK KAAM DALO"
                + "\n\n👑 POWERED BY SUNNY JI";
        String fullText = repository.getStatusText(key, defText);
        InputConnection inputConnection = ime.getCurrentInputConnection();
        if (inputConnection == null) {
            Toast.makeText(ime, R.string.sequence_editor_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        inputConnection.commitText(fullText, 1);
        toggleStatusBox(false);
        toggleCcBox(false);
    }

    private void insertArattaiOffer() {
        String defOffer = "WhatsApp के बाद अब सनी जी Arattai Messenger पर भी हैं! 🚀\n\n"
                + "🎁 वेलकम ऑफर: ₹100 के साथ ₹100 की गेम बिल्कुल फ्री (सभी ग्राहकों के लिए) 🎉\n\n"
                + "📲 डाउनलोड करें: https://play.google.com/store/apps/details?id=com.aratai.chat\n\n"
                + "Powered by Sunny Ji";
        String offerText = repository.getStatusText("OF", defOffer);
        InputConnection inputConnection = ime.getCurrentInputConnection();
        if (inputConnection == null) {
            Toast.makeText(ime, R.string.sequence_editor_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        inputConnection.commitText(offerText, 1);
        toggleStatusBox(false);
        toggleCcBox(false);
    }

    private void insertWhatsappHi() {
        String defHi = "भाई 9654080647 WhatsApp पर एक बार \"HI\" भेज देना। 🙏 👉 https://wa.me/919654080647?text=Hi";
        String hiText = repository.getStatusText("HI", defHi);
        InputConnection inputConnection = ime.getCurrentInputConnection();
        if (inputConnection == null) {
            Toast.makeText(ime, R.string.sequence_editor_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        inputConnection.commitText(hiText, 1);
        toggleStatusBox(false);
        toggleCcBox(false);
    }

    private void sendArQrImage() {
        File imageFile = repository.getNextImageFile(SequenceImageRepository.TARGET_AR_QR);
        if (imageFile == null || !imageFile.exists()) {
            imageFile = repository.getArQrFile();
        }
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(ime, R.string.sequence_image_download_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        sendFileToEditor(imageFile, null, "AR QR", SequenceImageRepository.TARGET_AR_QR);
    }

    private void sendNextImage(String target, String packageName) {
        File imageFile = repository.getNextImageFile(target);
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(ime, ime.getString(R.string.sequence_no_more_images_for_target, targetLabel(target)), Toast.LENGTH_SHORT).show();
            return;
        }
        sendFileToEditor(imageFile, packageName, targetLabel(target), target);
    }

    private void sendFileToEditor(File imageFile, String packageName, String label, String targetOrNull) {
        imageFile = QrBrandStamper.stampIfQrTarget(ime, imageFile, targetOrNull);

        InputConnection inputConnection = ime.getCurrentInputConnection();
        EditorInfo editorInfo = ime.getCurrentInputEditorInfo();
        String extension = MimeTypeMap.getFileExtensionFromUrl(imageFile.getName());
        String mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension == null ? "" : extension.toLowerCase());
        if (mimeType == null) {
            mimeType = "image/*";
        }

        Uri contentUri = FileProvider.getUriForFile(ime, ime.getPackageName() + ".sequenceprovider", imageFile);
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
            committed = launchShareFlow(contentUri, mimeType, packageName, label);
        }

        if (!committed) {
            Toast.makeText(ime, R.string.sequence_target_not_supported, Toast.LENGTH_LONG).show();
            return;
        }

        if (targetOrNull != null) {
            repository.advanceLooping(targetOrNull);
            if (boundRoot != null) {
                updateStatus(boundRoot);
            }
        }
        Toast.makeText(ime, ime.getString(R.string.sequence_image_sent_to_target, label), Toast.LENGTH_SHORT).show();
    }

    private void sendBothCharts() {
        List<String> chartNames = repository.getImageNames(SequenceImageRepository.TARGET_CHART);
        if (chartNames.isEmpty()) {
            Toast.makeText(ime, ime.getString(R.string.sequence_no_more_images_for_target, targetLabel(SequenceImageRepository.TARGET_CHART)), Toast.LENGTH_SHORT).show();
            return;
        }

        List<File> selectedFiles = new ArrayList<>();
        List<String> customCc = repository.getCcSelectedImages();
        if (!customCc.isEmpty()) {
            for (String name : customCc) {
                if (chartNames.contains(name)) {
                    File f = new File(repository.getImageDir(), name);
                    if (f.exists()) selectedFiles.add(f);
                }
            }
        }
        if (selectedFiles.isEmpty()) {
            for (String name : chartNames) {
                String lower = name.toLowerCase();
                if (lower.contains("hand_to_hand") || lower.contains("morning_hisab")) {
                    File f = new File(repository.getImageDir(), name);
                    if (f.exists()) {
                        selectedFiles.add(f);
                    }
                }
            }
        }
        if (selectedFiles.isEmpty()) {
            for (String name : chartNames) {
                File f = new File(repository.getImageDir(), name);
                if (f.exists()) {
                    selectedFiles.add(f);
                }
            }
        }
        if (selectedFiles.isEmpty()) {
            Toast.makeText(ime, ime.getString(R.string.sequence_no_more_images_for_target, targetLabel(SequenceImageRepository.TARGET_CHART)), Toast.LENGTH_SHORT).show();
            return;
        }

        ArrayList<Uri> uris = new ArrayList<>();
        android.content.ClipData clipData = null;
        String authority = ime.getPackageName() + ".sequenceprovider";
        for (File file : selectedFiles) {
            Uri uri = FileProvider.getUriForFile(ime, authority, file);
            uris.add(uri);
            if (clipData == null) {
                clipData = android.content.ClipData.newRawUri("Chart", uri);
            } else {
                clipData.addItem(new android.content.ClipData.Item(uri));
            }
        }

        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND_MULTIPLE);
            shareIntent.setType("image/*");
            shareIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            shareIntent.setClipData(clipData);
            shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);

            EditorInfo editorInfo = ime.getCurrentInputEditorInfo();
            String activePkg = editorInfo != null ? editorInfo.packageName : null;
            Intent launchIntent;
            if ("com.whatsapp".equals(activePkg) || "com.whatsapp.w4b".equals(activePkg)) {
                shareIntent.setPackage(activePkg);
                launchIntent = shareIntent;
            } else {
                launchIntent = Intent.createChooser(shareIntent, ime.getString(R.string.sequence_share_image_to, targetLabel(SequenceImageRepository.TARGET_CHART)));
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            ime.startActivity(launchIntent);
            Toast.makeText(ime, R.string.sequence_both_charts_sent, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(ime, R.string.sequence_target_not_supported, Toast.LENGTH_LONG).show();
        }
    }

    private boolean launchShareFlow(Uri contentUri, String mimeType, String packageName, String label) {
        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(mimeType);
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (packageName != null) {
                shareIntent.setPackage(packageName);
            }

            Intent launchIntent = shareIntent;
            if (packageName == null) {
                launchIntent = Intent.createChooser(shareIntent, ime.getString(R.string.sequence_share_image_to, label));
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            ime.startActivity(launchIntent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void updateStatus(View root) {
        TextView status = root.findViewById(R.id.sequenceShortcutStatus);
        if (status != null) {
            java.util.List<String> wList = repository.getImageNames(SequenceImageRepository.TARGET_WHATSAPP);
            int w = wList.size();
            int a = repository.getImageNames(SequenceImageRepository.TARGET_ARATTAI).size();
            int c = repository.getImageNames(SequenceImageRepository.TARGET_CHART).size();
            String fixed = !repository.isBAutoMode() ? repository.getFixedBImageName() : null;
            int fixedIdx = fixed != null ? wList.indexOf(fixed) : -1;
            String bLabel = fixedIdx >= 0 ? ("b" + (fixedIdx + 1) + "_qr") : ("b_qr " + w);
            status.setText(bLabel + " | n_qr " + a + " | C " + c);
        }
    }

    private String targetLabel(String target) {
        if (SequenceImageRepository.TARGET_ARATTAI.equals(target)) {
            return ime.getString(R.string.sequence_arattai_label);
        }
        if (SequenceImageRepository.TARGET_CHART.equals(target)) {
            return ime.getString(R.string.sequence_chart_label);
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
        return ime.getString(R.string.sequence_whatsapp_label);
    }
}
