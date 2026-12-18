package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SmsQueue {

    private const val PREFS = "cabine_sms_queue"
    private const val KEY = "pending_sms"
    private val lock = Any()

    fun save(context: Context, operator: String, body: String, ts: Long) {
        synchronized(lock) {
            try {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val raw = prefs.getString(KEY, "[]") ?: "[]"
                val arr = JSONArray(raw)

                // Évite un doublon exact consécutif (même opérateur, texte et horodatage proche)
                val isDuplicate = (0 until arr.length()).any { i ->
                    val item = arr.optJSONObject(i)
                    item != null &&
                        item.optString("operator") == operator &&
                        item.optString("body") == body &&
                        kotlin.math.abs(item.optLong("ts") - ts) < 2000L
                }
                if (isDuplicate) return

                val obj = JSONObject().apply {
                    put("operator", operator)
                    put("body", body)
                    put("ts", ts)
                }
                arr.put(obj)
                prefs.edit().putString(KEY, arr.toString()).commit()
            } catch (_: Exception) {
            }
        }
    }

    // Lecture seule : à appeler au démarrage de MainActivity
    fun peek(context: Context): JSONArray {
        synchronized(lock) {
            return try {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                JSONArray(prefs.getString(KEY, "[]") ?: "[]")
            } catch (_: Exception) {
                JSONArray()
            }
        }
    }

    // À appeler UNIQUEMENT après que MainActivity a traité et enregistré la file
    fun clear(context: Context) {
        synchronized(lock) {
            try {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                prefs.edit().remove(KEY).commit()
            } catch (_: Exception) {
            }
        }
    }

    // Conservé si tu veux garder l'ancien appel direct
    fun drain(context: Context): JSONArray {
        synchronized(lock) {
            val data = peek(context)
            clear(context)
            return data
        }
    }
}
