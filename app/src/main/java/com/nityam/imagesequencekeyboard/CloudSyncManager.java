package com.nityam.imagesequencekeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.webkit.MimeTypeMap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Cloud source of truth for images and random-round reservations shared by all phones. */
public final class CloudSyncManager {
    private static final String TAG = "MyKeyboardCloud";
    private static final String BASE_URL = "https://xnrsfjbujoeokacnemhv.supabase.co";
    private static final String PUBLISHABLE_KEY = "sb_publishable_Yg1ieHauJT-mD36t87w4tQ_zCnAWCqr";
    private static final String BUCKET = "sequence-images";
    private static final String PREFS = "my_keyboard_cloud";
    private static final String KEY_TOKEN = "access_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String SHARED_EMAIL = "mykeyboard.shared.sync@outlook.com";
    private static final String SHARED_PASSWORD = "MKSync_2026!Only";

    private final SharedPreferences prefs;

    public CloudSyncManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isSignedIn() {
        return !prefs.getString(KEY_TOKEN, "").isEmpty() && !prefs.getString(KEY_USER_ID, "").isEmpty();
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, "");
    }

    public String signInOrSignUp(String email, String password) throws Exception {
        JSONObject credentials = new JSONObject();
        credentials.put("email", email.trim());
        credentials.put("password", password);
        HttpResult signIn = request("POST", "/auth/v1/token?grant_type=password", credentials.toString().getBytes(StandardCharsets.UTF_8), "application/json", false);
        if (signIn.code >= 400) {
            HttpResult signUp = request("POST", "/auth/v1/signup", credentials.toString().getBytes(StandardCharsets.UTF_8), "application/json", false);
            if (signUp.code >= 400) {
                throw new IllegalStateException(readError(signUp.body));
            }
            JSONObject response = new JSONObject(signUp.body);
            if (!response.has("access_token")) {
                return "Account created. Confirm the email, then tap Connect again.";
            }
            saveSession(response);
            return "Cloud connected";
        }
        saveSession(new JSONObject(signIn.body));
        return "Cloud connected";
    }

    /** Uses the private shared account so a new phone can sync without a setup form. */
    public String connectSharedAccount() throws Exception {
        return signInOrSignUp(SHARED_EMAIL, SHARED_PASSWORD);
    }

    public void uploadImage(String target, File file, String displayName) throws Exception {
        requireSession();
        String path = getUserId() + "/" + target + "/" + file.getName();
        String mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension(file.getName()));
        if (mimeType == null) {
            mimeType = "image/*";
        }
        HttpResult upload = request("POST", "/storage/v1/object/" + BUCKET + "/" + encodePath(path), readFile(file), mimeType, true);
        Log.d(TAG, "Storage upload " + target + "/" + file.getName() + " -> " + upload.code);
        // A previous interrupted sync may have uploaded the file but not its database row.
        // Treat that storage conflict as success and create/read the metadata below.
        if (upload.code >= 400 && upload.code != 409 && !isAlreadyExists(upload.body)) {
            throw new IllegalStateException(readError(upload.body));
        }

        JSONObject image = new JSONObject();
        image.put("owner_id", getUserId());
        image.put("target", target);
        image.put("storage_path", path);
        image.put("display_name", displayName);
        HttpResult metadata = request("POST", "/rest/v1/sequence_images", image.toString().getBytes(StandardCharsets.UTF_8), "application/json", true);
        Log.d(TAG, "Metadata upload " + target + "/" + file.getName() + " -> " + metadata.code);
        if (metadata.code >= 400 && metadata.code != 409 && !isAlreadyExists(metadata.body)) {
            throw new IllegalStateException(readError(metadata.body));
        }
    }

    /** Deletes both the shared queue entry and its stored file for an invalid QR. */
    public void deleteImage(String target, String fileName) throws Exception {
        requireSession();
        String path = getUserId() + "/" + target + "/" + fileName;
        String encodedPath = URLEncoder.encode(path, "UTF-8");

        // Deleting metadata first stops all phones from reserving this image immediately.
        HttpResult metadata = request("DELETE", "/rest/v1/sequence_images?storage_path=eq." + encodedPath,
                null, null, true);
        if (metadata.code >= 400) {
            throw new IllegalStateException(readError(metadata.body));
        }

        HttpResult storage = request("DELETE", "/storage/v1/object/" + BUCKET + "/" + encodePath(path),
                null, null, true);
        if (storage.code >= 400 && storage.code != 404) {
            throw new IllegalStateException(readError(storage.body));
        }
    }

    public List<CloudImage> syncTarget(String target, File imageDir) throws Exception {
        requireSession();
        String query = "/rest/v1/sequence_images?select=storage_path,display_name&target=eq."
                + URLEncoder.encode(target, "UTF-8") + "&active=eq.true";
        HttpResult result = request("GET", query, null, null, true);
        if (result.code >= 400) {
            throw new IllegalStateException(readError(result.body));
        }
        JSONArray array = new JSONArray(result.body);
        List<CloudImage> images = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i);
            CloudImage image = new CloudImage(item.getString("storage_path"), item.optString("display_name"), 0);
            downloadImage(image, imageDir);
            images.add(image);
        }
        return images;
    }

    public CloudImage reserveNext(String target, File imageDir) throws Exception {
        requireSession();
        JSONObject payload = new JSONObject();
        payload.put("p_target", target);
        HttpResult result = request("POST", "/rest/v1/rpc/reserve_random_image", payload.toString().getBytes(StandardCharsets.UTF_8), "application/json", true);
        if (result.code >= 400) {
            throw new IllegalStateException(readError(result.body));
        }
        JSONArray values = new JSONArray(result.body);
        if (values.length() == 0) {
            throw new IllegalStateException("No cloud images available");
        }
        JSONObject value = values.getJSONObject(0);
        CloudImage image = new CloudImage(value.getString("storage_path"), value.optString("display_name"), value.getLong("reservation_id"));
        downloadImage(image, imageDir);
        return image;
    }

    public void markHandedOff(long reservationId) throws Exception {
        if (reservationId <= 0 || !isSignedIn()) {
            return;
        }
        JSONObject payload = new JSONObject();
        payload.put("p_reservation_id", reservationId);
        HttpResult result = request("POST", "/rest/v1/rpc/mark_image_handed_off", payload.toString().getBytes(StandardCharsets.UTF_8), "application/json", true);
        if (result.code >= 400) {
            throw new IllegalStateException(readError(result.body));
        }
    }

    private void downloadImage(CloudImage image, File imageDir) throws Exception {
        File localFile = new File(imageDir, image.fileName());
        if (localFile.exists() && localFile.length() > 0) {
            return;
        }
        HttpResult download = request("GET", "/storage/v1/object/" + BUCKET + "/" + encodePath(image.storagePath), null, null, true);
        if (download.code >= 400) {
            throw new IllegalStateException(readError(download.body));
        }
        try (FileOutputStream output = new FileOutputStream(localFile)) {
            output.write(download.rawBody);
        }
    }

    private void saveSession(JSONObject response) throws Exception {
        JSONObject user = response.getJSONObject("user");
        prefs.edit()
                .putString(KEY_TOKEN, response.getString("access_token"))
                .putString(KEY_USER_ID, user.getString("id"))
                .apply();
    }

    private void requireSession() {
        if (!isSignedIn()) {
            throw new IllegalStateException("Connect the cloud account first");
        }
    }

    private HttpResult request(String method, String path, byte[] body, String contentType, boolean authenticated) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new java.net.URL(BASE_URL + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("apikey", PUBLISHABLE_KEY);
        if ("POST".equals(method) && path.startsWith("/storage/v1/object/")) {
            // Make an interrupted backup retry safe: existing cloud files are replaced in place.
            connection.setRequestProperty("x-upsert", "true");
        }
        if (authenticated) {
            connection.setRequestProperty("Authorization", "Bearer " + prefs.getString(KEY_TOKEN, ""));
        }
        if (contentType != null) {
            connection.setRequestProperty("Content-Type", contentType);
        }
        if (body != null) {
            connection.setDoOutput(true);
            connection.getOutputStream().write(body);
        }
        int code = connection.getResponseCode();
        InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
        byte[] raw = stream == null ? new byte[0] : readAll(stream);
        return new HttpResult(code, raw);
    }

    private static byte[] readFile(File file) throws Exception {
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            return readAll(input);
        }
    }

    private static byte[] readAll(InputStream input) throws Exception {
        try (InputStream source = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = source.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static String encodePath(String path) throws Exception {
        return URLEncoder.encode(path, "UTF-8").replace("+", "%20").replace("%2F", "/");
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.') + 1;
        return dot > 0 && dot < name.length() ? name.substring(dot).toLowerCase() : "";
    }

    private static String readError(byte[] body) {
        return readError(new String(body, StandardCharsets.UTF_8));
    }

    private static boolean isAlreadyExists(byte[] body) {
        return new String(body, StandardCharsets.UTF_8).toLowerCase().contains("already exists");
    }

    private static boolean isAlreadyExists(String body) {
        return body != null && body.toLowerCase().contains("already exists");
    }

    private static String readError(String body) {
        try {
            JSONObject json = new JSONObject(body);
            return json.optString("message", json.optString("error", "Cloud request failed"));
        } catch (Exception ignored) {
            return "Cloud request failed";
        }
    }

    public static final class CloudImage {
        public final String storagePath;
        public final String displayName;
        public final long reservationId;

        CloudImage(String storagePath, String displayName, long reservationId) {
            this.storagePath = storagePath;
            this.displayName = displayName;
            this.reservationId = reservationId;
        }

        public String fileName() {
            int slash = storagePath.lastIndexOf('/');
            return slash >= 0 ? storagePath.substring(slash + 1) : storagePath;
        }
    }

    private static final class HttpResult {
        final int code;
        final byte[] rawBody;
        final String body;

        HttpResult(int code, byte[] rawBody) {
            this.code = code;
            this.rawBody = rawBody;
            this.body = new String(rawBody, StandardCharsets.UTF_8);
        }
    }
}
