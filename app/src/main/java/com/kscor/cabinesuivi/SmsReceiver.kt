package com.kscor.cabinesuivi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        val body = messages.joinToString(" ") { it.messageBody ?: "" }.trim()
        val sender = messages.firstOrNull()?.originatingAddress ?: ""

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
            autoCommit = true
        )
    }
}
