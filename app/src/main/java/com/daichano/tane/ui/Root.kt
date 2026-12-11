package com.daichano.tane.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.daichano.tane.core.AppLog
import com.daichano.tane.core.CrashReport
import com.daichano.tane.core.CrashReporter
import com.daichano.tane.core.GitHubIssues
import com.daichano.tane.core.Settings
import com.daichano.tane.data.Kind
import com.daichano.tane.data.State
import com.daichano.tane.data.Task
import com.daichano.tane.data.TaskRepo
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class Tab(val label: String) { Today("今日"), Inbox("受け箱"), All("すべて") }
private enum class Page { Main, Settings, Log }

/** 開いているシート。 */
private sealed interface Sheet {
    data object Add : Sheet
    data class Edit(val taskId: String, val fromInbox: Boolean) : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaneRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val tasks by TaskRepo.tasks.collectAsState()
    val syncing by TaskRepo.syncing.collectAsState()
    val error by TaskRepo.error.collectAsState()
    val outbox by TaskRepo.outboxCount.collectAsState()

    var tab by remember { mutableStateOf(Tab.Today) }
    var page by remember { mutableStateOf(Page.Main) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var pending by remember { mutableStateOf<List<CrashReport>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }

    fun toast(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    fun withUndo(text: String, undo: () -> Unit) {
        scope.launch {
            val r = snackbar.showSnackbar(text, actionLabel = "元に戻す", withDismissAction = false)
            if (r == SnackbarResult.ActionPerformed) undo()
        }
    }

    val addToCalendar = rememberCalendarAction(::toast)

    LaunchedEffect(Unit) {
        pending = CrashReporter.pending(context)
        if (pending.isNotEmpty()) AppLog.w("Root", "pending crash reports: ${pending.size}")
        if (Settings.notionToken(context).isBlank()) page = Page.Settings
    }
    // 開いたとき・戻ってきたときに読み直す
    LifecycleResumeEffect(Unit) {
        TaskRepo.syncInBackground()
        onPauseOrDispose { }
    }

    BackHandler(enabled = page != Page.Main || tab != Tab.Today) {
        when (page) {
            Page.Log -> page = Page.Settings
            Page.Settings -> page = Page.Main
            Page.Main -> tab = Tab.Today
        }
    }

    val onToggle: (Task) -> Unit = { t ->
        if (t.state == State.DONE) {
            TaskRepo.setState(t.id, State.TODO)
        } else {
            TaskRepo.setState(t.id, State.DONE)
            withUndo("「${t.name}」を完了にしました") { TaskRepo.setState(t.id, State.TODO) }
        }
    }
    val onOpen: (Task) -> Unit = { t -> sheet = Sheet.Edit(t.id, fromInbox = false) }
    val inboxCount = tasks.count { it.state == State.PENDING }

    Scaffold(
        containerColor = Tn.bg,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (page == Page.Main && tab != Tab.Inbox) {
                FloatingActionButton(
                    onClick = { sheet = Sheet.Add },
                    containerColor = Tn.accent,
                    contentColor = Tn.onAccent,
                    shape = RoundedCornerShape(18.dp),
                ) { Icon(Icons.Filled.Add, contentDescription = "追加") }
            }
        },
        bottomBar = {
            if (page == Page.Main) {
                NavigationBar(containerColor = Tn.nav, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = {
                                val icon = when (t) {
                                    Tab.Today -> Icons.Outlined.CheckCircle
                                    Tab.Inbox -> Icons.Outlined.Email
                                    Tab.All -> Icons.AutoMirrored.Outlined.List
                                }
                                if (t == Tab.Inbox && inboxCount > 0) {
                                    BadgedBox(badge = { Badge(containerColor = Tn.badge, contentColor = Tn.bg) { Text("$inboxCount") } }) {
                                        Icon(icon, contentDescription = null)
                                    }
                                } else {
                                    Icon(icon, contentDescription = null)
                                }
                            },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Tn.accent,
                                selectedTextColor = Tn.accent,
                                indicatorColor = Tn.selected,
                                unselectedIconColor = Tn.muted,
                                unselectedTextColor = Tn.muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
        ) {
            Header(
                page = page,
                tab = tab,
                todayLeft = tasks.count { it.state == State.TODO && it.dueDate?.isAfter(LocalDate.now()) == false },
                onSettings = { page = Page.Settings },
                onBack = { page = if (page == Page.Log) Page.Settings else Page.Main },
            )
            if (page == Page.Main) StatusLine(syncing, error, outbox)
            when (page) {
                Page.Settings -> SettingsScreen(onLog = { page = Page.Log })
                Page.Log -> LogScreen()
                Page.Main -> PullToRefreshBox(
                    isRefreshing = syncing,
                    onRefresh = { TaskRepo.syncInBackground() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (tab) {
                        Tab.Today -> TodayScreen(tasks, onToggle, onOpen)
                        Tab.All -> AllScreen(tasks, onToggle, onOpen)
                        Tab.Inbox -> InboxScreen(
                            tasks = tasks,
                            onAccept = { t ->
                                TaskRepo.setState(t.id, State.TODO)
                                withUndo("「${t.name}」をやることに追加しました") { TaskRepo.setState(t.id, State.PENDING) }
                            },
                            onReject = { t ->
                                TaskRepo.setState(t.id, State.REJECTED)
                                withUndo("「${t.name}」を却下しました") { TaskRepo.setState(t.id, State.PENDING) }
                            },
                            onEdit = { t -> sheet = Sheet.Edit(t.id, fromInbox = true) },
                            onAddToCalendar = { t, target -> addToCalendar(t.id, target) },
                        )
                    }
                }
            }
        }
    }

    when (val s = sheet) {
        Sheet.Add -> TaskEditorSheet(
            initial = null,
            title = "追加",
            submitLabel = "追加",
            onDismiss = { sheet = null },
            onSubmit = { input ->
                sheet = null
                val task = TaskRepo.add(input.name, input.kind, input.start, input.end, input.memo, input.target)
                if (input.kind == Kind.EVENT && input.target != null) addToCalendar(task.id, input.target)
                else toast("「${task.name}」を追加しました")
            },
        )
        is Sheet.Edit -> {
            val task = TaskRepo.find(s.taskId)
            if (task == null) {
                LaunchedEffect(s) { sheet = null }
            } else {
                TaskEditorSheet(
                    initial = task,
                    title = if (s.fromInbox) "直す" else "編集",
                    submitLabel = "保存",
                    onDismiss = { sheet = null },
                    onSubmit = { input ->
                        sheet = null
                        TaskRepo.edit(task.id, input.name, input.kind, input.start, input.end, input.memo, input.target)
                        toast("保存しました")
                    },
                )
            }
        }
        null -> {}
    }

    if (pending.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("前回クラッシュしました") },
            text = { Text("${pending.size}件の記録があります。GitHub に Issue として報告しますか?") },
            confirmButton = {
                TextButton(onClick = {
                    val token = Settings.githubToken(context)
                    if (token.isBlank()) {
                        message = "先に設定画面で GitHub トークンを入れてください。記録は残してあります。"
                        pending = emptyList()
                        page = Page.Settings
                        return@TextButton
                    }
                    val reports = pending
                    pending = emptyList()
                    scope.launch {
                        val results = reports.map { r ->
                            GitHubIssues.create(
                                token = token,
                                title = r.title,
                                body = CrashReporter.deviceInfo() + "\n" + r.body,
                                labels = listOf("crash"),
                            )
                        }
                        if (results.all { it.isSuccess }) {
                            CrashReporter.markHandled(context, reports)
                            message = "報告しました:\n" + results.joinToString("\n") { it.getOrNull().orEmpty() }
                        } else {
                            message = "報告に失敗しました。ログ画面を確認してください。"
                        }
                    }
                }) { Text("報告する") }
            },
            dismissButton = {
                TextButton(onClick = {
                    CrashReporter.markHandled(context, pending)
                    pending = emptyList()
                }) { Text("破棄") }
            },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun Header(page: Page, tab: Tab, todayLeft: Int, onSettings: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (page != Page.Main) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
            }
            Column(Modifier.weight(1f)) {
                if (page == Page.Main && tab == Tab.Today) {
                    Text(headerDate(LocalDate.now()), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = Tn.muted)
                }
                Text(
                    when (page) {
                        Page.Settings -> "設定"
                        Page.Log -> "ログ"
                        Page.Main -> tab.label
                    },
                    style = MaterialTheme.typography.displaySmall,
                )
            }
            if (page == Page.Main) {
                if (tab == Tab.Today) Text("残り $todayLeft 件", style = MaterialTheme.typography.bodyMedium, color = Tn.muted)
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "設定", tint = Tn.muted) }
            }
        }
    }
}

/** 同期の状態。問題があるときだけ出す。 */
@Composable
private fun StatusLine(syncing: Boolean, error: String?, outbox: Int) {
    val text = when {
        error != null -> error
        outbox > 0 && !syncing -> "送信待ち $outbox 件"
        else -> null
    } ?: return
    Note(text, if (error != null) Tn.overdue else Tn.muted)
}
