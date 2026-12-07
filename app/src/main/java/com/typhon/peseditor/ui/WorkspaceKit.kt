package com.typhon.peseditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.typhon.peseditor.save.FieldRow
import com.typhon.peseditor.save.FieldStatus

/** The status chip used by every editing row. The exact status text is the contract. */
@Composable
fun StatusChip(status: FieldStatus, accent: Color) {
    val colour = when (status) {
        FieldStatus.VERIFIED, FieldStatus.EDITABLE -> Cyber.Lime
        FieldStatus.NOT_FOUND, FieldStatus.UNSUPPORTED -> Cyber.Magenta
        FieldStatus.NOT_VERIFIED -> Cyber.Amber
        FieldStatus.LOADING -> accent
        FieldStatus.UNKNOWN, FieldStatus.NOT_LOADED -> Cyber.TextFaint
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(colour.copy(alpha = 0.14f))
            .border(1.dp, colour.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            status.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, fontWeight = FontWeight.Bold),
            color = colour,
            maxLines = 1
        )
    }
}

/**
 * One editing row. The status chip is always visible and the control only appears when the
 * row carries a verified byte range, so an unverified field can never be written.
 */
@Composable
fun FieldRowView(row: FieldRow, accent: Color, onApply: (String) -> Unit) {
    var draft by remember(row.id, row.value, row.status) { mutableStateOf(row.value) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.label,
                style = MaterialTheme.typography.bodySmall,
                color = if (row.status.decodes) Cyber.Text else Cyber.TextMuted,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (row.offset >= 0) {
                Text(
                    "0x%X".format(row.offset),
                    style = NumberStyle.copy(fontSize = 8.sp),
                    color = Cyber.TextFaint
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                row.value,
                style = NumberStyle.copy(fontSize = 10.sp),
                color = if (row.status.decodes) Cyber.Lime else Cyber.TextFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(6.dp))
            StatusChip(row.status, accent)
        }
        if (row.editable) {
            Row(
                Modifier.fillMaxWidth().padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Cyber.PanelHigh)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { if (it.length <= row.maxLength) draft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Cyber.Text, fontSize = 12.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                NeonButton(
                    "Apply",
                    { onApply(draft.trim()) },
                    accent = accent,
                    filled = true,
                    enabled = draft.trim().isNotEmpty()
                )
            }
        }
        if (row.note.isNotBlank()) {
            Text(
                row.note,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = Cyber.TextFaint
            )
        }
    }
}

@Composable
fun SearchBox(value: String, hint: String, onChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Cyber.PanelHigh)
            .border(1.dp, Cyber.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Cyber.Text, fontSize = 12.sp),
            cursorBrush = SolidColor(Cyber.Cyan),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = Cyber.TextFaint)
                }
                inner()
            }
        )
    }
}

/** A row of selectable chips; used for the page tabs and the game switch. */
@Composable
fun <T> ChipRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    accent: Color,
    onSelect: (T) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            Chip(label(option), option == selected, accent) { onSelect(option) }
        }
    }
}

/** Small caption used to group navigation entries. */
@Composable
fun RailCaption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, letterSpacing = 1.2.sp),
        color = Cyber.TextFaint,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp)
    )
}

/** A labelled line of read-only information. */
@Composable
fun KeyValue(label: String, value: String, accent: Color = Cyber.Cyan) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = Cyber.TextFaint,
            modifier = Modifier.width(132.dp)
        )
        Text(
            value.ifBlank { "—" },
            style = MaterialTheme.typography.bodySmall,
            color = Cyber.Text,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Cyber.Border.copy(alpha = 0.35f))
    )
}

/** Message shown when a career page has no package of its own. */
@Composable
fun EmptyWorkspaceNote(title: String, body: String, accent: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = Cyber.Text
        )
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = Cyber.TextMuted)
    }
}

/** A group of rows inside a card, collapsible for long attribute lists. */
@Composable
fun ExpandableGroup(
    title: String,
    accent: Color,
    initiallyOpen: Boolean = true,
    content: @Composable () -> Unit
) {
    var open by remember(title) { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { open = !open }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (open) "▾" else "▸",
                style = MaterialTheme.typography.bodySmall,
                color = accent,
                modifier = Modifier.width(16.dp)
            )
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                color = accent,
                modifier = Modifier.weight(1f)
            )
        }
        if (open) content()
    }
}
