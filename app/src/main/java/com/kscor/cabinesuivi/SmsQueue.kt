package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object SmsQueue {

    private const val PREFS = "cabine_sms_queue"
    private const val KEY = "pending_sms"
    private val lock = Any()

    fun save(context: Context, operator: String, body: String, ts: Long) {
        val obj = JSONObject().apply {
            put("operator", operator)
            put("body", body)
            put("rawText", body)
            put("source", "SMS")
            put("isLiveSms", true)
            put("autoCommit", true)
            put("timestamp", ts)
            put("ts", ts)
        }
        saveEvent(context, obj)
    }

    fun saveEvent(context: Context, event: JSONObject) {
        synchronized(lock) {
            try {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val arr = JSONArray(prefs.getString(KEY, "[]") ?: "[]")

                val source = event.optString("source")
                val raw = event.optString("rawText", event.optString("body"))
                val ts = event.optLong("timestamp", event.optLong("ts"))

                val isDuplicate = (0 until arr.length()).any { i ->
                    val item = arr.optJSONObject(i) ?: return@any false
                    item.optString("source") == source &&
                        item.optString("rawText", item.optString("body")) == raw &&
                        kotlin.math.abs(item.optLong("timestamp", item.optLong("ts")) - ts) < 10000L
                }
                if (isDuplicate) return

                if (event.optString("eventId").isBlank()) {
                    event.put("eventId", UUID.randomUUID().toString())
                }
                arr.put(event)
                prefs.edit().putString(KEY, arr.toString()).commit()
            } catch (_: Exception) {
            }
        }
    }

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

    fun remove(context: Context, eventId: String) {
        synchronized(lock) {
            try {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val arr = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
                val out = JSONArray()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optString("eventId") != eventId) out.put(item)
                }
                prefs.edit().putString(KEY, out.toString()).commit()
            } catch (_: Exception) {
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            try {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                prefs.edit().remove(KEY).commit()
            } catch (_: Exception) {
            }
        }
    }

    fun drain(context: Context): JSONArray {
        synchronized(lock) {
            val data = peek(context)
            clear(context)
            return data
        }
    }
}
