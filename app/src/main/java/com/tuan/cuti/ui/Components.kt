@file:OptIn(ExperimentalMaterial3Api::class)

package com.tuan.cuti.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tuan.cuti.data.Repository
import com.tuan.cuti.data.Status
import com.tuan.cuti.data.Submission
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ------------------------------------------------------------------ tema

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5FAD),
    secondary = Color(0xFF3F6E5A),
    tertiary = Color(0xFF8A5A00),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFA6C8FF),
    secondary = Color(0xFFA5D0BA),
    tertiary = Color(0xFFFFB951),
)

@Composable
fun CutiTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}

// ------------------------------------------------------------------ format

val ID: Locale = Locale("id", "ID")
private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", ID)
private val shortFmt = DateTimeFormatter.ofPattern("d MMM yyyy", ID)
private val dtFmt = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", ID)

fun fmt(d: LocalDate): String = d.format(dateFmt)
fun fmtShort(d: LocalDate): String = d.format(shortFmt)
fun fmtRange(a: LocalDate, b: LocalDate) = if (a == b) fmt(a) else "${fmtShort(a)} – ${fmtShort(b)}"
fun fmtNum(d: Double) = Repository.fmtNum(d)
fun fmtIso(s: String?): String = try {
    OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).format(dtFmt)
} catch (_: Exception) {
    s.orEmpty()
}

// ------------------------------------------------------------------ komponen

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun StatusBadge(status: Status) {
    val (bg, fg) = when (status) {
        Status.APPROVED -> Color(0xFF2E7D32) to Color.White
        Status.REJECTED -> Color(0xFFC62828) to Color.White
        Status.PENDING -> Color(0xFFF9A825) to Color.Black
        Status.CANCELLED -> Color(0xFF757575) to Color.White
        Status.INVALID -> Color(0xFF6A1B9A) to Color.White
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(
            status.label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun DateField(label: String, value: LocalDate?, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("$label: ${value?.let(::fmt) ?: "pilih tanggal"}")
    }
    if (open) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = (value ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let {
                        onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Batal") } },
        ) { DatePicker(state = st) }
    }
}

@Composable
fun ChoiceChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(o) })
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** Kartu ringkas satu pengajuan (dipakai di banyak layar). */
@Composable
fun SubmissionCard(
    s: Submission,
    showRequester: Boolean = false,
    requesterName: String = "",
    actions: (@Composable () -> Unit)? = null,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (s.kind == com.tuan.cuti.data.Kind.LEAVE) "Cuti ${s.leaveType}" else s.kind.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(s.status)
            }
            if (showRequester) Text("Pengaju: $requesterName", style = MaterialTheme.typography.bodyMedium)
            Text("${fmtRange(s.start, s.end)} · ${fmtNum(s.value)} ${s.kind.unit}", style = MaterialTheme.typography.bodyMedium)
            if (s.reason.isNotBlank()) Text("Alasan: ${s.reason}", style = MaterialTheme.typography.bodySmall)
            Text("Diajukan ${fmtIso(s.created)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            s.decision?.let { d ->
                Text(
                    "${if (d.approved) "Disetujui" else "Ditolak"} oleh ${d.deciderName.ifBlank { d.deciderEmail }} · ${fmtIso(d.created)}" +
                        if (d.comment.isNotBlank()) "\nCatatan: ${d.comment}" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (s.note.isNotBlank()) Text("⚠ ${s.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (actions != null) {
                Spacer(Modifier.padding(2.dp))
                actions()
            }
        }
    }
}
