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

        // 1 SEULE LIGNE AJOUTÉE : pour que CabineEventBus puisse sauver dans SmsQueue quand c'est fermé
        CabineEventBus.init(this)

        // 1. LANCE LE SERVICE DE VEILLE, même appli fermée après
        // C'est lui qui garde "Cabine en veille" dans la barre de notification
        // Sans lui, Android tue tout quand tu balayes
        startCabineService()

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    // D'abord les événements en direct, puis les SMS arrivés appli fermée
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
        // On relance le service à chaque retour, au cas où Android l'aurait tué
        startCabineService()
        CabineEventBus.listener = { json -> runOnUiThread { pushToWeb(json) } }
        CabineEventBus.flushPending { pushToWeb(it) }
        // Si la page est déjà chargée, on rejoue aussi les SMS sauvegardés
        replaySavedSms()
    }

    override fun onPause() {
        super.onPause()
        CabineEventBus.listener = null
        // On ne stoppe PAS le service ici, c'est volontaire :
        // même en pause / fermée, ça doit continuer à travailler
    }

    private fun startCabineService() {
        try {
            val svc = Intent(this, CabineForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
        } catch (e: Exception) {
            // Si le service ne démarre pas, l'appli continue quand même
        }
    }

    private fun pushToWeb(jsonString: String) {
        try {
            if (!::webView.isInitialized) return
            val quoted = JSONObject.quote(jsonString)
            webView.evaluateJavascript("window.onNativeEvent && window.onNativeEvent($quoted);", null)
        } catch (e: Exception) { }
    }

    // Rejoue UNE SEULE FOIS les SMS arrivés pendant que c'était fermé
    // SmsQueue.drain() efface tout de suite, donc pas de 2ème reconfirmation
    private fun replaySavedSms() {
        try {
            if (!::webView.isInitialized) return
            val list = SmsQueue.drain(this)
            for (i in 0 until list.size) {
                val o = list[i]
                val obj = JSONObject()
                obj.put("operator", o.optString("operator"))
                obj.put("rawText", o.optString("body"))
                obj.put("source", "SMS")
                obj.put("isLiveSms", true)
                obj.put("timestamp", o.optLong("ts"))
                obj.put("autoCommit", true)
                // Même format que CabineEventBus, donc même loi Crédit / Dépôt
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

        // Pour le HTML si jamais il veut récupérer lui-même la file
        @JavascriptInterface
        fun getPendingSms(): String {
            return try {
                val list = SmsQueue.drain(this@MainActivity)
                val arr = JSONArray()
                for (i in 0 until list.size) {
                    val o = list[i]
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
