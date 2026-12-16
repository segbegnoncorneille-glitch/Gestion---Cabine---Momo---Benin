package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SmsQueue {

    private const val PREFS = "cabine_sms_queue"
    private const val KEY = "pending_sms"

    // Appelé par SmsReceiver quand l'appli est fermée
    // Ça sauvegarde le SMS pour le rejouer 1 seule fois après
    fun save(context: Context, operator: String, body: String, ts: Long) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val old = prefs.getString(KEY, "[]") ?: "[]"
            val arr = JSONArray(old)
            val obj = JSONObject()
            obj.put("operator", operator)
            obj.put("body", body)
            obj.put("ts", ts)
            arr.put(obj)
            prefs.edit().putString(KEY, arr.toString()).apply()
        } catch (e: Exception) {
        }
    }

    // Appelé par MainActivity au retour
    // Ça donne la liste ET ça efface tout de suite
    // Donc pas de 2ème reconfirmation
    fun drain(context: Context): JSONArray {
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val old = prefs.getString(KEY, "[]") ?: "[]"
            prefs.edit().remove(KEY).apply()
            JSONArray(old)
        } catch (e: Exception) {
            JSONArray()
        }
    }
}
