package com.kscor.cabinesuivi.ussd

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.kscor.cabinesuivi.CabineEventBus

class BalanceAccessibilityService : AccessibilityService() {
    private var currentOperator: String? = null
    private var currentOpType: String? = null
    private var currentAmount: Long? = null
    private var currentPhone: String? = null
    private var lastEmittedText: String = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        collectText(root, texts)
        val fullText = texts.joinToString(" ").replace("\\s+".toRegex(), " ").trim()
        if (fullText.isEmpty() || fullText == lastEmittedText) return
        lastEmittedText = fullText

        // 1. Détection du réseau dès le code USSD ou le texte affiché
        when {
            fullText.contains("*840#") || fullText.contains("MTN", ignoreCase = true) || fullText.contains("MoMo", ignoreCase = true) ->
                currentOperator = "MTN"
            fullText.contains("*855#") || fullText.contains("*811#") || fullText.contains("Moov", ignoreCase = true) || fullText.contains("Flooz", ignoreCase = true) ->
                currentOperator = "MOOV"
            fullText.contains("*737#") || fullText.contains("Celtiis", ignoreCase = true) ->
                currentOperator = "CELTIIS"
        }

        // 2. Détection du type d'opération
        when {
            Regex("retrait|d[eé]caissement|\\*811\\*2\\*2|\\*855\\*2", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "RETRAIT"
            Regex("d[eé]p[oô]t|versement|transfert|\\*811\\*1\\*1|\\*855\\*1", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "DEPOT"
            Regex("forfait|internet|go pack|\\*840\\*1(23|72|73)", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "FORFAIT"
            Regex("cr[eé]dit|credit|\\*811\\*3\\*2|\\*855\\*3", RegexOption.IGNORE_CASE).containsMatchIn(fullText) ->
                currentOpType = "CREDIT"
        }

        // 3. Extraction montant, numéro et solde
        Regex("(?:montant|de|depot|dépôt|retrait)\\s*:?\\s*(\\d+)\\s*(?:F|FCFA)", RegexOption.IGNORE_CASE)
            .find(fullText)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { currentAmount = it }

        Regex("\\b(22901\\d{8}|229\\d{8}|01\\d{8}|\\d{8})\\b")
            .find(fullText)?.groupValues?.getOrNull(1)?.let { currentPhone = it }

        val newBalance = Regex("(?:nouveau\\s+solde|solde\\s+actuel(?:\\s+est\\s+de)?|solde)\\s*:?\\s*(\\d+)", RegexOption.IGNORE_CASE)
            .find(fullText)?.groupValues?.getOrNull(1)?.toLongOrNull()

        val isFinalConfirmation = Regex("succ[eè]s|effectu[eé]|confirm[eé]|nouveau\\s+solde", RegexOption.IGNORE_CASE)
            .containsMatchIn(fullText)

        if (currentOperator != null) {
            CabineEventBus.emit(
                operator = currentOperator,
                opType = currentOpType,
                amount = currentAmount,
                phone = currentPhone,
                balAfter = newBalance,
                rawText = fullText,
                autoCommit = isFinalConfirmation && newBalance != null
            )
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out)
        }
    }

    override fun onInterrupt() {}
}
