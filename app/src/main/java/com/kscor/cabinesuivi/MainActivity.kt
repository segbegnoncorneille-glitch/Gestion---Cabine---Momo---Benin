package com.kscor.cabinesuivi

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.kscor.cabinesuivi.service.CabineForegroundService
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView

    @Volatile
    private var pageReady = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CabineEventBus.init(this)
        startCabineService()

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    pageReady = true
                    CabineEventBus.listener = { json ->
                        runOnUiThread { pushToWeb(json) }
                    }
                    replayQueue()
                }
            }
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")
        requestRequiredPermissions()
    }

    override fun onResume() {
        super.onResume()
        startCabineService()
        if (pageReady) {
            CabineEventBus.listener = { json ->
                runOnUiThread { pushToWeb(json) }
            }
            replayQueue()
        } else {
            // Page pas encore prête : on laisse les événements
            // aller dans la file, onPageFinished les rejouera
            CabineEventBus.listener = null
        }
    }

    override fun onPause() {
        super.onPause()
        CabineEventBus.listener = null
    }

    private fun startCabineService() {
        try {
            val svc = Intent(this, CabineForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
        } catch (e: Exception) { }
    }

    private fun pushToWeb(jsonString: String) {
        try {
            if (!::webView.isInitialized || !pageReady) return
            val quoted = JSONObject.quote(jsonString)
            webView.evaluateJavascript(
                "window.onNativeEvent && window.onNativeEvent($quoted);",
                null
            )
        } catch (e: Exception) { }
    }

    // Rejoue la file complète, dans l'ordre chronologique,
    // sans rien effacer : l'effacement se fait par ackEvent
    private fun replayQueue() {
        try {
            if (!pageReady) return
            val list = SmsQueue.peek(this)
            val events = mutableListOf<JSONObject>()
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                // Compatibilité avec les anciens SMS sauvés au format court
                if (!o.has("rawText")) o.put("rawText", o.optString("body"))
                if (!o.has("source")) o.put("source", "SMS")
                if (!o.has("timestamp")) o.put("timestamp", o.optLong("ts"))
                if (o.optString("source") == "SMS") {
                    o.put("isLiveSms", true)
                    o.put("autoCommit", true)
                }
                events.add(o)
            }
            events.sortBy { it.optLong("timestamp", it.optLong("ts")) }
            for (event in events) {
                pushToWeb(event.toString())
            }
        } catch (e: Exception) { }
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1001)
        }
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun openAccessibilitySettings() {
            runOnUiThread {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        // Le JavaScript appelle ceci après avoir traité un événement :
        // seulement là, on l'efface de la file
        @JavascriptInterface
        fun ackEvent(eventId: String?) {
            if (!eventId.isNullOrBlank()) {
                SmsQueue.remove(this@MainActivity, eventId)
            }
        }

        @JavascriptInterface
        fun getPendingSms(): String {
            return try {
                SmsQueue.peek(this@MainActivity).toString()
            } catch (e: Exception) {
                "[]"
            }
        }
    }
}
