package edu.androidsec.notes.ui.note

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.androidsec.notes.MainActivity
import edu.androidsec.notes.R
import edu.androidsec.notes.appContainer
import edu.androidsec.notes.domain.NoteValidation
import edu.androidsec.notes.domain.NoteValidation.Error
import edu.androidsec.notes.domain.NoteValidation.Field
import edu.androidsec.notes.photo.PhotoStore
import edu.androidsec.notes.photo.rememberPhotoPicker
import edu.androidsec.notes.reminder.rememberNotificationPermission
import edu.androidsec.notes.share.ShareNote

@Composable
fun NoteScreen(noteId: Long, onBack: () -> Unit, onDelete: (Long) -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel: NoteViewModel = viewModel(key = "note-$noteId") {
        NoteViewModel(noteId, container.notesRepository, container.photoStore, container.reminderScheduler)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as MainActivity
    val screen = remember { Any() }
    val protect = state.protectContent || (state.isLoading && !state.isNew)
    DisposableEffect(activity, screen, protect) {
        activity.setNoteProtection(screen, protect)
        onDispose { activity.setNoteProtection(screen, false) }
    }

    // Системные диалоги (разрешение, выбор фото) живут в UI; результат уходит во ViewModel.
    val requestNotificationPermission = rememberNotificationPermission(onGranted = viewModel::scheduleReminder)
    val pickPhoto = rememberPhotoPicker(onPicked = viewModel::onPhotoPicked)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is NoteEvent.Message) Toast.makeText(context, event.resId, Toast.LENGTH_SHORT).show()
        }
    }

    NoteContent(
        state = state,
        photoStore = container.photoStore,
        onBack = onBack,
        onDelete = {
            if (!state.isNew) onDelete(state.noteId)
            onBack()
        },
        title = viewModel.title,
        body = viewModel.body,
        tags = viewModel.tags,
        errors = errors,
        onInputChecked = viewModel::onInputChecked,
        onSecretChange = viewModel::setSecret,
        onAttachPhoto = pickPhoto,
        onRemovePhoto = viewModel::removePhoto,
        onSave = viewModel::save,
        onRemind = requestNotificationPermission,
        onShare = {
            if (!viewModel.uiState.value.protectContent) ShareNote.shareNoteAsFile(context, viewModel.draft())
        },
        onCopy = {
            val label = context.getString(R.string.note_field_body)
            val clip = ClipData.newPlainText(label, viewModel.body.text.toString())
            if (viewModel.uiState.value.protectContent) {
                clip.description.extras = PersistableBundle().apply {
                    val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ClipDescription.EXTRA_IS_SENSITIVE
                    } else {
                        "android.content.extra.IS_SENSITIVE"
                    }
                    putBoolean(key, true)
                }
            }
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteContent(
    state: NoteUiState,
    photoStore: PhotoStore,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    title: TextFieldState,
    body: TextFieldState,
    tags: TextFieldState,
    errors: Map<Field, Error>,
    onInputChecked: (Field, Error?) -> Unit,
    onSecretChange: (Boolean) -> Unit,
    onAttachPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onSave: () -> Unit,
    onRemind: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (state.isNew) R.string.note_title_new else R.string.note_title_edit))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.note_back),
                        )
                    }
                },
                actions = {
                    if (!state.isLoading && !state.isMissing && !state.isSaving) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.note_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.isMissing -> Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.note_not_found), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.note_not_found_hint))
                }
                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ValidatedNoteField(
                        Field.TITLE, title, R.string.note_field_title, R.string.note_title_hint,
                        TextFieldLineLimits.SingleLine, errors[Field.TITLE], onInputChecked,
                    )
                    ValidatedNoteField(
                        Field.BODY, body, R.string.note_field_body, R.string.note_body_hint,
                        TextFieldLineLimits.MultiLine(minHeightInLines = 4, maxHeightInLines = 12),
                        errors[Field.BODY], onInputChecked,
                    )
                    ValidatedNoteField(
                        Field.TAGS, tags, R.string.note_field_tags, R.string.note_tags_hint,
                        TextFieldLineLimits.SingleLine, errors[Field.TAGS], onInputChecked,
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val secretLabel = stringResource(R.string.note_secret)
                        Text(secretLabel)
                        Switch(
                            checked = state.isSecret,
                            enabled = !state.isSaving,
                            onCheckedChange = onSecretChange,
                            modifier = Modifier.semantics { contentDescription = secretLabel },
                        )
                    }

                    state.photoPath?.let { NotePhoto(path = it, photoStore = photoStore) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onAttachPhoto) { Text(stringResource(R.string.note_attach_photo)) }
                        if (state.photoPath != null) {
                            OutlinedButton(onClick = onRemovePhoto) { Text(stringResource(R.string.note_remove_photo)) }
                        }
                    }

                    Button(onClick = onSave, enabled = !state.isSaving, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_save))
                    }
                    OutlinedButton(onClick = onRemind, enabled = !state.isNew, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_remind))
                    }
                    OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.note_copy_text))
                    }
                    if (!state.protectContent) {
                        OutlinedButton(onClick = onShare, enabled = !state.isNew, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.note_share))
                        }
                    }
                    if (state.isNew) {
                        Text(stringResource(R.string.note_save_first), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ValidatedNoteField(
    field: Field,
    state: TextFieldState,
    label: Int,
    hint: Int,
    limits: TextFieldLineLimits,
    error: Error?,
    onInputChecked: (Field, Error?) -> Unit,
) {
    val transformation = remember(field, onInputChecked) {
        InputTransformation {
            val result = NoteValidation.error(field, asCharSequence().toString(), editing = true)
            if (result != null) revertAllChanges()
            onInputChecked(field, result)
        }
    }
    val errorMessage = when (error) {
        Error.TITLE_LENGTH -> R.string.note_title_hint
        Error.TITLE_CHARACTER -> R.string.note_title_character
        Error.BODY_LENGTH -> R.string.note_body_hint
        Error.BODY_CHARACTER -> R.string.note_body_character
        Error.TAG_COUNT -> R.string.note_tags_count
        Error.TAG_FORMAT -> R.string.note_tags_format
        null -> hint
    }
    OutlinedTextField(
        state = state,
        inputTransformation = transformation,
        lineLimits = limits,
        label = { Text(stringResource(label)) },
        supportingText = { Text(stringResource(errorMessage)) },
        isError = error != null,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NotePhoto(path: String, photoStore: PhotoStore) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = photoStore.loadPreview(path)
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = stringResource(R.string.note_photo_description),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
        )
    }
}
