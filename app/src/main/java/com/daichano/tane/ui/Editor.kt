package com.daichano.tane.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.daichano.tane.data.Kind
import com.daichano.tane.data.Target
import com.daichano.tane.data.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** 入力欄の中身。 */
data class TaskInput(
    val name: String,
    val kind: String,
    val start: String?,
    val end: String?,
    val memo: String,
    val target: String?,
)

/**
 * 追加・編集のシート。
 * @param initial 編集するタスク。null なら新規
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initial: Task?,
    title: String,
    submitLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (TaskInput) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var kind by remember { mutableStateOf(initial?.kind ?: Kind.TASK) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var memo by remember { mutableStateOf(initial?.memo ?: "") }
    var date by remember { mutableStateOf(if (initial == null) today else initial.dueDate) }
    var startTime by remember { mutableStateOf(initial?.startDateTime?.toLocalTime()) }
    var endTime by remember { mutableStateOf(initial?.endDateTime?.toLocalTime()) }
    // 「ふたり」は既定にしない
    var target by remember { mutableStateOf(initial?.target?.takeIf { it != Target.SHARED } ?: Target.MINE) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf<String?>(null) } // "start" / "end"

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (initial == null) runCatching { focus.requestFocus() } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Tn.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)

            // タスク / 予定
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Tn.bg, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(Kind.TASK, Kind.EVENT).forEach { k ->
                    ChoiceChip(k, kind == k, {
                        kind = k
                        if (k == Kind.EVENT && date == null) date = today
                    }, Modifier.weight(1f))
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("名前") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Note(if (kind == Kind.EVENT) "日にち" else "期日")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (kind == Kind.TASK) ChoiceChip("なし", date == null, { date = null })
                    ChoiceChip("今日", date == today, { date = today })
                    ChoiceChip("明日", date == today.plusDays(1), { date = today.plusDays(1) })
                    val we = weekend(today)
                    if (we != today) ChoiceChip("週末", date == we, { date = we })
                    val custom = date != null && date != today && date != today.plusDays(1) && date != we
                    ChoiceChip(if (custom) shortDate(date!!) else "日付を選ぶ", custom, { pickDate = true })
                }
            }

            if (kind == Kind.EVENT) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Note("時刻")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("終日", startTime == null, { startTime = null; endTime = null })
                        ChoiceChip(startTime?.let { "開始 ${it.hour}:%02d".format(it.minute) } ?: "開始を選ぶ", startTime != null, { pickTime = "start" })
                        if (startTime != null) {
                            ChoiceChip(endTime?.let { "終了 ${it.hour}:%02d".format(it.minute) } ?: "終了(1時間)", endTime != null, { pickTime = "end" })
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Note("書き込み先")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Target.all.forEach { t -> ChoiceChip(t, target == t, { target = t }, Modifier.weight(1f)) }
                    }
                    if (target == Target.SHARED) Note("「ふたり」は彼女にも見えるカレンダーです", Tn.badge)
                }
            }

            OutlinedTextField(
                value = memo,
                onValueChange = { memo = it },
                label = { Text("メモ(任意)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            )

            PrimaryButton(submitLabel, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                val d = date
                val (s, e) = when {
                    d == null -> null to null
                    kind == Kind.EVENT && startTime != null -> {
                        val st = d.atTime(startTime!!)
                        val et = endTime?.let { d.atTime(it) }?.takeIf { it.isAfter(st) }
                        Task.formatDateTime(st) to et?.let { Task.formatDateTime(it) }
                    }
                    else -> d.toString() to null
                }
                onSubmit(TaskInput(name.trim(), kind, s, e, memo.trim(), if (kind == Kind.EVENT) target else null))
            })
            if (initial == null) Note("オフラインでも追加できます。つながったら Notion に送ります")
            Gap(16)
        }
    }

    if (pickDate) {
        val init = (date ?: today).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = init)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("やめる") } },
        ) { DatePicker(state = state) }
    }

    pickTime?.let { which ->
        val base = (if (which == "start") startTime else endTime ?: startTime?.plusHours(1)) ?: LocalTime.of(9, 0)
        val state = rememberTimePickerState(initialHour = base.hour, initialMinute = base.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = null },
            title = { Text(if (which == "start") "開始" else "終了") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(state.hour, state.minute)
                    if (which == "start") startTime = t else endTime = t
                    pickTime = null
                }) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { pickTime = null }) { Text("やめる") } },
        )
    }
}
