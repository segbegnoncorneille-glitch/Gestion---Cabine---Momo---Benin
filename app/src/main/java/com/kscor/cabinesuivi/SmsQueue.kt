package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SmsQueue {

    private const val PREFS = "cabine_sms_queue"
    private const val KEY = "pending_sms"

    // Appelé par SmsReceiver quand l'appli est fermée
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
    // Retourne List<JSONObject> pour que MainActivity puisse faire o.optString()
    // Et efface tout de suite, donc pas de 2ème reconfirmation
    fun drain(context: Context): List<JSONObject> {
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val old = prefs.getString(KEY, "[]") ?: "[]"
            prefs.edit().remove(KEY).apply()
            val arr = JSONArray(old)
            val out = ArrayList<JSONObject>()
            for (i in 0 until arr.length()) {
                try {
                    out.add(arr.getJSONObject(i))
                } catch (e: Exception) {
                }
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }
}
