package dev.vitreo.launcher.ui

import android.content.ComponentName
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import dev.vitreo.launcher.keyboard.KeyboardSizing
import androidx.compose.material3.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import dev.vitreo.launcher.keyboard.KeyboardCatalog
import dev.vitreo.launcher.keyboard.keyboardPrefs
import dev.vitreo.launcher.keyboard.selectedProfiles
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.vitreo.launcher.keyboard.KeyboardOptions
import dev.vitreo.launcher.keyboard.VitreoKeyboard
import kotlin.math.roundToInt

@Composable
internal fun KeyboardSettings() {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(InputMethodManager::class.java) }
    val component = remember(context) { ComponentName(context, VitreoKeyboard::class.java) }
    var enabled by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(KeyboardOptions.read(context)) }
    fun save(next: KeyboardOptions) {
        if (next != config) {
            config = next
            next.save(context)
        }
    }
    LifecycleResumeEffect(context) {
        fun refresh() {
            enabled = manager.enabledInputMethodList.any { it.component == component }
            val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            selected = id != null && ComponentName.unflattenFromString(id) == component
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, observer)
        refresh()
        onPauseOrDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    IosSectionLabel("AxiomOS Keyboard")
    IosGroup {
        IosRow("Manage keyboards", if (enabled) "Enabled" else "Enable") {
            runCatching { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                .onFailure { Toast.makeText(context, "Open Keyboard settings in Android", Toast.LENGTH_LONG).show() }
        }
        IosDivider()
        IosRow("Choose keyboard", if (selected) "AxiomOS" else "Select", enabled = enabled) {
            manager.showInputMethodPicker()
        }
    }
    SettingsFootnote("Enable AxiomOS Keyboard in Android, then choose it for all apps. To turn it off, choose another keyboard and disable AxiomOS in Manage keyboards. AxiomOS does not save or transmit what you type.")
    if (selected) {
        var sample by remember { mutableStateOf("") }
        OutlinedTextField(sample, { sample = it.take(160) }, label = { Text("Try your keyboard") },
            modifier = Modifier.fillMaxWidth(), maxLines = 3)
    }
    IosSectionLabel("Appearance")
    IosGroup {
        IosSegmented(listOf("Home", "Light", "Dark", "Cyber"), config.style, Modifier.padding(12.dp)) {
            save(config.copy(style = it))
        }
    }
    SettingsFootnote("Home follows your launcher theme. Reopen the keyboard to apply changes.")
    IosSectionLabel("Language & layout")
    IosGroup {
        KeyboardLanguages()
        IosDivider()
        IosToggleRow("Number row", config.digits) { save(config.copy(digits = it)) }
        IosToggleRow("Full-screen landscape editor", config.fullscreen) { save(config.copy(fullscreen = it)) }
    }
    var orientation by remember { mutableIntStateOf(0) }
    val sizing = if (orientation == 0) config.portrait else config.landscape
    fun resize(value: KeyboardSizing) {
        save(if (orientation == 0) config.copy(portrait = value) else config.copy(landscape = value))
    }
    IosSectionLabel("Size & position")
    IosGroup {
        IosSegmented(listOf("Portrait", "Landscape"), orientation, Modifier.padding(12.dp)) { orientation = it }
        SettingsSlider("Height", sizing.height.toFloat(), "${sizing.height}%", 50f..150f) {
            resize(sizing.copy(height = it.roundToInt()))
        }
        SettingsSlider("Letter size", sizing.font.toFloat(), "${sizing.font}%", 50f..150f) {
            resize(sizing.copy(font = it.roundToInt()))
        }
        SettingsSlider("Bottom offset", sizing.bottom.toFloat(), "${sizing.bottom} dp", 0f..60f) {
            resize(sizing.copy(bottom = it.roundToInt()))
        }
        IosRow("Reset this orientation") { resize(KeyboardSizing()) }
    }
    SettingsFootnote("Height and letter size are limited to fit the screen. The bottom offset adds space above Android navigation.")
    IosSectionLabel("Key spacing")
    IosGroup {
        SettingsSlider("Horizontal", config.gap.toFloat(), "${config.gap} dp", 0f..10f) {
            save(config.copy(gap = it.roundToInt()))
        }
        SettingsSlider("Vertical", config.vertical.toFloat(), "${config.vertical} dp", 0f..10f) {
            save(config.copy(vertical = it.roundToInt()))
        }
    }
    IosSectionLabel("One-handed mode")
    IosGroup {
        IosSegmented(listOf("Full", "Left", "Right"), config.hand, Modifier.padding(12.dp)) { save(config.copy(hand = it)) }
        if (config.hand != 0) SettingsSlider("Width", config.width.toFloat(), "${config.width}%", 70f..90f) {
            save(config.copy(width = it.roundToInt()))
        }
    }
    IosSectionLabel("Space bar label")
    IosGroup {
        IosSegmented(listOf("Language", "Space", "Blank"), config.spaceLabel, Modifier.padding(12.dp)) { save(config.copy(spaceLabel = it)) }
        IosToggleRow("Space returns to letters", config.spaceReturns) { save(config.copy(spaceReturns = it)) }
        IosToggleRow("Private field indicator", config.privateIndicator) { save(config.copy(privateIndicator = it)) }
    }
    IosSectionLabel("Utility key")
    IosGroup {
        IosSegmented(listOf("Emoji", "Comma", "Off"), config.utility, Modifier.padding(12.dp)) { save(config.copy(utility = it)) }
    }
    IosSectionLabel("Key hints & feedback")
    IosGroup {
        if (!config.digits) IosToggleRow("Number hints", config.numberHints) { save(config.copy(numberHints = it)) }
        IosToggleRow("Symbol hints", config.symbolHints) { save(config.copy(symbolHints = it)) }
        IosToggleRow("Include accents with hints", config.mergeHints) { save(config.copy(mergeHints = it)) }
        IosToggleRow("Key previews", config.preview) { save(config.copy(preview = it)) }
        IosToggleRow("Key sounds", config.sounds) { save(config.copy(sounds = it)) }
        IosToggleRow("Haptic feedback", config.haptic) { save(config.copy(haptic = it)) }
        SettingsSlider("Long press", config.delay.toFloat(), "${config.delay} ms", 100f..700f) {
            save(config.copy(delay = it.roundToInt()))
        }
    }
    IosSectionLabel("Typing")
    IosGroup {
        IosToggleRow("Always show capital letters", config.fixedCaps) { save(config.copy(fixedCaps = it)) }
        IosToggleRow("Auto-capitalization", config.autoCaps) { save(config.copy(autoCaps = it)) }
        IosToggleRow("Double-space period", config.doubleSpace) { save(config.copy(doubleSpace = it)) }
        IosRow("Reset keyboard appearance & typing") { save(KeyboardOptions()) }
    }
    SettingsFootnote("Hold Space and slide to move the cursor. Hold a letter for accents. Double-tap Shift for Caps Lock. Tap the globe to cycle languages. Hold it for the Android keyboard picker.")
}

@Composable
private fun KeyboardLanguages() {
    val context = LocalContext.current
    val catalog = remember { KeyboardCatalog(context).profiles }
    var selected by remember { mutableStateOf(context.selectedProfiles()) }
    var open by remember { mutableStateOf(false) }
    val titles = catalog.filter { it.id in selected }.joinToString(", ") { it.name }
    IosRow("Languages", titles.ifBlank { "System" }) { open = true }
    if (!open) return
    var query by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(selected) }
    val results = remember(query) {
        catalog.filter {
            val english = it.locale.getDisplayName(java.util.Locale.ENGLISH)
            "${it.name} $english ${it.title} ${it.tag}".contains(query.trim(), ignoreCase = true)
        }.sortedBy { it.locale.getDisplayName(java.util.Locale.ENGLISH) }
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Keyboard languages") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true,
                    label = { Text("Search languages or layouts") })
                TextButton(onClick = { pending = emptyList() }) {
                    Text(if (pending.isEmpty()) "Following system" else "Use system language")
                }
                LazyColumn(Modifier.heightIn(max = 350.dp)) {
                    items(results, key = { it.id }) { profile ->
                        val checked = profile.id in pending
                        Row(Modifier.fillMaxWidth().toggleable(checked) {
                            pending = if (checked) pending - profile.id else pending + profile.id
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked, null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(profile.name)
                                Text(profile.title, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                selected = pending
                context.keyboardPrefs().edit().putString("profiles", selected.joinToString(","))
                    .remove("currentProfile").apply()
                open = false
            }) { Text("Done (${pending.size})") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
