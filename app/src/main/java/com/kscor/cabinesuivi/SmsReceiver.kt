package com.kscor.cabinesuivi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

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

        // 1 SEULE action : on sauve dans SmsQueue.kt
        // C'est MainActivity qui va le rejouer UNE SEULE FOIS
        // Pas de emit ici, sinon double
        SmsQueue.save(context, operator, body, msgTimestamp)

        // On prévient MainActivity si elle est ouverte, pour rejouer tout de suite
        try {
            context.sendBroadcast(Intent("com.kscor.cabinesuivi.NEW_SMS_QUEUED"))
        } catch (e: Exception) { }
    }
}
