package com.dantelin.healthjournal.domain

private val CLOCK = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

/** Parsed sleep value. [legacy] holds older free text that is kept as-is. */
data class SleepValue(val start: String = "", val end: String = "", val legacy: String = "")

/** Same text formats as the web version: "21:30–06:45", "入睡 21:30", "醒来 06:45". */
fun formatSleep(start: String, end: String): String = when {
    start.isNotEmpty() && end.isNotEmpty() -> "$start–$end"
    start.isNotEmpty() -> "入睡 $start"
    end.isNotEmpty() -> "醒来 $end"
    else -> ""
}

fun parseSleep(value: String): SleepValue {
    val parts = value.split("–")
    if (parts.size == 2 && CLOCK.matches(parts[0]) && CLOCK.matches(parts[1])) {
        return SleepValue(parts[0], parts[1])
    }
    if (value.startsWith("入睡 ") && CLOCK.matches(value.substring(3))) return SleepValue(start = value.substring(3))
    if (value.startsWith("醒来 ") && CLOCK.matches(value.substring(3))) return SleepValue(end = value.substring(3))
    return SleepValue(legacy = value)
}

fun isClock(value: String) = CLOCK.matches(value)

/** Clock-face duration; waking earlier than sleeping counts as the next day. */
fun sleepMinutes(start: String, end: String): Int? {
    if (start.isEmpty() || end.isEmpty() || start == end) return null
    val (sh, sm) = start.split(":").map { it.toInt() }
    val (eh, em) = end.split(":").map { it.toInt() }
    return ((eh * 60 + em - sh * 60 - sm) % (24 * 60) + 24 * 60) % (24 * 60)
}

fun formatMinutes(minutes: Int): String = "${minutes / 60} 小时 ${minutes % 60} 分"
