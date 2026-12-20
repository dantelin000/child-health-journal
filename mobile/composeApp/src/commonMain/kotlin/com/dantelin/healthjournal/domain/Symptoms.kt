package com.dantelin.healthjournal.domain

/** Quick symptom choices, identical to the web version so stored text stays compatible. */
data class SymptomOption(val key: String, val icon: String, val label: String)

val SYMPTOM_OPTIONS = listOf(
    SymptomOption("low_fever", "🌡️", "低烧"),
    SymptomOption("fever_38", "🌡️", "发热 38°C"),
    SymptomOption("fever_39", "🔥", "高烧 39°C"),
    SymptomOption("vomiting", "🤮", "呕吐"),
    SymptomOption("runny_nose", "🤧", "流鼻涕"),
    SymptomOption("cough", "😷", "咳嗽"),
)

/** Stored as: first line = chosen labels joined by "、", then free-text details. */
fun joinSymptoms(selected: Set<String>, details: String): String {
    val summary = SYMPTOM_OPTIONS.filter { it.key in selected }.joinToString("、") { it.label }
    return listOf(summary, details.trim()).filter { it.isNotEmpty() }.joinToString("\n")
}

/** Only a whole first line of known labels is recognised; all other text is preserved. */
fun splitSymptoms(value: String): Pair<Set<String>, String> {
    if (value.isEmpty()) return emptySet<String>() to ""
    val newline = value.indexOf('\n')
    val first = if (newline >= 0) value.substring(0, newline) else value
    val details = if (newline >= 0) value.substring(newline + 1) else ""
    val known = SYMPTOM_OPTIONS.associate { it.label to it.key }
    val labels = first.split("、")
    return if (labels.all { it in known }) labels.map { known.getValue(it) }.toSet() to details
    else emptySet<String>() to value
}
