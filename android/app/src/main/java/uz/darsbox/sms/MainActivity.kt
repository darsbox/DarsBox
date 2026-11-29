package uz.darsbox.sms

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val darsBoxUrl = "https://razamat737-stack.github.io/DarsBox"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNeededPermissions()

        webView = WebView(this)
        setContentView(webView)

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(NativeBridge(this), "DarsBoxNative")
        webView.loadUrl(darsBoxUrl)

        val prefs = getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
        val savedPhone = prefs.getString("teacher_phone", "") ?: ""
        val savedUrl = prefs.getString("script_url", "") ?: ""
        if (savedPhone.isNotEmpty() && savedUrl.isNotEmpty()) {
            startSmsService()
        }
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf(
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }

    private fun startSmsService() {
        val intent = Intent(this, SmsGatewayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopSmsService() {
        stopService(Intent(this, SmsGatewayService::class.java))
    }

    inner class NativeBridge(private val ctx: Context) {
        @JavascriptInterface
        fun setTeacherPhone(phone9: String) {
            val clean = phone9.replace(Regex("\\D"), "").takeLast(9)
            ctx.getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("teacher_phone", clean)
                .apply()
        }

        @JavascriptInterface
        fun getSavedTeacher(): String {
            return ctx.getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
                .getString("teacher_phone", "") ?: ""
        }

        @JavascriptInterface
        fun setScriptUrl(url: String) {
            ctx.getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("script_url", url.trim())
                .apply()
        }

        @JavascriptInterface
        fun getScriptUrl(): String {
            return ctx.getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
                .getString("script_url", "") ?: ""
        }

        @JavascriptInterface
        fun setSimSlot(slot: Int) {
            val safeSlot = if (slot == 1) 1 else 0
            ctx.getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
                .edit()
                .putInt("sim_slot", safeSlot)
                .apply()
        }

        @JavascriptInterface
        fun getSimSlot(): Int {
            return ctx.getSharedPreferences("darsbox_prefs", Context.MODE_PRIVATE)
                .getInt("sim_slot", 0)
        }

        @JavascriptInterface
        fun startSmsService() {
            runOnUiThread { this@MainActivity.startSmsService() }
        }

        @JavascriptInterface
        fun stopSmsService() {
            runOnUiThread { this@MainActivity.stopSmsService() }
        }

        @JavascriptInterface
        fun requestPermissions() {
            runOnUiThread { this@MainActivity.requestNeededPermissions() }
        }
    }
}
