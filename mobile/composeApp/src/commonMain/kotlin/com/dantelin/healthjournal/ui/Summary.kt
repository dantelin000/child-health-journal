package com.dantelin.healthjournal.ui

import com.dantelin.healthjournal.data.RecordItem
import com.dantelin.healthjournal.domain.parseSleep
import com.dantelin.healthjournal.domain.sleepMinutes
import com.dantelin.healthjournal.domain.formatMinutes

/** Short lines shown on list cards; full text stays in the record itself. */
fun summaryLines(record: RecordItem): List<Pair<String, String>> {
    val lines = mutableListOf<Pair<String, String>>()
    if (record.temperature.isNotBlank()) lines += "体温" to record.temperature
    if (record.symptoms.isNotBlank()) lines += "症状" to record.symptoms.replace('\n', '；')
    if (record.sleepTime.isNotBlank()) {
        val sleep = parseSleep(record.sleepTime)
        val text = if (sleep.legacy.isNotEmpty()) sleep.legacy else buildString {
            if (sleep.start.isNotEmpty()) append("入睡 ${sleep.start}")
            if (sleep.end.isNotEmpty()) { if (isNotEmpty()) append("，"); append("醒来 ${sleep.end}") }
            sleepMinutes(sleep.start, sleep.end)?.let { append("（${formatMinutes(it)}）") }
        }
        lines += "睡眠" to text
    }
    if (record.medication.isNotBlank()) lines += "用药" to record.medication
    if (record.care.isNotBlank()) lines += "就医" to record.care
    if (record.notes.isNotBlank()) lines += "备注" to record.notes
    return lines
}

fun shortSummary(record: RecordItem): String =
    summaryLines(record).firstOrNull()?.let { "${it.first}：${it.second}" } ?: "（无内容）"

/** Keyword match over the same fields as the web search, case-insensitive. */
fun matches(record: RecordItem, keyword: String, memberLabel: String): Boolean {
    if (keyword.isBlank()) return true
    val k = keyword.trim().lowercase()
    return listOf(
        memberLabel, record.child, record.temperature, record.symptoms, record.medication, record.care,
        record.notes, record.sleepTime, record.attachmentNames,
    ).any { it.lowercase().contains(k) }
}
