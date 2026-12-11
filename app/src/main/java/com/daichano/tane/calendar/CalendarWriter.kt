package com.daichano.tane.calendar

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import com.daichano.tane.core.AppLog
import com.daichano.tane.data.Task
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

data class DeviceCalendar(val id: Long, val name: String, val account: String, val color: Int)

/**
 * 端末に同期済みのカレンダー(Google アカウントなど)へ CalendarContract で書く。
 * OAuth もサーバーも使わない。削除・招待はしない。
 */
object CalendarWriter {
    private const val TAG = "Calendar"
    private const val MARK = "tane:"

    /** 書き込めるカレンダーの一覧。 */
    fun writableCalendars(context: Context): List<DeviceCalendar> {
        val out = mutableListOf<DeviceCalendar>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1"
        val args = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
        context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, selection, args, null)?.use { c ->
            while (c.moveToNext()) {
                out += DeviceCalendar(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3))
            }
        }
        return out
    }

    /** 同じタスクから作った予定がもうあれば、その ID を返す(二重登録の防止)。 */
    private fun findExisting(context: Context, calendarId: Long, taskId: String): Long? {
        val projection = arrayOf(CalendarContract.Events._ID)
        val selection = "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DESCRIPTION} LIKE ? AND ${CalendarContract.Events.DELETED} = 0"
        val args = arrayOf(calendarId.toString(), "%$MARK$taskId%")
        context.contentResolver.query(CalendarContract.Events.CONTENT_URI, projection, selection, args, null)?.use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return null
    }

    /**
     * 予定を書く。成功したら予定の ID を返す。
     * 時刻のない予定は終日、終わりがなければ 1 時間にする。
     */
    fun insert(context: Context, calendarId: Long, task: Task): Result<Long> = runCatching {
        require(task.eventId.isEmpty()) { "この予定はもうカレンダーに入っています" }
        findExisting(context, calendarId, task.id)?.let {
            AppLog.i(TAG, "already exists: $it")
            return@runCatching it
        }
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, task.name)
            val desc = buildString {
                if (task.memo.isNotEmpty()) append(task.memo).append("\n\n")
                append(MARK).append(task.id)
            }
            put(CalendarContract.Events.DESCRIPTION, desc)
            val start = task.startDateTime
            if (start != null) {
                val end = task.endDateTime?.takeIf { it.isAfter(start) } ?: start.plusHours(1)
                put(CalendarContract.Events.DTSTART, millis(start))
                put(CalendarContract.Events.DTEND, millis(end))
                put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
            } else {
                val day = task.dueDate ?: LocalDate.now()
                val endDay = (Task.parseDate(task.end)?.takeIf { !it.isBefore(day) } ?: day).plusDays(1)
                put(CalendarContract.Events.ALL_DAY, 1)
                put(CalendarContract.Events.DTSTART, day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                put(CalendarContract.Events.DTEND, endDay.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            }
        }
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            ?: error("カレンダーに書けませんでした")
        val id = uri.lastPathSegment?.toLongOrNull() ?: error("予定の ID が読めません")
        AppLog.i(TAG, "inserted event $id into calendar $calendarId")
        id
    }.onFailure { AppLog.w(TAG, "insert failed", it) }

    private fun millis(dt: LocalDateTime): Long = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
