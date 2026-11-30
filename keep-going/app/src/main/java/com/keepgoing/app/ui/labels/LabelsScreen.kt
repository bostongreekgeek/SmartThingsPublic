package com.keepgoing.app.ui.labels

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keepgoing.app.container
import com.keepgoing.app.data.LabelEntity
import com.keepgoing.app.ui.common.ConfirmDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelsScreen(onBack: () -> Unit) {
    val repo = LocalContext.current.container.repository
    val labels by remember { repo.observeLabels() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var newName by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<LabelEntity?>(null) }
    val focusManager = LocalFocusManager.current

    fun create() {
        val name = newName.trim()
        if (name.isEmpty()) return
        if (labels.any { it.name.equals(name, true) }) {
            scope.launch { snackbar.showSnackbar("Label already exists") }
            return
        }
        scope.launch { repo.createLabel(name) }
        newName = ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit labels") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding()) {
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Add, null, Modifier.padding(12.dp))
                    EditableText(
                        value = newName, onValueChange = { newName = it }, placeholder = "Create new label",
                        onDone = { create(); focusManager.clearFocus() }, modifier = Modifier.weight(1f),
                    )
                    if (newName.isNotBlank()) IconButton(onClick = { create() }) { Icon(Icons.Outlined.Check, "Create label") }
                }
                HorizontalDivider()
            }
            items(labels, key = { it.id }) { label ->
                LabelRow(
                    label = label,
                    onRename = { name ->
                        scope.launch {
                            if (!repo.renameLabel(label.id, name)) snackbar.showSnackbar("A label with that name already exists")
                        }
                    },
                    onDelete = { toDelete = label },
                )
            }
            if (labels.isEmpty()) {
                item {
                    Text(
                        "Labels help you organise notes. Create one above, or from any note's menu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }

    toDelete?.let { l ->
        ConfirmDialog(
            title = "Delete label?",
            text = "\"${l.name}\" will be removed from all notes. The notes themselves won't be deleted.",
            confirm = "Delete",
            onConfirm = { scope.launch { repo.deleteLabel(l.id) } },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun LabelRow(label: LabelEntity, onRename: (String) -> Unit, onDelete: () -> Unit) {
    var text by remember(label.name) { mutableStateOf(label.name) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (focused) {
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete label") }
        } else {
            Icon(Icons.Outlined.Label, null, Modifier.padding(12.dp))
        }
        EditableText(
            value = text,
            onValueChange = { text = it },
            placeholder = "",
            onDone = { focusManager.clearFocus() },
            modifier = Modifier.weight(1f).onFocusChanged { st ->
                if (focused && !st.isFocused) {
                    val t = text.trim()
                    if (t.isNotEmpty() && t != label.name) onRename(t) else text = label.name
                }
                focused = st.isFocused
            },
        )
        if (focused) {
            IconButton(onClick = { focusManager.clearFocus() }) { Icon(Icons.Outlined.Check, "Save") }
        } else {
            Icon(Icons.Outlined.Edit, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EditableText(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Box(modifier.padding(vertical = 12.dp)) {
        if (value.isEmpty()) {
            Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
    }
}
