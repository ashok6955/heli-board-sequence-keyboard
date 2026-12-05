package helium314.keyboard.latin.sequence;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 100% Firebase Realtime Database Sync Client for HeliBoard:
 * - Syncs Saved Texts (preset_text, preset_text_two)
 * - Syncs Business / Normal / Chart images (add, replace, delete, clear)
 * - Syncs Fixed QR / Auto Mode state
 * Zero MQTT, zero paid storage, 100% Lifetime Free via compressed JSON/Base64.
 */
public class QrSyncClient {
    private static final String FIREBASE_BASE =
            "https://sunny-tracker-35545-default-rtdb.firebaseio.com/rooms/sunny_jnt_sunny-live-8899/heliboard";
    private static final String PREFS_DEVICE = "sunny_kb_fb_device_v1";

    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static volatile boolean listenerRunning = false;
    private static volatile SequenceImageRepository activeRepo;
    private static volatile Runnable activeCallback;
    private static volatile String cachedDeviceId;

    private static synchronized String getDeviceId(Context ctx) {
        if (cachedDeviceId != null) return cachedDeviceId;
        try {
            SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(PREFS_DEVICE, Context.MODE_PRIVATE);
            String id = sp.getString("dev_id", null);
            if (id == null || id.isEmpty()) {
                id = "kb-" + UUID.randomUUID().toString().substring(0, 8);
                sp.edit().putString("dev_id", id).apply();
            }
            cachedDeviceId = id;
        } catch (Exception e) {
            cachedDeviceId = "kb-" + UUID.randomUUID().toString().substring(0, 8);
        }
        return cachedDeviceId;
    }

    private static volatile long lastBStateFetchMs = 0L;

    public static void fetchBStateNow(SequenceImageRepository repo) {
        if (repo != null) activeRepo = repo;
        long now = System.currentTimeMillis();
        if (now - lastBStateFetchMs < 2500L) return;
        lastBStateFetchMs = now;
        EXEC.execute(() -> {
            try {
                if (activeRepo != null && activeRepo.isSyncAllPhonesEnabled()) {
                    boolean localEmpty = activeRepo.getImageNames(SequenceImageRepository.TARGET_WHATSAPP).isEmpty();
                    boolean needWaSync = localEmpty;
                    if (!needWaSync) {
                        String tsRaw = httpGet(FIREBASE_BASE + "/images/whatsapp/ts.json");
                        if (tsRaw != null) {
                            long remoteTs = Long.parseLong(tsRaw.trim());
                            if (remoteTs > activeRepo.getTargetSyncTs(SequenceImageRepository.TARGET_WHATSAPP)) {
                                needWaSync = true;
                            }
                        }
                    }
                    if (needWaSync) {
                        String waRaw = httpGet(FIREBASE_BASE + "/images/whatsapp.json");
                        if (waRaw != null && waRaw.trim().startsWith("{")) {
                            applyTargetImages(SequenceImageRepository.TARGET_WHATSAPP, new JSONObject(waRaw));
                        }
                    }
                }
            } catch (Exception ignored) {}
            try {
                String raw = httpGet(FIREBASE_BASE + "/bState.json");
                if (raw != null && raw.trim().startsWith("{")) {
                    applyBState(new JSONObject(raw));
                }
            } catch (Exception ignored) {}
            try {
                String tRaw = httpGet(FIREBASE_BASE + "/texts.json");
                if (tRaw != null && tRaw.trim().startsWith("{")) {
                    applyTexts(new JSONObject(tRaw));
                }
            } catch (Exception ignored) {}
            try {
                String stRaw = httpGet(FIREBASE_BASE + "/statusTexts.json");
                if (stRaw != null && stRaw.trim().startsWith("{")) {
                    applyStatusTexts(new JSONObject(stRaw));
                }
            } catch (Exception ignored) {}
        });
    }

    public static void ensureListenerStarted(SequenceImageRepository repo, Runnable onUpdated) {
        if (repo != null) activeRepo = repo;
        if (onUpdated != null) activeCallback = onUpdated;
        if (listenerRunning) return;
        listenerRunning = true;

        EXEC.execute(() -> {
            // 1. Initial full fetch (or seed if empty)
            try {
                String raw = httpGet(FIREBASE_BASE + ".json");
                if (raw == null || "null".equals(raw.trim()) || raw.trim().isEmpty()) {
                    if (activeRepo != null && activeRepo.isSyncAllPhonesEnabled()) {
                        activeRepo.seedAllToFirebase();
                    }
                } else {
                    JSONObject root = new JSONObject(raw);
                    applyFullState(root);
                }
            } catch (Exception ignored) {}

            // 2. Real-time SSE listener loop
            while (listenerRunning) {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL(FIREBASE_BASE + ".json");
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("Accept", "text/event-stream");
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(90000);

                    int code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        try (BufferedReader br = new BufferedReader(
                                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                            String eventType = "";
                            String line;
                            while (listenerRunning && (line = br.readLine()) != null) {
                                if (line.startsWith("event:")) {
                                    eventType = line.substring(6).trim();
                                } else if (line.startsWith("data:")) {
                                    String dataStr = line.substring(5).trim();
                                    if (("put".equals(eventType) || "patch".equals(eventType))
                                            && dataStr.startsWith("{")) {
                                        handleSsePayload(dataStr);
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) {
                        try { conn.disconnect(); } catch (Exception ignored) {}
                    }
                }
                try { Thread.sleep(4000L); } catch (InterruptedException ignored) { break; }
            }
        });
    }

    private static void handleSsePayload(String jsonStr) {
        try {
            JSONObject ev = new JSONObject(jsonStr);
            String path = ev.optString("path", "");
            Object dataObj = ev.opt("data");
            if (dataObj == null || dataObj == JSONObject.NULL) return;

            if ("/".equals(path) && dataObj instanceof JSONObject) {
                applyFullState((JSONObject) dataObj);
            } else if ("/texts".equals(path) && dataObj instanceof JSONObject) {
                applyTexts((JSONObject) dataObj);
            } else if ("/statusTexts".equals(path) && dataObj instanceof JSONObject) {
                applyStatusTexts((JSONObject) dataObj);
            } else if ("/arQr".equals(path) && dataObj instanceof JSONObject) {
                applyArQr((JSONObject) dataObj);
            } else if ("/ccSelection".equals(path) && dataObj instanceof JSONObject) {
                applyCcSelection((JSONObject) dataObj);
            } else if ("/bState".equals(path) && dataObj instanceof JSONObject) {
                applyBState((JSONObject) dataObj);
            } else if (path.startsWith("/images/") && dataObj instanceof JSONObject) {
                String[] parts = path.split("/");
                if (parts.length >= 3) {
                    String target = parts[2];
                    JSONObject dJson = (JSONObject) dataObj;
                    if (parts.length == 3 && (dJson.has("order") || dJson.optBoolean("cleared", false))) {
                        applyTargetImages(target, dJson);
                    } else {
                        // Partial sub-path update under /images/<target>/... -> fetch full target cleanly
                        String raw = httpGet(FIREBASE_BASE + "/images/" + target + ".json");
                        if (raw != null && raw.trim().startsWith("{")) {
                            applyTargetImages(target, new JSONObject(raw));
                        }
                    }
                }
            } else if ("/images".equals(path) && dataObj instanceof JSONObject) {
                JSONObject imgs = (JSONObject) dataObj;
                Iterator<String> keys = imgs.keys();
                while (keys.hasNext()) {
                    String target = keys.next();
                    JSONObject tObj = imgs.optJSONObject(target);
                    if (tObj != null) applyTargetImages(target, tObj);
                }
            }
        } catch (Exception ignored) {}
    }

    private static void applyFullState(JSONObject root) {
        if (root == null) return;
        JSONObject texts = root.optJSONObject("texts");
        if (texts != null) applyTexts(texts);
        JSONObject statusTexts = root.optJSONObject("statusTexts");
        if (statusTexts != null) applyStatusTexts(statusTexts);
        JSONObject arQr = root.optJSONObject("arQr");
        if (arQr != null) applyArQr(arQr);
        JSONObject ccSel = root.optJSONObject("ccSelection");
        if (ccSel != null) applyCcSelection(ccSel);
        JSONObject images = root.optJSONObject("images");
        if (images != null) {
            Iterator<String> keys = images.keys();
            while (keys.hasNext()) {
                String target = keys.next();
                JSONObject tObj = images.optJSONObject(target);
                if (tObj != null) applyTargetImages(target, tObj);
            }
        }
        JSONObject bState = root.optJSONObject("bState");
        if (bState != null) applyBState(bState);
    }

    private static void applyTexts(JSONObject texts) {
        SequenceImageRepository repo = activeRepo;
        if (repo == null || !repo.isSyncAllPhonesEnabled()) return;
        String myId = getDeviceId(repo.getAppContext());
        if (myId.equals(texts.optString("senderId", ""))) return;

        long ts = texts.optLong("ts", 0L);
        if (ts > 0 && ts < repo.getLastTextsSyncTs()) return;

        String p1 = texts.optString("preset1", "");
        String p2 = texts.optString("preset2", "");
        repo.setPresetTextsFromSync(p1, p2, ts);
        notifyUi();
    }

    private static void applyBState(JSONObject bState) {
        SequenceImageRepository repo = activeRepo;
        if (repo == null || !repo.isSyncAllPhonesEnabled()) return;
        String myId = getDeviceId(repo.getAppContext());
        long ts = bState.optLong("ts", 0L);
        String mode = bState.optString("mode", "auto");
        String md5 = bState.optString("md5", "");
        String name = bState.optString("name", "");
        boolean localMismatch = ("auto".equalsIgnoreCase(mode) && !repo.isBAutoMode())
                || ("fix".equalsIgnoreCase(mode) && (repo.isBAutoMode() || !name.equals(repo.getFixedBImageName())));
        if (myId.equals(bState.optString("senderId", "")) && !(ts > 0 && ts == repo.getLastSyncTs() && localMismatch)) return;
        if (ts > 0 && (ts < repo.getLastSyncTs() || (ts == repo.getLastSyncTs() && !localMismatch))) return;
        if ("auto".equalsIgnoreCase(mode)) {
            repo.setBAutoModeFromSync(true, ts);
        } else if ("fix".equalsIgnoreCase(mode)) {
            String matched = repo.findWhatsAppImageByMd5OrName(md5, name);
            if (matched != null) {
                repo.setFixedBImageFromSync(matched, ts);
            } else if (name != null && !name.isEmpty()) {
                repo.setFixedBImageFromSync(name, ts);
            }
        }
        notifyUi();
    }

    private static void applyTargetImages(String target, JSONObject tObj) {
        SequenceImageRepository repo = activeRepo;
        if (repo == null || !repo.isSyncAllPhonesEnabled() || tObj == null) return;
        boolean explicitClear = tObj.optBoolean("cleared", false);
        if (!tObj.has("order") && !explicitClear) return;
        JSONArray incomingOrder = tObj.optJSONArray("order");
        if ((incomingOrder == null || incomingOrder.length() == 0) && !explicitClear) return;
        boolean localEmpty = repo.getImageNames(target).isEmpty()
                && incomingOrder != null && incomingOrder.length() > 0;
        String myId = getDeviceId(repo.getAppContext());
        if (!localEmpty && myId.equals(tObj.optString("senderId", ""))) return;

        long ts = tObj.optLong("ts", 0L);
        if (!localEmpty && ts > 0 && ts < repo.getTargetSyncTs(target)) return;

        JSONArray orderArr = tObj.optJSONArray("order");
        JSONObject filesObj = tObj.optJSONObject("files");
        List<String> newOrder = new ArrayList<>();
        if (orderArr != null) {
            for (int i = 0; i < orderArr.length(); i++) {
                String fname = orderArr.optString(i, "");
                if (!fname.isEmpty()) {
                    newOrder.add(fname);
                    File localFile = new File(repo.getImageDir(), fname);
                    if (!localFile.exists() || localFile.length() == 0L) {
                        String b64 = findBase64ForName(filesObj, fname);
                        if (b64 != null && !b64.isEmpty()) {
                            writeBase64ToFile(b64, localFile);
                        }
                    }
                }
            }
        }
        repo.replaceTargetImagesFromSync(target, newOrder, ts);
        notifyUi();
    }

    private static String findBase64ForName(JSONObject filesObj, String fname) {
        if (filesObj == null) return null;
        JSONObject direct = filesObj.optJSONObject(safeKey(fname));
        if (direct != null && fname.equals(direct.optString("name", ""))) {
            return direct.optString("b64", null);
        }
        Iterator<String> keys = filesObj.keys();
        while (keys.hasNext()) {
            JSONObject item = filesObj.optJSONObject(keys.next());
            if (item != null && fname.equals(item.optString("name", ""))) {
                return item.optString("b64", null);
            }
        }
        return null;
    }

    public static void publishState(String mode, String md5, String name, long ts) {
        SequenceImageRepository repo = activeRepo;
        String devId = repo != null ? getDeviceId(repo.getAppContext()) : "kb-unknown";
        EXEC.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("mode", mode);
                json.put("md5", md5 == null ? "" : md5);
                json.put("name", name == null ? "" : name);
                json.put("ts", ts);
                json.put("senderId", devId);
                httpPatch(FIREBASE_BASE + "/bState.json", json.toString());
            } catch (Exception ignored) {}
        });
    }

    public static void publishTexts(Context ctx, String preset1, String preset2, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("preset1", preset1 == null ? "" : preset1);
                json.put("preset2", preset2 == null ? "" : preset2);
                json.put("ts", ts);
                json.put("senderId", devId);
                httpPatch(FIREBASE_BASE + "/texts.json", json.toString());
            } catch (Exception ignored) {}
        });
    }

    public static void publishImagesAdded(Context ctx, String target, List<String> order, List<File> addedFiles, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject filesPatch = new JSONObject();
                if (addedFiles != null) {
                    for (File f : addedFiles) {
                        if (f != null && f.exists()) {
                            String b64 = encodeCompressedBase64(f);
                            if (b64 != null) {
                                JSONObject fObj = new JSONObject();
                                fObj.put("name", f.getName());
                                fObj.put("b64", b64);
                                fObj.put("ts", ts);
                                filesPatch.put(safeKey(f.getName()), fObj);
                            }
                        }
                    }
                }
                JSONObject payload = new JSONObject();
                payload.put("order", new JSONArray(order));
                payload.put("ts", ts);
                payload.put("senderId", devId);
                if (filesPatch.length() > 0) {
                    httpPatch(FIREBASE_BASE + "/images/" + target + "/files.json", filesPatch.toString());
                }
                httpPatch(FIREBASE_BASE + "/images/" + target + ".json", payload.toString());
            } catch (Exception ignored) {}
        });
    }

    public static void publishImageRemoved(Context ctx, String target, List<String> order, String removedName, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject nullPatch = new JSONObject();
                nullPatch.put(safeKey(removedName), JSONObject.NULL);
                httpPatch(FIREBASE_BASE + "/images/" + target + "/files.json", nullPatch.toString());

                JSONObject payload = new JSONObject();
                payload.put("order", new JSONArray(order));
                payload.put("ts", ts);
                payload.put("senderId", devId);
                httpPatch(FIREBASE_BASE + "/images/" + target + ".json", payload.toString());
            } catch (Exception ignored) {}
        });
    }

    public static void publishTargetCleared(Context ctx, String target, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("order", new JSONArray());
                payload.put("files", JSONObject.NULL);
                payload.put("ts", ts);
                payload.put("senderId", devId);
                httpPatch(FIREBASE_BASE + "/images/" + target + ".json", payload.toString());
            } catch (Exception ignored) {}
        });
    }

    private static void applyStatusTexts(JSONObject obj) {
        SequenceImageRepository repo = activeRepo;
        if (repo == null || !repo.isSyncAllPhonesEnabled()) return;
        String myId = getDeviceId(repo.getAppContext());
        if (myId.equals(obj.optString("senderId", ""))) return;
        long ts = obj.optLong("ts", 0L);
        if (ts > 0 && ts < repo.getLastStatusTextsSyncTs()) return;
        repo.setStatusTextsFromSync(obj, ts);
        notifyUi();
    }

    private static void applyArQr(JSONObject obj) {
        SequenceImageRepository repo = activeRepo;
        if (repo == null || !repo.isSyncAllPhonesEnabled()) return;
        String myId = getDeviceId(repo.getAppContext());
        if (myId.equals(obj.optString("senderId", ""))) return;
        long ts = obj.optLong("ts", 0L);
        if (ts > 0 && ts < repo.getLastArQrSyncTs()) return;
        String b64 = obj.optString("b64", "");
        repo.applyArQrFromSync(b64, ts);
        notifyUi();
    }

    public static void publishStatusTexts(Context ctx, JSONObject map, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject json = new JSONObject(map.toString());
                json.put("ts", ts);
                json.put("senderId", devId);
                httpPut(FIREBASE_BASE + "/statusTexts.json", json.toString());
            } catch (Exception ignored) {}
        });
    }

    public static void publishArQr(Context ctx, File arFile, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                String b64 = (arFile != null && arFile.exists()) ? encodeCompressedBase64(arFile) : "";
                json.put("b64", b64 == null ? "" : b64);
                json.put("ts", ts);
                json.put("senderId", devId);
                httpPatch(FIREBASE_BASE + "/arQr.json", json.toString());
            } catch (Exception ignored) {}
        });
    }

    private static void applyCcSelection(JSONObject obj) {
        SequenceImageRepository repo = activeRepo;
        if (repo == null || !repo.isSyncAllPhonesEnabled()) return;
        String myId = getDeviceId(repo.getAppContext());
        if (myId.equals(obj.optString("senderId", ""))) return;
        long ts = obj.optLong("ts", 0L);
        if (ts > 0 && ts < repo.getLastCcSyncTs()) return;
        JSONArray arr = obj.optJSONArray("items");
        List<String> list = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) list.add(s);
            }
        }
        repo.setCcSelectedFromSync(list, ts);
        notifyUi();
    }

    public static void publishCcSelection(Context ctx, List<String> items, long ts) {
        String devId = getDeviceId(ctx);
        EXEC.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("items", new JSONArray(items == null ? new ArrayList<>() : items));
                json.put("ts", ts);
                json.put("senderId", devId);
                httpPatch(FIREBASE_BASE + "/ccSelection.json", json.toString());
            } catch (Exception ignored) {}
        });
    }

    public static void writeBase64Public(String b64, File dest) {
        writeBase64ToFile(b64, dest);
    }

    private static void notifyUi() {
        Runnable cb = activeCallback;
        if (cb != null) MAIN_HANDLER.post(cb);
    }

    private static String safeKey(String name) {
        return name == null ? "img" : name.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private static String encodeCompressedBase64(File file) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            int maxDim = Math.max(opts.outWidth, opts.outHeight);
            int sample = 1;
            while (maxDim / sample > 1600) sample *= 2;

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), decodeOpts);
            if (bmp == null) return null;

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, bos);
            if (bos.size() > 240_000) {
                bos.reset();
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            }
            bmp.recycle();
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    private static void writeBase64ToFile(String b64, File dest) {
        try {
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            try (FileOutputStream fos = new FileOutputStream(dest, false)) {
                fos.write(bytes);
                fos.flush();
            }
        } catch (Exception ignored) {}
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        try (InputStream is = conn.getInputStream();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = is.read(buf)) != -1) bos.write(buf, 0, r);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            conn.disconnect();
        }
    }

    private static void httpPatch(String urlStr, String jsonBody) throws Exception {
        httpWrite("PATCH", urlStr, jsonBody);
    }

    private static void httpPut(String urlStr, String jsonBody) throws Exception {
        httpWrite("PUT", urlStr, jsonBody);
    }

    private static void httpWrite(String method, String urlStr, String jsonBody) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        conn.getResponseCode();
        conn.disconnect();
    }
}
