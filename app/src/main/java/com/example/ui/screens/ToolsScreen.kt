package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ai.SmartAiToolType
import com.example.ui.JarvisViewModel
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.JarvisGlassCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(viewModel: JarvisViewModel) {
    val tabs = listOf(
        "Calculator",
        "Notes",
        "Reminders & Timers",
        "Weather",
        "Translate & AI",
        "Files",
        "Device"
    )
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 860.dp).fillMaxSize()) {
            Text("JARVIS Smart Tools", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(8.dp))

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> CalculatorTab(viewModel)
                    1 -> NotesTab(viewModel)
                    2 -> RemindersAndTimersTab(viewModel)
                    3 -> WeatherTab(viewModel)
                    4 -> TranslateStudyWritingTab(viewModel)
                    5 -> FileAssistantTab(viewModel)
                    6 -> DeviceDashboardTab(viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalculatorTab(viewModel: JarvisViewModel) {
    var expr by remember { mutableStateOf("") }
    var resultText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    JarvisGlassCard(highlightBorder = true) {
        Text("Scientific Calculator", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = expr,
            onValueChange = { expr = it },
            label = { Text("Expression (e.g. sqrt(144) + sin(30) * 10)") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calculator_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("+", "-", "*", "/", "^", "(", ")", "sqrt(", "sin(", "cos(", "tan(", "log(", "pi").forEach { token ->
                AssistChip(
                    onClick = { expr += token },
                    label = { Text(token) }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    viewModel.evaluateMath(expr)
                        .onSuccess {
                            resultText = it
                            errorText = null
                        }
                        .onFailure {
                            errorText = it.message
                            resultText = ""
                        }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("calculator_eval_button")
            ) {
                Text("Calculate")
            }
            OutlinedButton(
                onClick = {
                    expr = ""
                    resultText = ""
                    errorText = null
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Clear")
            }
        }
        if (resultText.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Result: $resultText", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
        if (!errorText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(errorText ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun NotesTab(viewModel: JarvisViewModel) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }

    val filtered = remember(notes, search) {
        if (search.isBlank()) notes
        else notes.filter {
            it.title.contains(search, ignoreCase = true) || it.content.contains(search, ignoreCase = true)
        }
    }

    JarvisGlassCard(highlightBorder = true) {
        Text("Create Note", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Note content") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = {
                if (title.isNotBlank() || content.isNotBlank()) {
                    viewModel.saveNote(title = title, content = content)
                    title = ""
                    content = ""
                }
            },
            modifier = Modifier.testTag("save_note_button")
        ) {
            Text("Save Note")
        }
    }

    OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        label = { Text("Search notes...") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    filtered.forEach { note ->
        JarvisGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    Text(note.content, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete note")
                }
            }
        }
    }
}

@Composable
private fun RemindersAndTimersTab(viewModel: JarvisViewModel) {
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    var reminderTitle by remember { mutableStateOf("") }
    var delayMins by remember { mutableStateOf("10") }
    var timerSeconds by remember { mutableStateOf("180") }
    var timerLabel by remember { mutableStateOf("Focus Session") }

    JarvisGlassCard(highlightBorder = true) {
        Text("Countdown Timer", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        val mins = timerState.remainingSeconds / 60
        val secs = timerState.remainingSeconds % 60
        Text(
            text = String.format("%02d:%02d", mins, secs) + if (timerState.isFinished) " (Finished!)" else "",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = timerLabel,
                onValueChange = { timerLabel = it },
                label = { Text("Label") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = timerSeconds,
                onValueChange = { timerSeconds = it.filter { c -> c.isDigit() } },
                label = { Text("Seconds") },
                singleLine = true,
                modifier = Modifier.width(110.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val secsVal = timerSeconds.toIntOrNull() ?: 60
                    viewModel.startTimer(secsVal, timerLabel)
                },
                modifier = Modifier.weight(1f)
            ) { Text("Start") }
            OutlinedButton(
                onClick = { if (timerState.isRunning) viewModel.pauseTimer() else viewModel.resumeTimer() },
                modifier = Modifier.weight(1f)
            ) { Text(if (timerState.isRunning) "Pause" else "Resume") }
            OutlinedButton(
                onClick = { viewModel.cancelTimer() },
                modifier = Modifier.weight(1f)
            ) { Text("Reset") }
        }
    }

    JarvisGlassCard {
        Text("Reminders & Notifications", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = reminderTitle,
                onValueChange = { reminderTitle = it },
                label = { Text("Reminder title") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = delayMins,
                onValueChange = { delayMins = it.filter { c -> c.isDigit() } },
                label = { Text("Mins") },
                singleLine = true,
                modifier = Modifier.width(86.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                if (reminderTitle.isNotBlank()) {
                    viewModel.addReminder(reminderTitle, delayMins.toIntOrNull() ?: 5)
                    reminderTitle = ""
                }
            }
        ) { Text("Schedule Reminder") }
    }

    reminders.forEach { r ->
        JarvisGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (r.isCompleted) "Completed" else "Scheduled",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = { viewModel.toggleReminder(r.id, !r.isCompleted) }) {
                        Icon(Icons.Default.Check, contentDescription = "Toggle reminder completed")
                    }
                    IconButton(onClick = { viewModel.deleteReminder(r.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete reminder")
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherTab(viewModel: JarvisViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val report by viewModel.weatherReport.collectAsStateWithLifecycle()
    val error by viewModel.weatherError.collectAsStateWithLifecycle()
    val loading by viewModel.weatherLoading.collectAsStateWithLifecycle()
    var cityInput by remember(settings.manualWeatherCity) { mutableStateOf(settings.manualWeatherCity) }

    JarvisGlassCard(highlightBorder = true) {
        Text("Live Weather (Open-Meteo API)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                label = { Text("City name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { viewModel.fetchWeather(cityInput) },
                modifier = Modifier.testTag("fetch_weather_button")
            ) {
                Text("Check")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        } else if (report != null) {
            val w = report!!
            Text(w.locationName, style = MaterialTheme.typography.titleLarge)
            Text(
                "${w.temperatureC}°C • ${w.conditionLabel}",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Humidity: ${w.humidityPercent}% • Wind: ${w.windKmh} km/h",
                style = MaterialTheme.typography.bodyMedium
            )
        } else if (!error.isNullOrBlank()) {
            Text(error ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        } else {
            Text(
                "Enter any city and tap Check to query live meteorological data.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslateStudyWritingTab(viewModel: JarvisViewModel) {
    val output by viewModel.smartToolOutput.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var targetLang by remember { mutableStateOf("Telugu") }

    FirebaseNoticeBanner()

    JarvisGlassCard(highlightBorder = true) {
        Text("Translator, Study & Writing Studio", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Enter text, topic, or draft request") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text("Target Translation Language:", style = MaterialTheme.typography.labelSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("English", "Hindi", "Telugu").forEach { lang ->
                AssistChip(
                    onClick = { targetLang = lang },
                    label = { Text(if (targetLang == lang) "✓ $lang" else lang) }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (input.isNotBlank()) viewModel.runSmartAiTool(SmartAiToolType.TRANSLATOR, input, targetLang) },
                modifier = Modifier.weight(1f)
            ) { Text("Translate") }
            OutlinedButton(
                onClick = { if (input.isNotBlank()) viewModel.runSmartAiTool(SmartAiToolType.STUDY, input) },
                modifier = Modifier.weight(1f)
            ) { Text("Study") }
            OutlinedButton(
                onClick = { if (input.isNotBlank()) viewModel.runSmartAiTool(SmartAiToolType.WRITING, input) },
                modifier = Modifier.weight(1f)
            ) { Text("Draft") }
        }
    }

    if (output.isNotBlank()) {
        JarvisGlassCard {
            Text(output, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun FileAssistantTab(viewModel: JarvisViewModel) {
    val docPreview by viewModel.documentPreview.collectAsStateWithLifecycle()
    val photoUri by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { viewModel.loadDocument(it) } }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> viewModel.setSelectedPhoto(uri) }

    JarvisGlassCard(highlightBorder = true) {
        Text("Zero-Permission File & Image Assistant", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Uses Android Storage Access Framework & Photo Picker with zero broad storage permissions.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { docPicker.launch(arrayOf("text/*", "application/json", "application/pdf")) },
                modifier = Modifier.weight(1f)
            ) { Text("Open Document") }
            OutlinedButton(
                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f)
            ) { Text("Pick Photo") }
        }
    }

    docPreview?.let { doc ->
        JarvisGlassCard {
            Text("${doc.displayName} (${doc.mimeType})", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(doc.textContent, style = MaterialTheme.typography.bodyMedium)
        }
    }

    photoUri?.let { uri ->
        JarvisGlassCard {
            Text("Selected Image Preview", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            AsyncImage(
                model = uri,
                contentDescription = "Selected image preview",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun DeviceDashboardTab(viewModel: JarvisViewModel) {
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()

    JarvisGlassCard(highlightBorder = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Real Device Hardware Telemetry", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { viewModel.refreshPermissionsAndTelemetry() }) {
                Text("Refresh")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text("Model: ${telemetry.manufacturer} ${telemetry.model}", style = MaterialTheme.typography.bodyLarge)
        Text("OS: Android ${telemetry.androidVersion} (API ${telemetry.sdkInt})", style = MaterialTheme.typography.bodyMedium)
        Text("CPU Architecture: ${telemetry.abi}", style = MaterialTheme.typography.bodyMedium)
        Text("Battery: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})", style = MaterialTheme.typography.bodyMedium)
        Text("Connectivity: ${telemetry.networkStatus}", style = MaterialTheme.typography.bodyMedium)
        Text("RAM: ${telemetry.availableRamMb} MB free / ${telemetry.totalRamMb} MB total", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Internal Storage: ${String.format("%.2f", telemetry.freeStorageGb)} GB free / ${String.format("%.2f", telemetry.totalStorageGb)} GB total",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
