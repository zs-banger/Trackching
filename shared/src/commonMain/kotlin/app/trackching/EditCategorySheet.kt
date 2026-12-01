package app.trackching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * P4-14: tap a category to rename it, or go on to delete it (DeleteCategorySheet keeps its rules).
 * P6-14: a main expense category can change its group here too.
 */
@Composable
fun EditCategorySheet(ledger: Ledger, categoryId: Long, name: String, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val c = TrackchingTheme.colors
    var typed by remember(categoryId) { mutableStateOf(name) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    val startGroup = remember(categoryId) { ledger.categoryGroup(categoryId) } // null: no group to pick
    var group by remember(categoryId) { mutableStateOf(startGroup) }
    val renamed = typed.trim() != name
    val canSave = !saved && typed.trim().isNotEmpty() && (renamed || group != startGroup)

    TrackchingSheet(title = "Edit \"$name\"", onDismiss = onDismiss) { close ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it; error = null },
                label = { Text("Name") },
                singleLine = true,
                isError = error != null,
                supportingText = { error?.let { Text(it, color = c.expense) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().keepInView(),
            )

            group?.let { picked ->
                Text("GROUP", color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                GroupPicker(picked, onPick = { group = it })
            }

            OffsetBlock(
                Modifier.fillMaxWidth().clickable(enabled = canSave, role = Role.Button) {
                    if (saved) return@clickable
                    try {
                        if (renamed) ledger.renameCategory(categoryId, typed)
                        group?.let { if (it != startGroup) ledger.setCategoryGroup(categoryId, it) }
                        saved = true
                        close()
                    } catch (e: IllegalArgumentException) {
                        error = e.message ?: "Couldn't rename it"
                    }
                },
                color = if (canSave) c.orange else c.line,
                edge = if (canSave) c.blue else c.line,
            ) {
                Text(
                    "SAVE",
                    Modifier.padding(12.dp),
                    color = if (canSave) c.onOrange else c.ink2,
                    fontSize = 20.sp,
                    fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                )
            }

            TextButton(onClick = { onDelete(); close() }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete this category", color = c.expense, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
