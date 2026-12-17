package com.kscor.cabinesuivi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        try {
            if (context == null || intent == null) return
            if (intent.action != Telephony.SMS_RECEIVED_ACTION) return

            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (messages.isEmpty()) return

            val sender = messages[0].originatingAddress ?: ""
            val body = messages.joinToString("") { it.messageBody ?: "" }
            if (body.isBlank()) return

            val operator = when {
                sender.contains("MTN", ignoreCase = true) -> "MTN"
                sender.contains("MOOV", ignoreCase = true) -> "MOOV"
                sender.contains("CELTIIS", ignoreCase = true) -> "CELTIIS"
                sender.contains("677", ignoreCase = true) -> "MTN"
                sender.contains("61", ignoreCase = true) -> "MOOV"
                else -> "MTN"
            }

            // On sauve TOUJOURS, même appli ouverte.
            // MainActivity.replaySavedSms() va le rejouer et le vider.
            // Comme ça, pas de double, pas de perte.
            SmsQueue.save(context, operator, body, System.currentTimeMillis())

            // Si l'appli est ouverte, on prévient MainActivity de rejouer tout de suite
            // en relançant un petit broadcast interne
            try {
                val i = Intent("com.kscor.cabinesuivi.NEW_SMS_QUEUED")
                context.sendBroadcast(i)
            } catch (e: Exception) { }

        } catch (e: Exception) { }
    }
}
