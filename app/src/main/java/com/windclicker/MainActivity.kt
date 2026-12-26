package com.windclicker

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Reminder.sync(this)
        enableEdgeToEdge()
        setContent {
            AppTheme { MainScreen() }
        }
    }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

private class AppEntry(val packageName: String, val label: String, val icon: ImageBitmap)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }

    var serviceEnabled by remember { mutableStateOf(false) }
    var batteryOptimized by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf(prefs.fileName) }
    var wordCount by remember { mutableStateOf(prefs.loadWords().size) }
    var targetLabels by remember { mutableStateOf(prefs.targetLabels) }
    var enabled by remember { mutableStateOf(prefs.enabled) }
    var mode by remember { mutableStateOf(prefs.mode) }
    var intervalSeconds by remember { mutableFloatStateOf(prefs.autoClickIntervalMs / 1000f) }
    var vibrationPercent by remember { mutableFloatStateOf(prefs.vibrationPercent.toFloat()) }
    val vibration = remember { Vibration(context) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val appName = stringResource(R.string.app_name)
    val secret = remember { SecretSequence() }
    var reminderOn by remember { mutableStateOf(prefs.reminderEnabled) }
    var update by remember { mutableStateOf<Release?>(null) }
    var updateBusy by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }

    fun checkUpdates(manual: Boolean) {
        if (updateBusy) return
        updateBusy = true
        scope.launch {
            val result = runCatching { Updater.check() }
            updateBusy = false
            if (result.isSuccess) update = result.getOrNull()
            if (!manual || update != null) return@launch
            snackbarHostState.showSnackbar(
                if (result.isSuccess) "Hai già l'ultima versione" else "Impossibile controllare gli aggiornamenti",
            )
        }
    }

    fun installUpdate(release: Release) {
        if (updateBusy) return
        updateBusy = true
        scope.launch {
            val result = runCatching { Updater.install(context, Updater.download(context, release)) }
            updateBusy = false
            if (result.isFailure) snackbarHostState.showSnackbar("Aggiornamento non riuscito, riprova")
        }
    }

    LaunchedEffect(Unit) { checkUpdates(manual = false) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch { snackbarHostState.showSnackbar("Consenti le notifiche per ricevere il promemoria") }
    }

    fun toggleReminder() {
        val on = !reminderOn
        reminderOn = on
        prefs.reminderEnabled = on
        Reminder.sync(context)
        scope.launch {
            snackbarHostState.showSnackbar("Impostazione ${Reminder.NAME} ${if (on) "attivata" else "disattivata"}")
        }
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LifecycleResumeEffect(Unit) {
        serviceEnabled = isServiceEnabled(context)
        batteryOptimized = !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        wordCount = prefs.loadWords().size
        onPauseOrDispose { }
    }

    fun useFile(uri: Uri) {
        // Persist access so the service can still open the file after a reboot; write is needed by the editor.
        val resolver = context.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.onFailure { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs.fileUri = uri.toString()
        prefs.fileName = displayName(context, uri)
        fileName = prefs.fileName
        wordCount = prefs.loadWords().size
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::useFile)
    }
    val fileCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            useFile(uri)
            showEditor = true
        }
    }

    if (showEditor) {
        EditorScreen(
            fileName = fileName.orEmpty(),
            initialText = remember { prefs.readText().orEmpty() },
            onClose = { showEditor = false },
            onSave = { text ->
                val saved = prefs.writeText(text)
                if (saved) {
                    wordCount = prefs.loadWords().size
                    showEditor = false
                }
                scope.launch { snackbarHostState.showSnackbar(if (saved) "File salvato" else "Impossibile salvare il file") }
            },
        )
    } else Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        appName,
                        Modifier.pointerInput(Unit) { detectTapGestures { secret.onTitleTap(SystemClock.elapsedRealtime()) } },
                    )
                },
                actions = {
                    Text(if (enabled) "On" else "Off", style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            prefs.enabled = it
                        },
                        modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            update?.let { release ->
                SettingCard(
                    title = "Aggiornamento disponibile",
                    value = "Versione ${release.version} (hai la ${BuildConfig.VERSION_NAME})",
                ) {
                    TextButton(onClick = { showNotes = true }) { Text("Novità") }
                    FilledTonalButton(onClick = { installUpdate(release) }, enabled = !updateBusy) {
                        Text(if (updateBusy) "Scarico…" else "Aggiorna")
                    }
                }
            }
            SettingCard(
                title = "1. Servizio di accessibilità",
                value = if (serviceEnabled) "Attivo" else "Non attivo: abilita $appName nelle impostazioni",
            ) {
                FilledTonalButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text(if (serviceEnabled) "Impostazioni" else "Attiva")
                }
            }
            if (batteryOptimized) {
                SettingCard(
                    title = "Ottimizzazione batteria attiva",
                    value = "Il sistema può chiudere $appName in background e far sparire il pulsante. " +
                        "Escludila dall'ottimizzazione; su ColorOS consenti anche l'attività in background nelle info dell'app.",
                ) {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }) { Text("Info app") }
                    FilledTonalButton(onClick = {
                        @SuppressLint("BatteryLife")
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
                        context.startActivity(intent)
                    }) { Text("Escludi") }
                }
            }
            SettingCard(
                title = "2. File risposte (.txt)",
                value = fileName?.let { "$it · $wordCount righe" } ?: "Nessun file selezionato",
            ) {
                TextButton(onClick = { fileCreator.launch("parole.txt") }) { Text("Nuovo") }
                OutlinedButton(onClick = { filePicker.launch(arrayOf("text/plain")) }) { Text("Scegli") }
                FilledTonalButton(
                    onClick = {
                        if (prefs.canWriteFile()) {
                            showEditor = true
                        } else {
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "Il file è in sola lettura: riselezionalo per poterlo modificare",
                                    actionLabel = "Scegli",
                                    duration = SnackbarDuration.Long,
                                )
                                if (result == SnackbarResult.ActionPerformed) filePicker.launch(arrayOf("text/plain"))
                            }
                        }
                    },
                    enabled = fileName != null,
                ) { Text("Modifica") }
            }
            SettingCard(
                title = "3. App di destinazione",
                value = targetLabels.joinToString(", ").ifEmpty { "Nessuna app selezionata" },
            ) {
                FilledTonalButton(onClick = { showAppPicker = true }) { Text("Scegli app") }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("4. Quando premo il pulsante", style = MaterialTheme.typography.titleMedium)
                    val modes = listOf(ClickMode.TOAST to "Messaggio", ClickMode.CLICK to "Click", ClickMode.AUTO_CLICK to "Continuo")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { index, (value, label) ->
                            SegmentedButton(
                                selected = mode == value,
                                onClick = {
                                    mode = value
                                    prefs.mode = value
                                    if (value != ClickMode.AUTO_CLICK) {
                                        secret.reset()
                                    } else if (secret.onContinuousTap(SystemClock.elapsedRealtime())) {
                                        toggleReminder()
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                            ) { Text(label) }
                        }
                    }
                    Text(
                        when (mode) {
                            ClickMode.TOAST -> "Mostra le risposte trovate a schermo."
                            ClickMode.CLICK -> "Clicca la risposta se ne trova una sola; altrimenti vibra per 3 secondi e mostra cosa ha trovato."
                            ClickMode.AUTO_CLICK -> "Cerca e clicca ripetutamente finché non ripremi il pulsante (rosso mentre è attivo). Se non trova la risposta o ne trova più di una, continua a riprovare e vibra finché non premi il pulsante o non riesce a cliccare."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (mode == ClickMode.AUTO_CLICK) {
                        Text("Intervallo: %.1f s".format(intervalSeconds), style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = intervalSeconds,
                            onValueChange = { intervalSeconds = it },
                            onValueChangeFinished = { prefs.autoClickIntervalMs = (intervalSeconds * 1000).toLong() },
                            valueRange = 0.5f..10f,
                            steps = 18,
                        )
                    }
                    if (mode != ClickMode.TOAST) {
                        Text("Intensità vibrazione: ${vibrationPercent.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = vibrationPercent,
                            onValueChange = { vibrationPercent = it },
                            onValueChangeFinished = {
                                prefs.vibrationPercent = vibrationPercent.roundToInt()
                                vibration.once(prefs.vibrationPercent, 700)
                            },
                            valueRange = 10f..100f,
                            steps = 8,
                        )
                    }
                }
            }
            // Only shown once the hidden reminder has been switched on.
            if (reminderOn) {
                SettingCard(
                    title = "Notifica ${Reminder.NAME}",
                    value = "Attiva: martedì, giovedì e venerdì alle 23:00",
                ) {
                    FilledTonalButton(onClick = ::toggleReminder) { Text("Disattiva") }
                }
            }
            SettingCard(title = "Versione ${BuildConfig.VERSION_NAME}", value = "Novità di ogni versione e aggiornamenti") {
                TextButton(onClick = { checkUpdates(manual = true) }, enabled = !updateBusy) { Text("Cerca aggiornamenti") }
                FilledTonalButton(onClick = { showNotes = true }) { Text("Novità") }
            }
        }
    }

    if (showNotes) ReleaseNotesDialog(onDismiss = { showNotes = false })

    if (showAppPicker) {
        AppPickerDialog(
            initialSelection = prefs.targetPackages,
            onDismiss = { showAppPicker = false },
            onConfirm = { apps ->
                prefs.targetPackages = apps.map { it.packageName }.toSet()
                prefs.targetLabels = apps.map { it.label }
                targetLabels = prefs.targetLabels
                showAppPicker = false
            },
        )
    }
}

@Composable
private fun ReleaseNotesDialog(onDismiss: () -> Unit) {
    // Null while loading.
    val result by produceState<Result<List<ReleaseNotes>>?>(null) { value = runCatching { Updater.notes() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } },
        title = { Text("Novità") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val notes = result?.getOrNull()
                when {
                    result == null -> Text("Carico…")
                    notes == null -> Text("Impossibile caricare le novità: controlla la connessione e riprova.")
                    notes.isEmpty() -> Text("Nessuna versione pubblicata.")
                    else -> notes.forEach { release ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val installed = if (release.version == BuildConfig.VERSION_NAME) " (installata)" else ""
                            Text("Versione ${release.version}$installed", style = MaterialTheme.typography.titleSmall)
                            Text(release.text.ifEmpty { "Nessuna nota." }, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SettingCard(title: String, value: String, actions: @Composable RowScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                content = actions,
            )
        }
    }
}

// A full screen instead of a Dialog: the activity is edge-to-edge, so imePadding shrinks the
// editor above the keyboard and the last lines stay reachable.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditorScreen(fileName: String, initialText: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    var value by remember { mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length))) }
    val focusRequester = remember { FocusRequester() }
    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(fileName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { TextButton(onClick = onClose) { Text("Chiudi") } },
                actions = { TextButton(onClick = { onSave(value.text) }) { Text("Salva") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    value = value.copy(selection = TextRange(0, value.text.length))
                    focusRequester.requestFocus()
                }) { Text("Seleziona tutto") }
                OutlinedButton(onClick = {
                    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                    val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (!pasted.isNullOrEmpty()) {
                        val start = value.selection.min
                        value = TextFieldValue(
                            value.text.replaceRange(start, value.selection.max, pasted),
                            TextRange(start + pasted.length),
                        )
                    }
                }) { Text("Incolla") }
            }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text("Una parola per riga") },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 16.dp)
                    .focusRequester(focusRequester),
            )
        }
    }
}

@Composable
private fun AppPickerDialog(
    initialSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<AppEntry>) -> Unit,
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var selected by remember { mutableStateOf(initialSelection) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.Default) { loadLaunchableApps(context) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scegli app (${selected.size})") },
        text = {
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    items(list, key = { it.packageName }) { app ->
                        val checked = app.packageName in selected
                        ListItem(
                            headlineContent = { Text(app.label) },
                            supportingContent = { Text(app.packageName, style = MaterialTheme.typography.bodySmall) },
                            leadingContent = { Image(app.icon, contentDescription = null, Modifier.size(40.dp)) },
                            trailingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.toggleable(value = checked, role = Role.Checkbox) { on ->
                                selected = if (on) selected + app.packageName else selected - app.packageName
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(apps.orEmpty().filter { it.packageName in selected }) },
                enabled = apps != null,
            ) { Text("Salva") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

private fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            AppEntry(
                packageName = it.activityInfo.packageName,
                label = it.loadLabel(pm).toString(),
                icon = it.loadIcon(pm).toBitmap(96, 96).asImageBitmap(),
            )
        }
        .sortedBy { it.label.lowercase() }
}

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment.orEmpty()

private fun isServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    val component = ComponentName(context, WordFinderService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
}
