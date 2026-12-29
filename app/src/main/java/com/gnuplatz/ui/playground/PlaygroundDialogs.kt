package com.gnuplatz.ui.playground

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gnuplatz.data.CanvasPreset
import com.gnuplatz.data.DataFile
import com.gnuplatz.data.DataFileRules
import com.gnuplatz.data.RunOptions
import com.gnuplatz.data.ScriptTitleRules
import com.gnuplatz.data.formatByteCount
import com.gnuplatz.ui.components.ConfirmDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SaveScriptDialog(
    initialTitle: String,
    asCopy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (asCopy) "Save as new script" else "Save to library") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        error = null
                    },
                    label = { Text("Script title") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = {
                        Text(error ?: "Up to ${ScriptTitleRules.MAX_LENGTH} characters.")
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("save-title-field"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val message = ScriptTitleRules.validate(title)
                    if (message != null) {
                        error = message
                    } else {
                        onConfirm(ScriptTitleRules.normalize(title))
                    }
                },
                modifier = Modifier.testTag("save-confirm"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunOptionsDialog(
    current: RunOptions,
    onDismiss: () -> Unit,
    onApply: (RunOptions) -> Unit,
) {
    var selected by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run options") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Canvas size", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CanvasPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selected.canvas == preset,
                            onClick = { selected = selected.copy(canvas = preset) },
                            label = { Text(preset.label) },
                        )
                    }
                }
                Text("Time limit", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RunOptions.TIMEOUT_CHOICES.forEach { ms ->
                        FilterChip(
                            selected = selected.timeoutMs == ms,
                            onClick = { selected = selected.copy(timeoutMs = ms) },
                            label = { Text(RunOptions.timeoutLabel(ms)) },
                        )
                    }
                }
                Text(
                    text = "The SVG terminal is sized by this canvas. Memory, SVG-size, console and data limits stay fixed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selected) },
                modifier = Modifier.testTag("options-apply"),
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunHistorySheet(
    entries: List<RunHistoryEntry>,
    onDismiss: () -> Unit,
    onRestore: (RunHistoryEntry) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("Run history", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Runs from this session only. Restoring loads the script, data files and options without the old preview.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            )
            if (entries.isEmpty()) {
                Text(
                    text = "No runs yet. Press Run to execute the script.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                    entries.forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (entry.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (entry.success) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${formatter.format(Date(entry.timestamp))} · ${entry.options.canvas.width}×" +
                                            "${entry.options.canvas.height} · ${RunOptions.timeoutLabel(entry.options.timeoutMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = entry.outcome,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (entry.success) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(
                                    onClick = { onRestore(entry) },
                                    modifier = Modifier.testTag("restore-run-${entry.id}"),
                                ) {
                                    Text("Restore")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataFilesSheet(
    files: List<DataFile>,
    running: Boolean,
    onDismiss: () -> Unit,
    onAdd: (name: String, content: String) -> String?,
    onUpdate: (originalName: String, newName: String, content: String) -> String?,
    onDelete: (String) -> Unit,
    onPlot: (String) -> Unit = {},
) {
    var editing by remember { mutableStateOf<DataFile?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DataFile?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Data files", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Copied into each run's private directory. Read them by name, for example '${files.firstOrNull()?.name ?: "points.dat"}'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { adding = true },
                    enabled = !running,
                    modifier = Modifier.testTag("add-data-file"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
            Text(
                text = "${files.size} file(s) · ${formatByteCount(DataFileRules.totalBytes(files))} of 2 MiB",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
            )
            if (files.isEmpty()) {
                Text(
                    text = "No data files attached yet. Add a table or CSV to read it with plot 'name.dat' using 1:2.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    files.forEach { file ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val lineCount = if (file.content.isEmpty()) 0 else file.content.count { it == '\n' } + 1
                                    Text(
                                        text = "${formatByteCount(file.byteSize)} · $lineCount line(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val preview = file.content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                                    if (preview.isNotBlank()) {
                                        Text(
                                            text = preview,
                                            style = TextStyle(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onPlot(file.name) },
                                    enabled = !running,
                                    modifier = Modifier.testTag("plot-data-file-${file.name}"),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Plot ${file.name}")
                                }
                                IconButton(
                                    onClick = { editing = file },
                                    enabled = !running,
                                    modifier = Modifier.testTag("edit-data-file-${file.name}"),
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${file.name}")
                                }
                                IconButton(
                                    onClick = { pendingDelete = file },
                                    enabled = !running,
                                    modifier = Modifier.testTag("delete-data-file-${file.name}"),
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete ${file.name}")
                                }
                            }
                        }
                    }
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 6.dp)
                    .testTag("data-files-done"),
            ) {
                Text("Done")
            }
        }

        if (adding || editing != null) {
            val original = editing
            DataFileEditorDialog(
                original = original,
                suggestedName = nextDataFileName(files.map { it.name }.toSet()),
                existingNames = files.map { it.name }.toSet(),
                running = running,
                onDismiss = {
                    adding = false
                    editing = null
                },
                onSave = { name, content ->
                    if (original == null) onAdd(name, content) else onUpdate(original.name, name, content)
                },
            )
        }

        pendingDelete?.let { file ->
            ConfirmDialog(
                title = "Delete data file?",
                text = "\"${file.name}\" will be removed from this script.",
                confirmLabel = "Delete",
                destructive = true,
                onConfirm = {
                    onDelete(file.name)
                    pendingDelete = null
                },
                onDismiss = { pendingDelete = null },
            )
        }
    }
}

@Composable
private fun DataFileEditorDialog(
    original: DataFile?,
    suggestedName: String,
    existingNames: Set<String>,
    running: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, content: String) -> String?,
) {
    var name by remember(original?.name) { mutableStateOf(original?.name ?: suggestedName) }
    var content by remember(original?.name) {
        mutableStateOf(original?.content ?: "# x y\n0 0\n1 1\n2 4\n")
    }
    var error by remember(original?.name) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original == null) "Add data file" else "Edit data file") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("File name") },
                    singleLine = true,
                    supportingText = {
                        Text("Letters, digits, '.', '_' or '-' — used in plot '$name'.")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("datafile-name"),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        error = null
                    },
                    label = { Text("Contents") },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp, max = 240.dp)
                        .testTag("datafile-content"),
                )
                Text(
                    text = "${formatByteCount(content.toByteArray(Charsets.UTF_8).size)} · limit 2 MiB across all files",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("datafile-error"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !running,
                modifier = Modifier.testTag("datafile-save"),
                onClick = {
                    val originalName = original?.name
                    val others = existingNames.filterNot { it == originalName }.toSet()
                    val nameError = DataFileRules.validateName(name, others)
                    if (nameError != null) {
                        error = nameError
                    } else {
                        val saveError = onSave(name, content)
                        if (saveError != null) error = saveError else onDismiss()
                    }
                },
            ) {
                Text(if (original == null) "Add file" else "Save changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun nextDataFileName(existingNames: Set<String>): String {
    val taken = existingNames.map { it.lowercase(Locale.ROOT) }.toSet()
    if ("data.dat" !in taken) return "data.dat"
    var index = 2
    while (true) {
        val candidate = "data$index.dat"
        if (candidate !in taken) return candidate
        index++
    }
}
