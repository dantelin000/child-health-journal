package com.dantelin.healthjournal.domain

import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Records keep the web version's "yyyy-MM-ddTHH:mm" local-time text. */
fun nowLocal(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

fun formatOccurred(value: LocalDateTime): String {
    fun two(n: Int) = n.toString().padStart(2, '0')
    return "${value.year}-${two(value.monthNumber)}-${two(value.dayOfMonth)}T${two(value.hour)}:${two(value.minute)}"
}

fun nowOccurred(): String = formatOccurred(nowLocal())

fun nowStamp(): String = Clock.System.now().toString()

fun today(): LocalDate = nowLocal().date

fun parseOccurred(value: String): LocalDateTime? = runCatching {
    LocalDateTime.parse(value.take(16))
}.getOrNull()

fun occurredDate(value: String): LocalDate? = runCatching { LocalDate.parse(value.take(10)) }.getOrNull()

fun displayOccurred(value: String): String = value.take(16).replace('T', ' ')

private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

fun weekdayLabel(date: LocalDate): String = WEEKDAYS[date.dayOfWeek.ordinal]
