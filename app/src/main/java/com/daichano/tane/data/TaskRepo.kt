package com.daichano.tane.data

import android.content.Context
import com.daichano.tane.core.AppLog
import com.daichano.tane.core.Settings
import com.daichano.tane.notion.NotionApi
import com.daichano.tane.notion.NotionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

/**
 * タスクの窓口。正本は Notion。
 * - 表示は端末のキャッシュ(filesDir/tasks.json)から出す
 * - 追加・変更はキャッシュにすぐ反映し、送信待ち(filesDir/outbox.json)に積む
 * - 同期で送信待ちを先に送り、全部送れたら Notion から読み直す
 */
object TaskRepo {
    private const val TAG = "TaskRepo"

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val ioLock = Any()

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing

    /** 直近の同期エラー。null なら正常。 */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _outboxCount = MutableStateFlow(0)
    val outboxCount: StateFlow<Int> = _outboxCount

    private val _lastSynced = MutableStateFlow<Long>(0L)
    val lastSynced: StateFlow<Long> = _lastSynced

    private val outbox = mutableListOf<JSONObject>()

    /** 送信済みになった手元の ID → Notion のページ ID。 */
    private val remapped = mutableMapOf<String, String>()

    private fun resolve(id: String): String = synchronized(ioLock) { remapped[id] ?: id }

    private val cacheFile get() = File(app.filesDir, "tasks.json")
    private val outboxFile get() = File(app.filesDir, "outbox.json")

    fun init(context: Context) {
        app = context.applicationContext
        synchronized(ioLock) {
            _tasks.value = readArray(cacheFile).map { Task.fromJson(it) }
            outbox.clear()
            outbox += readArray(outboxFile)
            _outboxCount.value = outbox.size
        }
        AppLog.i(TAG, "cache ${_tasks.value.size} tasks, outbox ${outbox.size}")
    }

    fun syncInBackground() {
        scope.launch { sync() }
    }

    /** 送信待ちを送ってから読み直す。 */
    suspend fun sync() {
        if (!mutex.tryLock()) {
            pendingSync = true
            return
        }
        _syncing.value = true
        var again = false
        try {
            val token = Settings.notionToken(app)
            if (token.isBlank()) {
                _error.value = "設定で Notion のトークンを入れてください"
                return
            }
            val ds = dataSource(token)
            flushOutbox(token, ds)
            val remote = NotionApi.queryActive(token, ds, LocalDate.now())
            synchronized(ioLock) {
                // 読んでいる間に手元で変えた分があれば、上書きせずにもう一度送る
                again = outbox.isNotEmpty()
                if (!again) setTasks(remote)
            }
            _error.value = null
            _lastSynced.value = System.currentTimeMillis()
        } catch (e: NotionException) {
            _error.value = e.message
        } catch (t: Throwable) {
            AppLog.w(TAG, "sync failed", t)
            _error.value = "つながりません。送信待ちは、つながったら送ります"
        } finally {
            _syncing.value = false
            mutex.unlock()
        }
        if ((again || pendingSync) && _error.value == null) {
            pendingSync = false
            sync()
        }
    }

    @Volatile
    private var pendingSync = false

    private suspend fun dataSource(token: String): String {
        Settings.dataSource(app).takeIf { it.isNotEmpty() }?.let { return it }
        val ds = NotionApi.resolveDataSource(token, Settings.database(app))
        Settings.saveDataSource(app, ds)
        AppLog.i(TAG, "data source $ds")
        return ds
    }

    /** 設定画面の「接続テスト」用。読めた件数を返す。 */
    suspend fun testConnection(): Result<Int> = runCatching {
        val token = Settings.notionToken(app)
        val ds = NotionApi.resolveDataSource(token, Settings.database(app))
        Settings.saveDataSource(app, ds)
        NotionApi.queryActive(token, ds, LocalDate.now()).size
    }

    private suspend fun flushOutbox(token: String, ds: String) {
        while (true) {
            val op = synchronized(ioLock) { outbox.firstOrNull() } ?: return
            when (op.getString("op")) {
                "create" -> {
                    val localId = op.getString("id")
                    val created = NotionApi.createPage(token, ds, op.getJSONObject("props"))
                    AppLog.i(TAG, "created ${created.id}")
                    synchronized(ioLock) {
                        outbox.removeAt(0)
                        remapped[localId] = created.id
                        // 後ろの操作と手元の行の ID を本物に置き換える
                        outbox.forEach { if (it.optString("id") == localId) it.put("id", created.id) }
                        setTasks(_tasks.value.map { if (it.id == localId) it.copy(id = created.id) else it })
                        saveOutbox()
                    }
                }
                "update" -> {
                    NotionApi.updatePage(token, op.getString("id"), op.getJSONObject("props"))
                    synchronized(ioLock) {
                        outbox.removeAt(0)
                        saveOutbox()
                    }
                }
                else -> synchronized(ioLock) {
                    outbox.removeAt(0)
                    saveOutbox()
                }
            }
        }
    }

    // --- 手元の操作 ---

    fun add(name: String, kind: String, start: String?, end: String?, memo: String, target: String?): Task {
        val task = Task(
            id = "local-" + UUID.randomUUID(),
            name = name.trim(),
            state = State.TODO,
            kind = kind,
            start = start,
            end = end,
            source = Source.MANUAL,
            target = if (kind == Kind.EVENT) target else null,
            originId = "",
            eventId = "",
            memo = memo.trim(),
            editedAt = OffsetDateTime.now().toString(),
        )
        val props = JSONObject()
            .put(NotionApi.P_NAME, NotionApi.titleProp(task.name))
            .put(NotionApi.P_STATE, NotionApi.selectProp(task.state))
            .put(NotionApi.P_KIND, NotionApi.selectProp(task.kind))
            .put(NotionApi.P_SOURCE, NotionApi.selectProp(task.source))
            .put(NotionApi.P_DUE, NotionApi.dateProp(task.start, task.end))
        if (task.memo.isNotEmpty()) props.put(NotionApi.P_MEMO, NotionApi.textProp(task.memo))
        if (task.target != null) props.put(NotionApi.P_TARGET, NotionApi.selectProp(task.target))
        synchronized(ioLock) {
            setTasks(_tasks.value + task)
            enqueue(JSONObject().put("op", "create").put("id", task.id).put("props", props))
        }
        AppLog.i(TAG, "add ${task.kind}")
        syncInBackground()
        return task
    }

    fun setState(id: String, state: String) {
        update(id, JSONObject().put(NotionApi.P_STATE, NotionApi.selectProp(state))) { it.copy(state = state) }
    }

    /** 受け箱の「直す」や、一覧からの編集。 */
    fun edit(id: String, name: String, kind: String, start: String?, end: String?, memo: String, target: String?) {
        val props = JSONObject()
            .put(NotionApi.P_NAME, NotionApi.titleProp(name.trim()))
            .put(NotionApi.P_KIND, NotionApi.selectProp(kind))
            .put(NotionApi.P_DUE, NotionApi.dateProp(start, end))
            .put(NotionApi.P_MEMO, NotionApi.textProp(memo.trim()))
            .put(NotionApi.P_TARGET, NotionApi.selectProp(if (kind == Kind.EVENT) target else null))
        update(id, props) {
            it.copy(
                name = name.trim(), kind = kind, start = start, end = end, memo = memo.trim(),
                target = if (kind == Kind.EVENT) target else null,
            )
        }
    }

    /** カレンダーに書いたあと。予定 ID を残し、受け箱・一覧からは片付ける。 */
    fun markWrittenToCalendar(id: String, eventId: Long, target: String) {
        val props = JSONObject()
            .put(NotionApi.P_EVENT, NotionApi.textProp(eventId.toString()))
            .put(NotionApi.P_TARGET, NotionApi.selectProp(target))
            .put(NotionApi.P_STATE, NotionApi.selectProp(State.DONE))
        update(id, props) { it.copy(eventId = eventId.toString(), target = target, state = State.DONE) }
    }

    private fun update(taskId: String, props: JSONObject, change: (Task) -> Task) {
        val id = resolve(taskId)
        synchronized(ioLock) {
            setTasks(_tasks.value.map { if (it.id == id) change(it).copy(editedAt = OffsetDateTime.now().toString()) else it })
            enqueue(JSONObject().put("op", "update").put("id", id).put("props", props))
        }
        syncInBackground()
    }

    fun find(id: String): Task? = resolve(id).let { real -> _tasks.value.firstOrNull { it.id == real } }

    // --- 保存 ---

    private fun enqueue(op: JSONObject) {
        outbox += op
        saveOutbox()
    }

    private fun saveOutbox() {
        writeArray(outboxFile, outbox)
        _outboxCount.value = outbox.size
    }

    private fun setTasks(list: List<Task>) {
        _tasks.value = list
        writeArray(cacheFile, list.map { it.toJson() })
    }

    private fun readArray(file: File): List<JSONObject> = try {
        if (!file.exists()) emptyList()
        else JSONArray(file.readText()).let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }
    } catch (t: Throwable) {
        AppLog.w(TAG, "read ${file.name} failed", t)
        emptyList()
    }

    private fun writeArray(file: File, list: List<JSONObject>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}
