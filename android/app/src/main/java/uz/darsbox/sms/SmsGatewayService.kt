package uz.darsbox.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class SmsGatewayService : Service() {

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val intervalMs = 10_000L

    private val pollRunnable = object : Runnable {
        override fun run() {
            executor.execute { pollAndSendSms() }
            handler.postDelayed(this, intervalMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(1001, buildForegroundNotification())
        handler.post(pollRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollRunnable)
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun getSelectedSmsManager(simSlot: Int): SmsManager {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                val subMgr = getSystemService(SubscriptionManager::class.java)
                val info = subMgr?.getActiveSubscriptionInfoForSimSlotIndex(simSlot)
                if (info != null) {
                    @Suppress("DEPRECATION")
                    return SmsManager.getSmsManagerForSubscriptionId(info.subscriptionId)
                }
            }
        }
        @Suppress("DEPRECATION")
        return SmsManager.getDefault()
    }

    private fun pollAndSendSms() {
        val prefs = getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
        val scriptExecUrl = (prefs.getString("script_url", "") ?: "").trim()
        val teacherPhone = (prefs.getString("teacher_phone", "") ?: "").trim()
        val simSlot = prefs.getInt("sim_slot", 0)

        if (scriptExecUrl.isEmpty() || !scriptExecUrl.startsWith("http")) return

        try {
            val encodedPhone = URLEncoder.encode(teacherPhone, "UTF-8")
            val sep = if (scriptExecUrl.contains("?")) "&" else "?"
            val reqUrl = "$scriptExecUrl${sep}action=getPendingSms&teacherPhone=$encodedPhone"
            val body = httpGet(reqUrl) ?: return
            val json = JSONObject(body)
            if (!json.optBoolean("ok", false)) return

            val items = json.optJSONArray("items") ?: return
            val smsManager = getSelectedSmsManager(simSlot)

            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val row = item.optInt("row", -1)
                val rawPhone = item.optString("phone", "").replace(Regex("\\D"), "")
                val text = item.optString("text", "").trim()
                if (row < 2 || rawPhone.length < 9 || text.isEmpty()) continue

                val phone9 = rawPhone.takeLast(9)
                val fullPhone = "+998$phone9"

                val parts = smsManager.divideMessage(text)
                if (parts.size > 1) {
                    smsManager.sendMultipartTextMessage(fullPhone, null, parts, null, null)
                } else {
                    smsManager.sendTextMessage(fullPhone, null, text, null, null)
                }

                httpGet("$scriptExecUrl${sep}action=markSmsSent&row=$row")
                Thread.sleep(1500L)
            }
        } catch (_: Exception) {
        }
    }

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "darsbox_sms_channel",
                "DarsBox SMS Xizmati",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        return NotificationCompat.Builder(this, "darsbox_sms_channel")
            .setContentTitle("DarsBox")
            .setContentText("Ustoz telefonidan SMS xizmati faol")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setOngoing(true)
            .build()
    }
}
