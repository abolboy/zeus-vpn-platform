package com.zeusvpn.app.ui.theme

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun AccentPickerDialog(
    selected: AccentSwatch,
    onSelect: (AccentSwatch) -> Unit,
    onDismiss: () -> Unit,
    panelColor: Color,
    textColor: Color,
    mutedColor: Color,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پالت رنگی داشبورد", color = textColor) },
        text = {
            Column {
                Text("پوسته نئون / انتخاب رنگ اصلی", color = mutedColor)
                Spacer(Modifier.height(12.dp))
                AccentSwatch.entries.chunked(4).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        row.forEach { sw ->
                            val isSelected = selected == sw
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(sw.color, CircleShape)
                                    .then(
                                        if (isSelected) Modifier.border(2.dp, Color.White, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { onSelect(sw) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) Text("✓", color = Color.Black)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("تأیید", color = selected.color) }
        },
        dismissButton = {
            TextButton(onClick = { onSelect(AccentSwatch.Magenta); onDismiss() }) {
                Text("بازگردانی", color = mutedColor)
            }
        },
        containerColor = panelColor,
    )
}
