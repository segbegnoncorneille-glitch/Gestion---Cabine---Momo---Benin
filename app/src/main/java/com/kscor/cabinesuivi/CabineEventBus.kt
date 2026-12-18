package com.kscor.cabinesuivi

import android.content.Context
import org.json.JSONObject

object CabineEventBus {

    private var appContext: Context? = null

    // Écouteur posé par MainActivity quand la page est prête.
    // Tant qu'il est null, les événements partent dans la file native.
    @Volatile
    var listener: ((String) -> Unit)? = null

    fun setListener(l: ((String) -> Unit)?) {
        listener = l
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun emit(
        operator: String = "",
        rawText: String = "",
        source: String = "USSD",
        isLiveSms: Boolean = false,
        timestamp: Long = System.currentTimeMillis(),
        autoCommit: Boolean = false,
        opType: String = "",
        amount: Int = 0,
        phone: String = "",
        balAfter: Int = 0,
        txId: String = "",
        clientName: String = "",
        cancelled: Boolean = false
    ) {
        val event = JSONObject().apply {
            put("operator", operator)
            put("rawText", rawText)
            put("body", rawText)
            put("source", source)
            put("isLiveSms", isLiveSms)
            put("autoCommit", autoCommit)
            put("timestamp", timestamp)
            put("ts", timestamp)
            if (opType.isNotBlank()) put("opType", opType)
            if (amount > 0) put("amount", amount)
            if (phone.isNotBlank()) put("phone", phone)
            if (balAfter > 0) put("balAfter", balAfter)
            if (txId.isNotBlank()) put("txId", txId)
            if (clientName.isNotBlank()) put("clientName", clientName)
            put("cancelled", cancelled)
        }
        dispatch(event)
    }

    fun dispatch(event: JSONObject) {
        val current = listener
        if (current != null) {
            current.invoke(event.toString())
            return
        }
        // Page fermée ou pas encore prête : on sauve, on ne perd rien
        val ctx = appContext ?: return
        if (isUseful(event)) {
            SmsQueue.saveEvent(ctx, event)
        }
    }

    // On ne remplit pas la file avec les écrans de menu sans numéro.
    // Un SMS est toujours gardé. Un écran USSD est gardé s'il porte
    // un numéro béninois, car c'est lui qui crée l'attente côté JavaScript.
    private fun isUseful(event: JSONObject): Boolean {
        val source = event.optString("source").uppercase()
        if (source == "SMS") return true
        if (event.optString("phone").isNotBlank()) return true
        val raw = event.optString("rawText")
        return Regex("""01\d{8}""").containsMatchIn(raw)
    }
}
