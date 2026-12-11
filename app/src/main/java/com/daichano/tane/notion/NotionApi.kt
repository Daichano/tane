package com.daichano.tane.notion

import com.daichano.tane.core.AppLog
import com.daichano.tane.data.Kind
import com.daichano.tane.data.Source
import com.daichano.tane.data.State
import com.daichano.tane.data.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

class NotionException(val code: Int, message: String) : Exception(message)

/**
 * Notion API(REST)を直接呼ぶ。内部インテグレーションのトークンを使う。無料。
 * API バージョン 2025-09-03(データベースの中の「データソース」に対して読み書きする)。
 */
object NotionApi {
    private const val TAG = "Notion"
    private const val BASE = "https://api.notion.com/v1"
    private const val VERSION = "2025-09-03"

    // プロパティ名(Notion の「タスク」データベースと同じ)
    const val P_NAME = "名前"
    const val P_STATE = "状態"
    const val P_KIND = "種類"
    const val P_DUE = "期日"
    const val P_SOURCE = "出どころ"
    const val P_TARGET = "書き込み先"
    const val P_ORIGIN = "元ID"
    const val P_EVENT = "予定ID"
    const val P_MEMO = "メモ"

    /** URL や ID の文字列から 32 桁の ID を取り出す。 */
    fun extractId(text: String): String? {
        val m = Regex("[0-9a-fA-F]{8}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{12}")
            .findAll(text).lastOrNull() ?: return null
        return m.value.replace("-", "").lowercase()
    }

    /** データベースの最初のデータソース ID を引く。 */
    suspend fun resolveDataSource(token: String, database: String): String {
        val db = extractId(database) ?: throw NotionException(0, "データベースの ID が読めません")
        val res = call(token, "GET", "/databases/$db", null)
        val sources = res.optJSONArray("data_sources") ?: JSONArray()
        if (sources.length() == 0) throw NotionException(0, "データソースが見つかりません")
        return sources.getJSONObject(0).getString("id")
    }

    /** 承認待ち・やる、と今日以降に更新した完了を読む。 */
    suspend fun queryActive(token: String, dataSource: String, today: LocalDate): List<Task> {
        val filter = JSONObject().put(
            "or", JSONArray()
                .put(selectEquals(P_STATE, State.TODO))
                .put(selectEquals(P_STATE, State.PENDING))
                .put(
                    JSONObject().put(
                        "and", JSONArray()
                            .put(selectEquals(P_STATE, State.DONE))
                            .put(
                                JSONObject().put("timestamp", "last_edited_time")
                                    .put("last_edited_time", JSONObject().put("on_or_after", today.toString()))
                            )
                    )
                )
        )
        val out = mutableListOf<Task>()
        var cursor: String? = null
        do {
            val body = JSONObject().put("filter", filter).put("page_size", 100)
            if (cursor != null) body.put("start_cursor", cursor)
            val res = call(token, "POST", "/data_sources/$dataSource/query", body)
            val results = res.optJSONArray("results") ?: JSONArray()
            for (i in 0 until results.length()) {
                parsePage(results.getJSONObject(i))?.let { out += it }
            }
            cursor = if (res.optBoolean("has_more")) res.optString("next_cursor").takeIf { it.isNotEmpty() } else null
        } while (cursor != null)
        AppLog.i(TAG, "query: ${out.size} rows")
        return out
    }

    suspend fun createPage(token: String, dataSource: String, props: JSONObject): Task {
        val body = JSONObject()
            .put("parent", JSONObject().put("type", "data_source_id").put("data_source_id", dataSource))
            .put("properties", props)
        val res = call(token, "POST", "/pages", body)
        return parsePage(res) ?: throw NotionException(0, "作ったページが読めません")
    }

    suspend fun updatePage(token: String, pageId: String, props: JSONObject) {
        call(token, "PATCH", "/pages/$pageId", JSONObject().put("properties", props))
    }

    // --- プロパティを作る ---

    fun titleProp(text: String) = JSONObject().put("title", richArray(text))
    fun textProp(text: String) = JSONObject().put("rich_text", richArray(text))
    fun selectProp(name: String?) =
        JSONObject().put("select", if (name.isNullOrEmpty()) JSONObject.NULL else JSONObject().put("name", name))

    fun dateProp(start: String?, end: String?): JSONObject =
        if (start.isNullOrEmpty()) JSONObject().put("date", JSONObject.NULL)
        else JSONObject().put("date", JSONObject().put("start", start).put("end", end ?: JSONObject.NULL))

    private fun richArray(text: String): JSONArray =
        if (text.isEmpty()) JSONArray()
        else JSONArray().put(JSONObject().put("text", JSONObject().put("content", text.take(2000))))

    private fun selectEquals(prop: String, value: String) =
        JSONObject().put("property", prop).put("select", JSONObject().put("equals", value))

    // --- 読む ---

    private fun parsePage(page: JSONObject): Task? {
        if (page.optBoolean("in_trash") || page.optBoolean("archived")) return null
        val p = page.optJSONObject("properties") ?: return null
        val date = p.optJSONObject(P_DUE)?.optJSONObject("date")
        return Task(
            id = page.getString("id"),
            name = plain(p.optJSONObject(P_NAME), "title"),
            state = selectName(p.optJSONObject(P_STATE)) ?: State.TODO,
            kind = selectName(p.optJSONObject(P_KIND)) ?: Kind.TASK,
            start = date?.optString("start")?.takeIf { it.isNotEmpty() && it != "null" },
            end = date?.optString("end")?.takeIf { it.isNotEmpty() && it != "null" },
            source = selectName(p.optJSONObject(P_SOURCE)) ?: Source.MANUAL,
            target = selectName(p.optJSONObject(P_TARGET)),
            originId = plain(p.optJSONObject(P_ORIGIN), "rich_text"),
            eventId = plain(p.optJSONObject(P_EVENT), "rich_text"),
            memo = plain(p.optJSONObject(P_MEMO), "rich_text"),
            editedAt = page.optString("last_edited_time"),
        )
    }

    private fun selectName(prop: JSONObject?): String? =
        prop?.optJSONObject("select")?.optString("name")?.takeIf { it.isNotEmpty() }

    private fun plain(prop: JSONObject?, key: String): String {
        val arr = prop?.optJSONArray(key) ?: return ""
        return buildString {
            for (i in 0 until arr.length()) append(arr.getJSONObject(i).optString("plain_text"))
        }
    }

    // --- 通信 ---

    private suspend fun call(token: String, method: String, path: String, body: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            if (token.isBlank()) throw NotionException(401, "Notion のトークンが未設定です")
            val conn = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
                // Android の実装は PATCH を受け付ける。念のため、拒否されたらフィールドを書き換える。
                setMethod(this, method)
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Notion-Version", VERSION)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (body != null) doOutput = true
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
                    AppLog.w(TAG, "$method $path -> HTTP $code $msg")
                    throw NotionException(code, friendly(code, msg))
                }
                JSONObject(text)
            } finally {
                conn.disconnect()
            }
        }

    private fun friendly(code: Int, msg: String): String = when (code) {
        401 -> "Notion のトークンが正しくありません"
        403 -> "このデータベースにインテグレーションが共有されていません"
        404 -> "データベースが見つかりません(インテグレーションの共有を確認してください)"
        429 -> "Notion が混んでいます。少し待ってください"
        else -> "Notion エラー($code) $msg".trim()
    }

    private fun setMethod(conn: HttpURLConnection, method: String) {
        try {
            conn.requestMethod = method
        } catch (_: java.net.ProtocolException) {
            // PATCH は requestMethod に入らないため、フィールドを直接書き換える
            val field = HttpURLConnection::class.java.getDeclaredField("method")
            field.isAccessible = true
            field.set(conn, method)
            // 実体(OkHttp ベースの実装)側にも同名フィールドがある場合に合わせる
            var cls: Class<*>? = conn.javaClass
            while (cls != null && cls != HttpURLConnection::class.java) {
                runCatching {
                    val f = cls!!.getDeclaredField("method")
                    f.isAccessible = true
                    f.set(conn, method)
                }
                cls = cls.superclass
            }
        }
    }
}
