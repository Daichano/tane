package com.daichano.tane.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daichano.tane.BuildConfig
import com.daichano.tane.calendar.CalendarWriter
import com.daichano.tane.calendar.DeviceCalendar
import com.daichano.tane.core.AppLog
import com.daichano.tane.core.CrashReporter
import com.daichano.tane.core.Settings
import com.daichano.tane.data.Target
import com.daichano.tane.data.TaskRepo
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onLog: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NotionSettings()
        HorizontalDivider(color = Tn.line)
        CalendarSettings()
        HorizontalDivider(color = Tn.line)
        GitHubSettings()
        HorizontalDivider(color = Tn.line)
        Text("ログ", style = MaterialTheme.typography.titleMedium)
        SecondaryButton("ログを見る", onLog)
        Note("tane ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA})")
    }
}

@Composable
private fun NotionSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(Settings.notionToken(context)) }
    var db by remember { mutableStateOf(Settings.database(context)) }
    var result by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    Text("Notion", style = MaterialTheme.typography.titleMedium)
    Note("notion.so/profile/integrations で内部インテグレーションを作り、「タスク」データベースにだけ共有してから、トークンを入れてください。")
    OutlinedTextField(
        value = token,
        onValueChange = { token = it; result = null },
        label = { Text("Notion トークン") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = db,
        onValueChange = { db = it; result = null },
        label = { Text("データベース(URL か ID)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton(if (testing) "確認中…" else "保存して接続テスト", enabled = !testing, onClick = {
            Settings.saveNotionToken(context, token)
            if (db.trim() != Settings.database(context)) Settings.saveDatabase(context, db)
            testing = true
            scope.launch {
                val r = TaskRepo.testConnection()
                testing = false
                result = r.fold(
                    { "つながりました(${it} 件)" },
                    { "つながりません: ${it.message}" },
                )
                AppLog.i("Settings", "notion test: $result")
                if (r.isSuccess) TaskRepo.syncInBackground()
            }
        })
    }
    result?.let { Note(it, if (it.startsWith("つながりました")) Tn.accent else Tn.overdue) }
}

@Composable
private fun CalendarSettings() {
    val context = LocalContext.current
    var calendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var granted by remember { mutableStateOf(hasCalendarPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res.values.all { it }
    }
    LaunchedEffect(granted) {
        if (granted) calendars = runCatching { CalendarWriter.writableCalendars(context) }
            .onFailure { AppLog.w("Settings", "calendar list failed", it) }
            .getOrDefault(emptyList())
    }

    Text("カレンダー", style = MaterialTheme.typography.titleMedium)
    Note("受け箱の「カレンダーに追加」で書き込む先を、書き込み先ごとに選びます。端末に同期している Google アカウントのカレンダーが出ます。")
    if (!granted) {
        SecondaryButton("カレンダーへのアクセスを許可", {
            launcher.launch(arrayOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR))
        })
        return
    }
    if (calendars.isEmpty()) {
        Note("書き込めるカレンダーが見つかりません。Google カレンダーアプリで同期を確認してください。", Tn.overdue)
        return
    }
    Target.all.forEach { target -> CalendarPicker(target, calendars) }
}

@Composable
private fun CalendarPicker(target: String, calendars: List<DeviceCalendar>) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(Settings.calendarFor(context, target)) }
    var open by remember { mutableStateOf(false) }
    val current = calendars.firstOrNull { it.id == selected }
    Column {
        Note(target)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { open = true }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                current?.let { "${it.name}(${it.account})" } ?: "未設定(タップして選ぶ)",
                style = MaterialTheme.typography.bodyLarge,
                color = if (current == null) Tn.overdue else Tn.text,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            calendars.forEach { cal ->
                DropdownMenuItem(
                    text = { Text("${cal.name}\n${cal.account}") },
                    onClick = {
                        Settings.saveCalendarFor(context, target, cal.id)
                        selected = cal.id
                        open = false
                        AppLog.i("Settings", "calendar for $target = ${cal.id}")
                    },
                )
            }
        }
    }
}

@Composable
private fun GitHubSettings() {
    val context = LocalContext.current
    var token by remember { mutableStateOf(Settings.githubToken(context)) }
    var saved by remember { mutableStateOf(false) }
    Text("クラッシュの自動報告", style = MaterialTheme.typography.titleMedium)
    Note("GitHub の Fine-grained token を入れます。対象は tane だけ、権限は Issues の読み書きのみにしてください。")
    OutlinedTextField(
        value = token,
        onValueChange = { token = it; saved = false },
        label = { Text("GitHub トークン") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
    SecondaryButton("保存", {
        Settings.saveGithubToken(context, token)
        saved = true
        AppLog.i("Settings", "github token saved (${if (token.isBlank()) "empty" else "set"})")
    })
    if (saved) Note("保存しました。")
}

@Composable
fun LogScreen() {
    val context = LocalContext.current
    val revision by AppLog.revision.collectAsState()
    val lines = remember(revision) { AppLog.snapshot() }
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) listState.scrollToItem(lines.size - 1) }

    Column(Modifier.fillMaxSize()) {
        PrimaryButton("ログを共有", onClick = {
            val text = CrashReporter.deviceInfo() + "\n" + AppLog.asText()
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "tane log ${BuildConfig.VERSION_NAME}")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(send, "ログを共有"))
        })
        Gap(12)
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(lines) { line ->
                Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp, color = Tn.sub)
            }
        }
    }
}
