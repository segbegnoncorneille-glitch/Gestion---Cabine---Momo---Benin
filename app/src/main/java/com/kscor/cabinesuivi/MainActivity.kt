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
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView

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
                    CabineEventBus.flushPending { pushToWeb(it) }
                    replaySavedSms()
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
        CabineEventBus.listener = { json -> runOnUiThread { pushToWeb(json) } }
        CabineEventBus.flushPending { pushToWeb(it) }
        replaySavedSms()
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
            if (!::webView.isInitialized) return
            val quoted = JSONObject.quote(jsonString)
            webView.evaluateJavascript("window.onNativeEvent && window.onNativeEvent($quoted);", null)
        } catch (e: Exception) { }
    }

    private fun replaySavedSms() {
        try {
            if (!::webView.isInitialized) return
            val list = SmsQueue.drain(this)
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val obj = JSONObject()
                obj.put("operator", o.optString("operator"))
                obj.put("rawText", o.optString("body"))
                obj.put("source", "SMS")
                obj.put("isLiveSms", true)
                obj.put("timestamp", o.optLong("ts"))
                obj.put("autoCommit", true)
                pushToWeb(obj.toString())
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

        @JavascriptInterface
        fun getPendingSms(): String {
            return try {
                val list = SmsQueue.drain(this@MainActivity)
                val arr = JSONArray()
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    val obj = JSONObject()
                    obj.put("operator", o.optString("operator"))
                    obj.put("rawText", o.optString("body"))
                    obj.put("timestamp", o.optLong("ts"))
                    arr.put(obj)
                }
                arr.toString()
            } catch (e: Exception) {
                "[]"
            }
        }
    }
}
