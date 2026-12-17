package com.kscor.cabinesuivi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import org.json.JSONArray
import org.json.JSONObject

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val body = messages.joinToString(" ") { it.messageBody ?: "" }.trim()
        if (body.isBlank()) return

        val sender = messages.firstOrNull()?.originatingAddress ?: ""
        val msgTimestamp = messages.firstOrNull()?.timestampMillis
            ?.takeIf { it > 0L }
            ?: System.currentTimeMillis()

        val upper = "$sender $body".uppercase()
        val operator = when {
            upper.contains("MTN") || upper.contains("MOMO") -> "MTN"
            upper.contains("MOOV") || upper.contains("FLOOZ") -> "MOOV"
            upper.contains("CELTIIS") -> "CELTIIS"
            else -> return
        }

        // 1. SAUVEGARDE D'ABORD, même appli fermée complètement
        // Sans ça, si la WebView est morte, le SMS est perdu pour toujours
        SmsQueue.save(context, operator, body, msgTimestamp)

        // 2. PUIS envoi en direct si l'appli est ouverte
        // Si elle est fermée, ce n'est pas grave, c'est déjà sauvegardé
        try {
            CabineEventBus.emit(
                operator = operator,
                rawText = body,
                source = "SMS",
                isLiveSms = true,
                timestamp = msgTimestamp,
                autoCommit = true
            )
        } catch (e: Exception) {
            // Appli fermée : on ne fait rien, le SMS est déjà sauvegardé
        }
    }
}

object SmsQueue {
    private const val PREFS = "cabine_sms_queue"
    private const val KEY = "pending_sms"
    // 24h : tu peux ouvrir demain, ce sera encore là. Pas 30 min.
    private const val TTL_MS = 24L * 60L * 60L * 1000L

    fun save(context: Context, operator: String, body: String, timestamp: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val arr = try {
            JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }
        val cleaned = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (now - o.optLong("ts", 0L) > TTL_MS) continue // mort après 24h, on jette
            if (o.optString("body") == body && o.optLong("ts") == timestamp) return // déjà sauvegardé
            cleaned.put(o)
        }
        val obj = JSONObject()
        obj.put("operator", operator)
        obj.put("body", body)
        obj.put("ts", timestamp)
        cleaned.put(obj)
        prefs.edit().putString(KEY, cleaned.toString()).apply()
    }

    // Appelé par le HTML à l'ouverture : on donne ET on efface tout de suite
    // Comme ça, même si tu rouvres 2 fois, ça ne se reconfirme pas
    fun drain(context: Context): List<JSONObject> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val arr = try {
            JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }
        val out = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (now - o.optLong("ts", 0L) > TTL_MS) continue
            out.add(o)
        }
        prefs.edit().putString(KEY, "[]").apply()
        return out
    }
}
