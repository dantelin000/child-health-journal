package com.dantelin.healthjournal.ui

import com.dantelin.healthjournal.data.RecordItem
import com.dantelin.healthjournal.domain.parseSleep
import com.dantelin.healthjournal.domain.sleepMinutes
import com.dantelin.healthjournal.domain.splitSymptoms
import com.dantelin.healthjournal.i18n.Strings

/** Symptoms as shown: known quick choices in the app language, other text unchanged. */
fun displaySymptoms(stored: String, s: Strings): String {
    val (chosen, details) = splitSymptoms(stored)
    if (chosen.isEmpty()) return stored
    val labels = com.dantelin.healthjournal.domain.SYMPTOM_OPTIONS.filter { it.key in chosen }
        .joinToString(s.listSep) { s.symptomLabel(it.key) }
    return listOf(labels, details).filter { it.isNotBlank() }.joinToString("\n")
}

/** Short lines shown on list cards; full text stays in the record itself. */
fun summaryLines(record: RecordItem, s: Strings): List<Pair<String, String>> {
    val lines = mutableListOf<Pair<String, String>>()
    fun add(label: String, text: String) { lines += label to text }
    if (record.temperature.isNotBlank()) add(s.temperature, record.temperature)
    if (record.symptoms.isNotBlank()) add(s.symptoms, displaySymptoms(record.symptoms, s).replace("\n", "; "))
    if (record.sleepTime.isNotBlank()) {
        val sleep = parseSleep(record.sleepTime)
        val text = if (sleep.legacy.isNotEmpty()) sleep.legacy else buildString {
            if (sleep.start.isNotEmpty()) append("${s.asleepAt} ${sleep.start}")
            if (sleep.end.isNotEmpty()) { if (isNotEmpty()) append(", "); append("${s.awakeAt} ${sleep.end}") }
            sleepMinutes(sleep.start, sleep.end)?.let { append(" (${s.duration(it)})") }
        }
        add(s.sleep, text)
    }
    if (record.medication.isNotBlank()) add(s.medicationField, record.medication)
    if (record.care.isNotBlank()) add(s.care, record.care)
    if (record.notes.isNotBlank()) add(s.notesField, record.notes)
    return lines.map { (label, text) -> (label + s.colon) to text }
}

/** Keyword match over the same fields as the web search, case-insensitive. */
fun matches(record: RecordItem, keyword: String, memberLabel: String, s: Strings): Boolean {
    if (keyword.isBlank()) return true
    val k = keyword.trim().lowercase()
    return listOf(
        memberLabel, record.child, record.temperature, record.symptoms, displaySymptoms(record.symptoms, s),
        record.medication, record.care, record.notes, record.sleepTime, record.attachmentNames,
    ).any { it.lowercase().contains(k) }
}
