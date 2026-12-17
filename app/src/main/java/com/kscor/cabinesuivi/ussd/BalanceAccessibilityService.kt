package com.kscor.cabinesuivi.ussd

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.kscor.cabinesuivi.CabineEventBus
import com.kscor.cabinesuivi.SmsQueue

class BalanceAccessibilityService : AccessibilityService() {
    private var currentOperator: String? = null
    private var currentOpType: String? = null
    private var currentAmount: Long? = null
    private var currentPhone: String? = null
    private var lastEmittedText: String = ""

    private val blockedPackageKeywords = listOf(
        "messaging",
        "mms",
        "sms",
        "contacts",
        "calendar",
        "gallery",
        "photos",
        "youtube",
        "whatsapp",
        "telegram",
        "facebook",
        "tiktok"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = (event.packageName?.toString() ?: rootInActiveWindow?.packageName?.toString() ?: "").lowercase()
        if (pkg.isBlank() || pkg == packageName.lowercase()) return
        if (blockedPackageKeywords.any { pkg.contains(it) }) return

        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        collectText(root, texts)
        val fullText = texts.joinToString(" ").replace("\\s+".toRegex(), " ").trim()
        if (fullText.isEmpty() || fullText == lastEmittedText) return
        lastEmittedText = fullText

        // Ignore explicit messaging / inbox UI text
        if (Regex("\\b(bo[îi]te\\s+de\\s+r[eé]ception|messages?|conversations?|agenda|contacts?)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(fullText) &&
            !Regex("\\*(?:840|855|811|737)#|message\\s+mtn|forfait|d[eé]p[oô]t|retrait", RegexOption.IGNORE_CASE)
                .containsMatchIn(fullText)
        ) {
            return
        }

        // Réinitialise la session en cours si un nouveau code USSD de démarrage est composé
        val startCodeRegex = Regex("\\*(?:840|855|811|737)#")
        if (startCodeRegex.containsMatchIn(fullText) &&
            !Regex("vous\\s+avez|vendu|envoy[eé]|paiement|solde|succ[eè]s|effectu[eé]|confirm[eé]", RegexOption.IGNORE_CASE)
                .containsMatchIn(fullText)
        ) {
            currentOpType = null
            currentAmount = null
            currentPhone = null
        }

        // 1. Détection du réseau dès le code USSD ou le texte affiché
        when {
            fullText.contains("*840#") ||
                Regex("\\b(mtn|momo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOperator = "MTN"

            fullText.contains("*855#") || fullText.contains("*811#") ||
                Regex("\\b(moov|flooz)\\b", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOperator = "MOOV"

            fullText.contains("*737#") ||
                Regex("\\bceltiis\\b", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOperator = "CELTIIS"
        }

        // 2. Détection du type d'opération
        when {
            Regex("retrait|d[eé]caissement|\\*811\\*2\\*2|\\*855\\*2", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "RETRAIT"

            Regex("d[eé]p[oô]t|versement|transfert|\\*811\\*1\\*1|\\*855\\*1", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "DEPOT"

            Regex("forfait|internet|go\\s*pack|maxi|\\*840\\*1(23|72|73)", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "FORFAIT"

            Regex("cr[eé]dit|credit|recharge|vous\\s+avez\\s+envoy[eé]|\\*811\\*3\\*2|\\*855\\*3", RegexOption.IGNORE_CASE)
                .containsMatchIn(fullText) ->
                currentOpType = "CREDIT"
        }

        // 3. Extraction montant (hors solde), numéro béninois et solde
        val textWithoutBalance = fullText.replace(
            Regex("(?:nouveau\\s+solde|solde\\s+actuel(?:\\s+est\\s+de)?|solde)\\s*:?\\s*\\d[\\d\\s]*\\s*(?:F|FCFA)?", RegexOption.IGNORE_CASE),
            " "
        )
        val extractedAmount = Regex("(?:montant|envoy[eé]|vendu|paiement|depot|dépôt|retrait|transfert|forfait|credit|crédit)\\s*:?\\s*(\\d[\\d\\s]*)\\s*(?:F|FCFA)?\\b", RegexOption.IGNORE_CASE)
            .find(textWithoutBalance)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace("\\s+".toRegex(), "")
            ?.toLongOrNull()
        if (extractedAmount != null && extractedAmount > 0L) {
            currentAmount = extractedAmount
        }

        val extractedPhone = Regex("\\b(?:229)?(01\\d{8})\\b")
            .find(fullText)
            ?.groupValues
            ?.getOrNull(1)
        if (extractedPhone != null) {
            currentPhone = extractedPhone
        }

        val newBalance = Regex("(?:nouveau\\s+solde|solde\\s+actuel(?:\\s+est\\s+de)?|solde)\\s*:?\\s*(\\d[\\d\\s]*)\\s*(?:F|FCFA)?", RegexOption.IGNORE_CASE)
            .find(fullText)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace("\\s+".toRegex(), "")
            ?.toLongOrNull()

        val isFinalConfirmation = Regex("vous\\s+avez\\s+vendu|vous\\s+avez\\s+envoy[eé]|paiement\\s+\\d|succ[eè]s|effectu[eé]|confirm[eé]|nouveau\\s+solde", RegexOption.IGNORE_CASE)
            .containsMatchIn(fullText)

        if (currentOperator != null) {
            val ts = System.currentTimeMillis()
            val autoCommit = isFinalConfirmation && (currentAmount ?: 0L) > 0L

            // CORRECTION SANS FAUTE : 1 seul chemin, jamais les 2
            // Si MainActivity est ouverte (listener présent) -> emit en direct, comme avant
            // Si MainActivity est fermée / balayée (listener null) -> save dans SmsQueue, rejoué à la réouverture
            // On ne sauve en fermé que sur confirmation finale, pour ne pas sauver les écrans intermédiaires
            if (CabineEventBus.listener != null) {
                CabineEventBus.emit(
                    operator = currentOperator,
                    opType = currentOpType,
                    amount = currentAmount,
                    phone = currentPhone,
                    balAfter = newBalance,
                    rawText = fullText,
                    source = "USSD",
                    isLiveSms = false,
                    timestamp = ts,
                    autoCommit = autoCommit
                )
            } else {
                if (autoCommit) {
                    try {
                        SmsQueue.save(this, currentOperator!!, fullText, ts)
                        sendBroadcast(Intent("com.kscor.cabinesuivi.NEW_SMS_QUEUED"))
                    } catch (e: Exception) { }
                }
            }

            if (isFinalConfirmation && newBalance != null) {
                currentOpType = null
                currentAmount = null
                currentPhone = null
            }
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                collectText(child, out)
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
    }

    override fun onInterrupt() {}
}
