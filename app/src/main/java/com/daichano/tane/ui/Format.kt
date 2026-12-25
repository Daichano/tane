package com.daichano.tane.ui

import com.daichano.tane.data.Task
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val dayNames = mapOf(
    DayOfWeek.MONDAY to "月", DayOfWeek.TUESDAY to "火", DayOfWeek.WEDNESDAY to "水",
    DayOfWeek.THURSDAY to "木", DayOfWeek.FRIDAY to "金", DayOfWeek.SATURDAY to "土", DayOfWeek.SUNDAY to "日",
)
private val hm = DateTimeFormatter.ofPattern("H:mm")

/** 12/18(金) */
fun shortDate(d: LocalDate): String = "${d.monthValue}/${d.dayOfMonth}(${dayNames[d.dayOfWeek]})"

fun timeText(dt: LocalDateTime): String = dt.format(hm)

/** 一覧に出す日付の文字。今日・明日は言葉で。 */
fun dueText(task: Task, today: LocalDate = LocalDate.now()): String {
    val d = task.dueDate ?: return ""
    val day = when (d) {
        today -> "今日"
        today.plusDays(1) -> "明日"
        else -> shortDate(d)
    }
    val start = task.startDateTime ?: return day
    val end = task.endDateTime
    return if (end != null && end.toLocalDate() == start.toLocalDate()) "$day ${timeText(start)}–${timeText(end)}"
    else "$day ${timeText(start)}"
}

/** 2026.12.11 FRI */
fun headerDate(d: LocalDate): String =
    "${d.monthValue}月${d.dayOfMonth}日 " + d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.JAPAN)

/** 今週末(土曜)。土日なら今日。 */
fun weekend(today: LocalDate): LocalDate = when (today.dayOfWeek) {
    DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> today
    else -> today.plusDays((DayOfWeek.SATURDAY.value - today.dayOfWeek.value).toLong())
}
