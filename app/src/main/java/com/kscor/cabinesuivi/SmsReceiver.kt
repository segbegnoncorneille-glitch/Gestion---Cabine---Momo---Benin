package com.kscor.cabinesuivi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context != null) CabineEventBus.init(context)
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

        CabineEventBus.emit(
            operator = operator,
            rawText = body,
            source = "SMS",
            isLiveSms = true,
            timestamp = msgTimestamp,
            autoCommit = true
        )
    }
}
