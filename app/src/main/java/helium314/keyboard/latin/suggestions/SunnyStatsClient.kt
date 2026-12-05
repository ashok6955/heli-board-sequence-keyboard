package helium314.keyboard.latin.suggestions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Listens for live Highest Jodi & Category Total from Sunny Number Tracker
 * via local Android broadcast AND pure Firebase Realtime Database (zero MQTT).
 */
object SunnyStatsClient {
    private const val FIREBASE_STATS_URL =
        "https://sunny-tracker-35545-default-rtdb.firebaseio.com/rooms/sunny_jnt_sunny-live-8899/meta/liveStats.json"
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

        // 2. Pure Firebase RTDB initial fetch + SSE listener (cross-profile / multi-phone)
        Thread {
            try {
                val initConn = (URL(FIREBASE_STATS_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (initConn.responseCode in 200..299) {
                    val body = initConn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                    if (body.trim().startsWith("{")) {
                        val s = JSONObject(body).optString("summary", "").trim()
                        if (s.isNotEmpty()) updateSummary(appCtx, s)
                    }
                }
                initConn.disconnect()
            } catch (_: Exception) {}
            while (true) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(FIREBASE_STATS_URL).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Accept", "text/event-stream")
                        connectTimeout = 12000
                        readTimeout = 90000
                    }
                    if (conn.responseCode in 200..299) {
                        BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { br ->
                            var eventType = ""
                            var line: String?
                            while (br.readLine().also { line = it } != null) {
                                val l = line!!
                                if (l.startsWith("event:")) {
                                    eventType = l.substring(6).trim()
                                } else if (l.startsWith("data:")) {
                                    val dataStr = l.substring(5).trim()
                                    if ((eventType == "put" || eventType == "patch") && dataStr.startsWith("{")) {
                                        val ev = JSONObject(dataStr)
                                        val dataObj = ev.optJSONObject("data")
                                        val sum = dataObj?.optString("summary", "")?.trim().orEmpty()
                                        if (sum.isNotEmpty()) updateSummary(appCtx, sum)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try { conn?.disconnect() } catch (_: Exception) {}
                }
                try { Thread.sleep(5000L) } catch (_: InterruptedException) { break }
            }
        }.start()
    }

    fun getCurrentSummary(): String = latestSummary

    fun refreshNow(context: Context) {
        val appCtx = context.applicationContext
        Thread {
            var conn: java.net.HttpURLConnection? = null
            try {
                val url = java.net.URL("https://sunny-tracker-35545-default-rtdb.firebaseio.com/rooms/sunny_jnt_sunny-live-8899/meta/liveStats.json")
                conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val summary = org.json.JSONObject(body).optString("summary", "").trim()
                    if (summary.isNotEmpty()) {
                        updateSummary(appCtx, summary)
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }.start()
    }

    fun addListener(listener: (String) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
        listener(latestSummary)
    }

    fun removeListener(listener: (String) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    private fun updateSummary(appCtx: Context, summary: String) {
        if (summary == latestSummary) return
        latestSummary = summary
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUMMARY, summary)
            .apply()
        val copy: List<(String) -> Unit>
        synchronized(listeners) { copy = listeners.toList() }
        copy.forEach { it(summary) }
    }
}
