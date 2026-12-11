package com.daichano.tane.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Notion の「タスク」データベースの1行。 */
data class Task(
    val id: String,          // Notion のページ ID。未送信の間は "local-..."
    val name: String,
    val state: String,       // State.*
    val kind: String,        // Kind.*
    val start: String?,      // "2026-12-11" か "2026-12-18T19:00:00.000+09:00"
    val end: String?,
    val source: String,      // 手入力 / Claude / fumi
    val target: String?,     // 書き込み先(予定のみ)
    val originId: String,    // 下書きの元(メールIDなど)
    val eventId: String,     // カレンダーに書いた予定の ID
    val memo: String,
    val editedAt: String,
) {
    val isLocal: Boolean get() = id.startsWith("local-")
    val isEvent: Boolean get() = kind == Kind.EVENT
    val isTimed: Boolean get() = start?.contains('T') == true

    /** 期日(日付だけ)。端末のタイムゾーンで見る。 */
    val dueDate: LocalDate? get() = parseDate(start)

    val startDateTime: LocalDateTime? get() = parseDateTime(start)
    val endDateTime: LocalDateTime? get() = parseDateTime(end)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("state", state).put("kind", kind)
        .put("start", start ?: JSONObject.NULL).put("end", end ?: JSONObject.NULL)
        .put("source", source).put("target", target ?: JSONObject.NULL)
        .put("originId", originId).put("eventId", eventId).put("memo", memo)
        .put("editedAt", editedAt)

    companion object {
        fun fromJson(o: JSONObject): Task = Task(
            id = o.getString("id"),
            name = o.optString("name"),
            state = o.optString("state", State.TODO),
            kind = o.optString("kind", Kind.TASK),
            start = o.optStringOrNull("start"),
            end = o.optStringOrNull("end"),
            source = o.optString("source", Source.MANUAL),
            target = o.optStringOrNull("target"),
            originId = o.optString("originId"),
            eventId = o.optString("eventId"),
            memo = o.optString("memo"),
            editedAt = o.optString("editedAt"),
        )

        private val zone: ZoneId get() = ZoneId.systemDefault()

        fun parseDate(s: String?): LocalDate? {
            if (s.isNullOrBlank()) return null
            return try {
                if (s.contains('T')) OffsetDateTime.parse(s).atZoneSameInstant(zone).toLocalDate()
                else LocalDate.parse(s.take(10))
            } catch (_: Throwable) {
                null
            }
        }

        fun parseDateTime(s: String?): LocalDateTime? {
            if (s.isNullOrBlank() || !s.contains('T')) return null
            return try {
                OffsetDateTime.parse(s).atZoneSameInstant(zone).toLocalDateTime()
            } catch (_: Throwable) {
                null
            }
        }

        /** Notion に送る日時の文字列(端末のタイムゾーンのオフセット付き)。 */
        fun formatDateTime(dt: LocalDateTime): String =
            dt.atZone(zone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }
}

object State {
    const val PENDING = "承認待ち"
    const val TODO = "やる"
    const val DONE = "完了"
    const val REJECTED = "却下"
}

object Kind {
    const val TASK = "タスク"
    const val EVENT = "予定"
}

object Source {
    const val MANUAL = "手入力"
}

object Target {
    const val MINE = "自分"
    const val SHARED = "ふたり"
    const val MAIL = "メールから"
    val all = listOf(MINE, SHARED, MAIL)
}

internal fun JSONObject.optStringOrNull(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }
