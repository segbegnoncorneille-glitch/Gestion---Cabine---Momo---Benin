package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONObject

object CabineEventBus {

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentListener: ((String) -> Unit)? = null

    fun setListener(l: ((String) -> Unit)?) {
        currentListener = l
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun emit(
        operator: String? = "",
        rawText: String? = "",
        source: String? = "USSD",
        isLiveSms: Boolean = false,
        timestamp: Long = System.currentTimeMillis(),
        autoCommit: Boolean = false,
        opType: String? = "",
        amount: Long? = null,
        phone: String? = "",
        balAfter: Long? = null,
        txId: String? = "",
        clientName: String? = "",
        cancelled: Boolean = false,
        callerContext: Context? = null
    ) {
        val event = JSONObject().apply {
            put("operator", operator ?: "")
            put("rawText", rawText ?: "")
            put("body", rawText ?: "")
            put("source", source ?: "USSD")
            put("isLiveSms", isLiveSms)
            put("autoCommit", autoCommit)
            put("timestamp", timestamp)
            put("ts", timestamp)
            if (!opType.isNullOrBlank()) put("opType", opType)
            if (amount != null && amount > 0) put("amount", amount)
            if (!phone.isNullOrBlank()) put("phone", phone)
            if (balAfter != null && balAfter > 0) put("balAfter", balAfter)
            if (!txId.isNullOrBlank()) put("txId", txId)
            if (!clientName.isNullOrBlank()) put("clientName", clientName)
            put("cancelled", cancelled)
        }
        if (callerContext != null) {
            appContext = callerContext.applicationContext
        }
        dispatch(event)
    }

    fun dispatch(event: JSONObject) {
        val current = currentListener
        if (current != null) {
            current.invoke(event.toString())
            return
        }
        val ctx = appContext ?: return
        if (isUseful(event)) {
            SmsQueue.saveEvent(ctx, event)
        }
    }

    fun flushPending(callback: (String) -> Unit) {
        val ctx = appContext ?: return
        val arr = SmsQueue.peek(ctx)
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            callback(item.toString())
        }
    }

    fun flushPending(context: Context, callback: (String) -> Unit) {
        init(context)
        flushPending(callback)
    }

    private fun isUseful(event: JSONObject): Boolean {
        if (event.optBoolean("autoCommit")) return true
        val source = event.optString("source").uppercase()
        if (source == "SMS") return true
        if (event.optString("phone").isNotBlank()) return true
        val raw = event.optString("rawText")
        return Regex("""01\d{8}""").containsMatchIn(raw)
    }
}
