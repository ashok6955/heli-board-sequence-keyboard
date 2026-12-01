package helium314.keyboard.latin.suggestions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

/**
 * Listens for live Highest Jodi & Category Total from Sunny Number Tracker
 * via local Android broadcast AND cross-profile/4-phone MQTT retained topic.
 */
object SunnyStatsClient {
    private const val MQTT_HOST = "broker.emqx.io"
    private const val MQTT_PORT = 1883
    private const val STATS_TOPIC = "sunny_jnt_sunny-live-8899/stats"
    private const val ACTION_LIVE_STATS = "com.sunny.numbertracker.LIVE_STATS"
    private const val PREFS = "sunny_heli_stats_prefs"
    private const val KEY_SUMMARY = "summary"

    @Volatile
    private var started = false
    @Volatile
    private var latestSummary: String = "👑 — • DB: ₹0"
    private val listeners = LinkedHashSet<(String) -> Unit>()

    fun start(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        latestSummary = prefs.getString(KEY_SUMMARY, latestSummary) ?: latestSummary

        if (started) return
        started = true

        // 1. Instant local broadcast from Sunny Number Tracker
        val filter = IntentFilter(ACTION_LIVE_STATS)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val s = intent?.getStringExtra("summary")?.trim()
                if (!s.isNullOrEmpty()) updateSummary(appCtx, s)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            appCtx.registerReceiver(receiver, filter)
        }

        // 2. Cross-profile / 4-phone MQTT retained stats listener
        Thread {
            while (true) {
                var sock: Socket? = null
                try {
                    sock = Socket()
                    sock.connect(InetSocketAddress(MQTT_HOST, MQTT_PORT), 10000)
                    sock.soTimeout = 60000
                    val out = sock.getOutputStream()
                    val inp = sock.getInputStream()

                    val clientId = "heli_stats_" + java.util.UUID.randomUUID().toString().substring(0, 8)
                    out.write(buildConnect(clientId))
                    out.flush()
                    if (readPacketType(inp) != 2) throw Exception("CONNACK failed")

                    out.write(buildSubscribe(1, STATS_TOPIC))
                    out.flush()

                    var lastPing = System.currentTimeMillis()
                    while (true) {
                        val now = System.currentTimeMillis()
                        if (now - lastPing > 45000L) {
                            out.write(byteArrayOf(0xC0.toByte(), 0x00)) // PINGREQ
                            out.flush()
                            lastPing = now
                        }
                        if (inp.available() > 0) {
                            handleIncoming(appCtx, inp)
                        } else {
                            Thread.sleep(350)
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try { sock?.close() } catch (_: Exception) {}
                }
                try { Thread.sleep(4000) } catch (_: InterruptedException) { break }
            }
        }.start()
    }

    fun getCurrentSummary(): String = latestSummary

    fun addListener(listener: (String) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
        listener(latestSummary)
    }

    fun removeListener(listener: (String) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    private fun updateSummary(appCtx: Context, summary: String) {
        latestSummary = summary
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUMMARY, summary)
            .apply()
        val copy = synchronized(listeners) { listeners.toList() }
        for (l in copy) l(summary)
    }

    private fun handleIncoming(appCtx: Context, inp: InputStream) {
        val b1 = inp.read()
        if (b1 < 0) throw Exception("EOF")
        val type = (b1 shr 4) and 0x0F
        val remLen = readRemLen(inp)
        val body = ByteArray(remLen)
        var off = 0
        while (off < remLen) {
            val r = inp.read(body, off, remLen - off)
            if (r < 0) throw Exception("EOF")
            off += r
        }
        if (type == 3 && body.size >= 2) {
            val tLen = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
            var pos = 2 + tLen
            if ((b1 and 0x06) != 0) pos += 2
            if (pos <= body.size) {
                val json = String(body, pos, body.size - pos, StandardCharsets.UTF_8)
                val summary = JSONObject(json).optString("summary", "").trim()
                if (summary.isNotEmpty()) updateSummary(appCtx, summary)
            }
        }
    }

    private fun readPacketType(inp: InputStream): Int {
        val b1 = inp.read()
        if (b1 < 0) return -1
        val remLen = readRemLen(inp)
        repeat(remLen) { if (inp.read() < 0) return -1 }
        return (b1 shr 4) and 0x0F
    }

    private fun readRemLen(inp: InputStream): Int {
        var mult = 1
        var value = 0
        while (true) {
            val b = inp.read()
            if (b < 0) throw Exception("EOF")
            value += (b and 127) * mult
            mult *= 128
            if ((b and 128) == 0) break
        }
        return value
    }

    private fun buildConnect(clientId: String): ByteArray {
        val b = ByteArrayOutputStream()
        writeStr(b, "MQTT")
        b.write(4)
        b.write(0x02)
        b.write(0)
        b.write(120)
        writeStr(b, clientId)
        return wrap(0x10, b.toByteArray())
    }

    private fun buildSubscribe(packetId: Int, topic: String): ByteArray {
        val b = ByteArrayOutputStream()
        b.write((packetId shr 8) and 0xFF)
        b.write(packetId and 0xFF)
        writeStr(b, topic)
        b.write(0)
        return wrap(0x82, b.toByteArray())
    }

    private fun writeStr(out: ByteArrayOutputStream, s: String) {
        val bytes = s.toByteArray(StandardCharsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun wrap(header: Int, body: ByteArray): ByteArray {
        val p = ByteArrayOutputStream()
        p.write(header)
        var x = body.size
        do {
            var enc = x % 128
            x /= 128
            if (x > 0) enc = enc or 128
            p.write(enc)
        } while (x > 0)
        p.write(body)
        return p.toByteArray()
    }
}
