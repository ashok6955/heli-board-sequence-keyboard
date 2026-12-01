package helium314.keyboard.latin.sequence;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight zero-dependency MQTT 3.1.1 client for free cross-device Fix-QR sync
 * over both same Wi-Fi and mobile data / internet using retained messages.
 */
public class QrSyncClient {
    private static final String[] BROKERS = new String[]{"broker.emqx.io", "broker.hivemq.com", "test.mosquitto.org"};
    private static final int BROKER_PORT = 1883;
    private static final String TOPIC = "heliboard/qr-sync/sunny-qr-sync-8899/state";

    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean listenerRunning = false;
    private static volatile String lastHandledStateKey = "";

    public static void publishState(String mode, String md5, String name, long ts) {
        EXEC.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("mode", mode);
                json.put("md5", md5 == null ? "" : md5);
                json.put("name", name == null ? "" : name);
                json.put("ts", ts);
                byte[] payload = json.toString().getBytes(StandardCharsets.UTF_8);

                for (String host : BROKERS) {
                    EXEC.execute(() -> {
                        try (Socket sock = new Socket()) {
                            sock.connect(new InetSocketAddress(host, BROKER_PORT), 4000);
                            sock.setSoTimeout(4000);
                            OutputStream out = sock.getOutputStream();
                            DataInputStream in = new DataInputStream(sock.getInputStream());

                            String clientId = "hb_pub_" + UUID.randomUUID().toString().substring(0, 8);
                            out.write(buildConnectPacket(clientId));
                            out.flush();
                            if (!readConnAck(in)) return;

                            out.write(buildPublishPacket(TOPIC, payload, true));
                            out.flush();
                            out.write(new byte[]{(byte) 0xE0, 0x00}); // DISCONNECT
                            out.flush();
                        } catch (Exception ignored) {
                        }
                    });
                }
            } catch (Exception ignored) {
            }
        });
    }

    public static synchronized void ensureListenerStarted(SequenceImageRepository repo, Runnable onUpdated) {
        if (listenerRunning) {
            return;
        }
        listenerRunning = true;
        for (String host : BROKERS) {
            EXEC.execute(() -> runBrokerListener(host, repo, onUpdated));
        }
    }

    private static void runBrokerListener(String host, SequenceImageRepository repo, Runnable onUpdated) {
        while (listenerRunning) {
            try (Socket sock = new Socket()) {
                sock.connect(new InetSocketAddress(host, BROKER_PORT), 5000);
                sock.setSoTimeout(45000);
                OutputStream out = sock.getOutputStream();
                DataInputStream in = new DataInputStream(sock.getInputStream());

                String clientId = "hb_sub_" + UUID.randomUUID().toString().substring(0, 8);
                out.write(buildConnectPacket(clientId));
                out.flush();
                if (!readConnAck(in)) {
                    Thread.sleep(3000);
                    continue;
                }

                out.write(buildSubscribePacket(1, TOPIC));
                out.flush();

                long lastPing = System.currentTimeMillis();
                while (listenerRunning) {
                    if (System.currentTimeMillis() - lastPing > 20000) {
                        out.write(new byte[]{(byte) 0xC0, 0x00}); // PINGREQ
                        out.flush();
                        lastPing = System.currentTimeMillis();
                    }
                    int b1;
                    try {
                        b1 = in.readUnsignedByte();
                    } catch (java.net.SocketTimeoutException ste) {
                        out.write(new byte[]{(byte) 0xC0, 0x00}); // PINGREQ
                        out.flush();
                        lastPing = System.currentTimeMillis();
                        continue;
                    }
                    int remLen = readRemainingLength(in);
                    byte[] body = new byte[remLen];
                    if (remLen > 0) {
                        in.readFully(body);
                    }
                    int pktType = (b1 >> 4) & 0x0F;
                    if (pktType == 3) { // PUBLISH
                        handlePublishBody(body, repo, onUpdated);
                    }
                }
            } catch (Exception ignored) {
                try {
                    Thread.sleep(4000);
                } catch (InterruptedException ie) {
                    break;
                }
            }
        }
    }

    private static synchronized void handlePublishBody(byte[] body, SequenceImageRepository repo, Runnable onUpdated) {
        try {
            if (body.length < 2) return;
            int topicLen = ((body[0] & 0xFF) << 8) | (body[1] & 0xFF);
            int offset = 2 + topicLen;
            if (offset > body.length) return;
            String msg = new String(body, offset, body.length - offset, StandardCharsets.UTF_8);
            JSONObject json = new JSONObject(msg);
            long ts = json.optLong("ts", 0L);
            if (ts + 60000L < repo.getLastSyncTs()) return;

            String mode = json.optString("mode", "");
            String md5 = json.optString("md5", "");
            String name = json.optString("name", "");
            String stateKey = mode + "|" + md5 + "|" + name + "|" + ts;
            if (stateKey.equals(lastHandledStateKey)) return;
            lastHandledStateKey = stateKey;

            boolean applied = false;
            if ("auto".equals(mode)) {
                repo.setBAutoModeFromSync(true, ts);
                applied = true;
            } else if ("fix".equals(mode)) {
                String match = repo.findWhatsAppImageByMd5OrName(md5, name);
                if (match != null) {
                    repo.setFixedBImageFromSync(match, ts);
                    applied = true;
                }
            }
            if (applied && onUpdated != null) {
                MAIN_HANDLER.post(onUpdated);
            }
        } catch (Exception ignored) {
        }
    }

    private static byte[] buildConnectPacket(String clientId) throws IOException {
        ByteArrayOutputStream vh = new ByteArrayOutputStream();
        writeUtf8(vh, "MQTT");
        vh.write(4); // MQTT 3.1.1
        vh.write(0x02); // Clean Session
        vh.write(0x00);
        vh.write(30); // KeepAlive 30s
        writeUtf8(vh, clientId);
        return wrapPacket(0x10, vh.toByteArray());
    }

    private static byte[] buildPublishPacket(String topic, byte[] payload, boolean retain) throws IOException {
        ByteArrayOutputStream vh = new ByteArrayOutputStream();
        writeUtf8(vh, topic);
        vh.write(payload);
        return wrapPacket(retain ? 0x31 : 0x30, vh.toByteArray());
    }

    private static byte[] buildSubscribePacket(int packetId, String topic) throws IOException {
        ByteArrayOutputStream vh = new ByteArrayOutputStream();
        vh.write((packetId >> 8) & 0xFF);
        vh.write(packetId & 0xFF);
        writeUtf8(vh, topic);
        vh.write(0x00); // QoS 0
        return wrapPacket(0x82, vh.toByteArray());
    }

    private static byte[] wrapPacket(int headerByte, byte[] body) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(headerByte);
        int x = body.length;
        do {
            int d = x % 128;
            x /= 128;
            if (x > 0) d |= 0x80;
            out.write(d);
        } while (x > 0);
        out.write(body);
        return out.toByteArray();
    }

    private static void writeUtf8(ByteArrayOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        out.write((b.length >> 8) & 0xFF);
        out.write(b.length & 0xFF);
        out.write(b);
    }

    private static boolean readConnAck(DataInputStream in) throws IOException {
        int b1 = in.readUnsignedByte();
        int len = readRemainingLength(in);
        byte[] body = new byte[len];
        if (len > 0) in.readFully(body);
        return ((b1 >> 4) & 0x0F) == 2 && len >= 2 && body[1] == 0;
    }

    private static int readRemainingLength(DataInputStream in) throws IOException {
        int mult = 1;
        int val = 0;
        int digit;
        do {
            digit = in.readUnsignedByte();
            val += (digit & 127) * mult;
            mult *= 128;
        } while ((digit & 128) != 0);
        return val;
    }
}
