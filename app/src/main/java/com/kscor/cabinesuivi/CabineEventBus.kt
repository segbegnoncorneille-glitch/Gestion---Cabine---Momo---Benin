package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

object CabineEventBus {
    private val pendingEvents = CopyOnWriteArrayList<String>()
    var listener: ((String) -> Unit)? = null

    // Contexte pour sauver dans le cahier qui reste même fermée
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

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
            // Ouverte : comme avant, en direct
            activeListener.invoke(json)
        } else {
            // Fermée : on ne met plus seulement en mémoire qui s'efface
            if (autoCommit && operator != null && rawText != null) {
                // Vraie confirmation finale -> on sauve dans SmsQueue, ça reste même si Android tue
                // MainActivity le rejoue déjà avec replaySavedSms()
                try {
                    val ctx = appContext
                    if (ctx != null) {
                        SmsQueue.save(ctx, operator, rawText, timestamp)
                    } else {
                        pendingEvents.add(json)
                    }
                } catch (e: Exception) {
                    pendingEvents.add(json)
                }
            } else {
                // Intermédiaire, pas fini -> on garde en mémoire comme avant, pas de faux en attente
                pendingEvents.add(json)
            }
        }
    }

    fun flushPending(target: (String) -> Unit) {
        val copy = pendingEvents.toList()
        pendingEvents.clear()
        copy.forEach { target(it) }
    }
}
