package com.kscor.cabinesuivi

import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

object CabineEventBus {
    private val pendingEvents = CopyOnWriteArrayList<String>()
    var listener: ((String) -> Unit)? = null

    fun emit(
        operator: String? = null,
        opType: String? = null,
        amount: Long? = null,
        phone: String? = null,
        balBefore: Long? = null,
        balAfter: Long? = null,
        rawText: String? = null,
        source: String = "USSD",
        isLiveSms: Boolean = false,
        timestamp: Long = System.currentTimeMillis(),
        autoCommit: Boolean = false
    ) {
        val json = JSONObject().apply {
            if (operator != null) put("operator", operator)
            if (opType != null) put("opType", opType)
            if (amount != null && amount > 0) put("amount", amount)
            if (phone != null) put("phone", phone)
            if (balBefore != null) put("balBefore", balBefore)
            if (balAfter != null) put("balAfter", balAfter)
            if (rawText != null) put("rawText", rawText)
            put("source", source)
            put("isLiveSms", isLiveSms)
            put("timestamp", timestamp)
            put("autoCommit", autoCommit)
        }.toString()

        val activeListener = listener
        if (activeListener != null) {
            activeListener.invoke(json)
        } else {
            pendingEvents.add(json)
        }
    }

    fun flushPending(target: (String) -> Unit) {
        val copy = pendingEvents.toList()
        pendingEvents.clear()
        copy.forEach { target(it) }
    }
}
