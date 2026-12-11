package com.daichano.tane.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.daichano.tane.calendar.CalendarWriter
import com.daichano.tane.core.Settings
import com.daichano.tane.data.TaskRepo

private val calendarPermissions = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

fun hasCalendarPermission(context: Context): Boolean = calendarPermissions.all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/**
 * 「カレンダーに追加」の処理。必要なら許可を求め、選んだ書き込み先のカレンダーへ書く。
 * 戻り値の関数に (タスク ID, 書き込み先) を渡す。
 */
@Composable
fun rememberCalendarAction(onMessage: (String) -> Unit): (String, String) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun write(taskId: String, target: String) {
        val task = TaskRepo.find(taskId) ?: return
        if (task.eventId.isNotEmpty()) {
            onMessage("この予定はもうカレンダーに入っています")
            return
        }
        val calendarId = Settings.calendarFor(context, target)
        if (calendarId < 0) {
            onMessage("設定で「$target」のカレンダーを選んでください")
            return
        }
        CalendarWriter.insert(context, calendarId, task)
            .onSuccess {
                TaskRepo.markWrittenToCalendar(task.id, it, target)
                onMessage("「${task.name}」を $target のカレンダーに入れました")
            }
            .onFailure { onMessage(it.message ?: "カレンダーに書けませんでした") }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val w = waiting
        waiting = null
        if (w != null && result.values.all { it }) write(w.first, w.second)
        else onMessage("カレンダーへのアクセスを許可してください")
    }

    return { taskId, target ->
        if (hasCalendarPermission(context)) write(taskId, target)
        else {
            waiting = taskId to target
            launcher.launch(calendarPermissions)
        }
    }
}
