package com.sosauce.cinnamon.core.utils

enum class RuleResult { PASS, SILENT, HIDE }

private val marks = Regex("[\\p{M}\\p{Cf}ـ]+")
private val spaces = Regex("[\\s\\p{Z}]+")
private fun fold(value: String) = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKD)
    .lowercase().replace(marks, "").replace(spaces, " ").trim()

fun matchMessage(body: String, hidden: String, silent: String): RuleResult {
    val text = fold(body)
    fun matches(terms: String) = terms.lineSequence().map(::fold).any { rule ->
        if (!rule.startsWith('=')) return@any rule.isNotEmpty() && text.contains(rule)
        val term = rule.drop(1).trim()
        if (term.isEmpty()) return@any false
        var index = text.indexOf(term)
        while (index >= 0) {
            if (text.getOrNull(index - 1)?.isLetterOrDigit() != true &&
                text.getOrNull(index + term.length)?.isLetterOrDigit() != true) return@any true
            index = text.indexOf(term, index + 1)
        }
        false
    }
    return when {
        matches(hidden) -> RuleResult.HIDE
        matches(silent) -> RuleResult.SILENT
        else -> RuleResult.PASS
    }
}

