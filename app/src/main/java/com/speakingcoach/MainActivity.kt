package com.speakingcoach

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.speakingcoach.analysis.SpeechMetrics
import com.speakingcoach.analysis.TranscriptAnalyzer
import com.speakingcoach.data.local.PracticeSessionEntity
import com.speakingcoach.data.local.SpeakingCoachDatabase
import com.speakingcoach.drill.RetryDrill
import com.speakingcoach.speech.SpeechRecognizerManager
import com.speakingcoach.speech.SpeechState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = SpeakingCoachDatabase.getInstance(applicationContext)
        val dao = db.practiceSessionDao()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SpeakingCoachApp(dao)
                }
            }
        }
    }
}

@Composable
fun SpeakingCoachApp(dao: com.speakingcoach.data.local.PracticeSessionDao) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val sessions by dao.getAllSessions().collectAsState(initial = emptyList())

    val dailyPrompt = "Explain a challenge you solved recently in 60 seconds."
    var lastTranscript by remember { mutableStateOf("") }
    var lastMetrics by remember { mutableStateOf<SpeechMetrics?>(null) }
    var lastSessionId by remember { mutableStateOf<Long?>(null) }
    var activeRetry by remember { mutableStateOf<RetryDrill?>(null) }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Speaking Coach", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Daily Drill", style = MaterialTheme.typography.labelLarge)
                        Text(dailyPrompt, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Button(
                    onClick = {
                        activeRetry = null
                        navController.navigate("recording")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Start 60s Practice")
                }
                OutlinedButton(
                    onClick = { navController.navigate("progress") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("View Progress (${sessions.size} sessions)")
                }
            }
        }

        composable("recording") {
            val context = LocalContext.current
            val manager = remember { SpeechRecognizerManager(context.applicationContext) }
            val speechState by manager.state.collectAsState()
            var startTimeMs by remember { mutableLongStateOf(0L) }
            var liveText by remember { mutableStateOf("") }

            var hasPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                )
            }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasPermission = granted
                if (granted) {
                    startTimeMs = System.currentTimeMillis()
                    manager.startListening()
                }
            }

            DisposableEffect(Unit) {
                onDispose { manager.destroy() }
            }

            LaunchedEffect(speechState) {
                when (val s = speechState) {
                    is SpeechState.PartialResult -> liveText = s.text
                    is SpeechState.FinalResult -> {
                        liveText = s.text
                        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1000L)
                        val metrics = TranscriptAnalyzer.analyze(s.text, elapsed)
                        lastTranscript = s.text
                        lastMetrics = metrics
                        scope.launch {
                            val id = dao.insertSession(
                                PracticeSessionEntity(
                                    prompt = activeRetry?.prompt ?: dailyPrompt,
                                    transcript = s.text,
                                    durationSeconds = metrics.durationSeconds,
                                    wordCount = metrics.wordCount,
                                    wordsPerMinute = metrics.wordsPerMinute,
                                    totalFillers = metrics.totalFillers,
                                    clarityScore = metrics.clarityScore,
                                    pacingLabel = metrics.pacingLabel,
                                    isRetry = activeRetry != null,
                                    retryOfSessionId = activeRetry?.parentSessionId
                                )
                            )
                            lastSessionId = id
                            navController.navigate("feedback") {
                                popUpTo("recording") { inclusive = true }
                            }
                        }
                    }
                    else -> {}
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (activeRetry != null) "Retry Drill" else "Practice Session",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(activeRetry?.prompt ?: dailyPrompt, style = MaterialTheme.typography.bodyMedium)
                activeRetry?.let {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Text("Focus: ${it.focusCue}", modifier = Modifier.padding(12.dp))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = liveText.ifBlank {
                        when (speechState) {
                            is SpeechState.Listening -> "Listening..."
                            is SpeechState.Error -> (speechState as SpeechState.Error).message
                            else -> "Tap Record and start speaking."
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.weight(1f))
                if (speechState is SpeechState.Listening || speechState is SpeechState.PartialResult) {
                    Button(onClick = { manager.stopListening() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Finish & Analyze")
                    }
                } else {
                    Button(
                        onClick = {
                            if (hasPermission) {
                                startTimeMs = System.currentTimeMillis()
                                manager.startListening()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Record")
                    }
                }
                TextButton(onClick = { navController.popBackStack() }) {
                    Text("Cancel")
                }
            }
        }

        composable("feedback") {
            val metrics = lastMetrics
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Feedback", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (metrics != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatBlock("Clarity", "${metrics.clarityScore}/100")
                            StatBlock("Pace", "${metrics.wordsPerMinute} WPM")
                            StatBlock("Fillers", "${metrics.totalFillers}")
                        }
                    }
                    Text("Tips:", style = MaterialTheme.typography.titleMedium)
                    metrics.feedbackTips.forEach { tip ->
                        Text("• $tip", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("You said:", style = MaterialTheme.typography.titleMedium)
                    Text(lastTranscript, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        val cue = metrics?.feedbackTips?.firstOrNull() ?: "Speak clearly and steadily."
                        activeRetry = RetryDrill(
                            parentSessionId = lastSessionId ?: 0L,
                            prompt = dailyPrompt,
                            focusCue = cue
                        )
                        navController.navigate("recording")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Retry This Drill")
                }
                OutlinedButton(
                    onClick = { navController.popBackStack("home", inclusive = false) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Home")
                }
            }
        }

        composable("progress") {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Progress", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (sessions.isEmpty()) {
                    Text("No sessions yet. Complete a practice drill to track your stats!")
                } else {
                    val avgClarity = sessions.map { it.clarityScore }.average().toInt()
                    Text("Average Clarity: $avgClarity / 100", style = MaterialTheme.typography.titleMedium)
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sessions) { session ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Score: ${session.clarityScore} | ${session.wordsPerMinute} WPM | Fillers: ${session.totalFillers}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(session.transcript, maxLines = 2, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back")
                }
            }
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
