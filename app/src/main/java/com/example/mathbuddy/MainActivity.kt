package com.example.mathbuddy

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

// Kid-friendly vibrant palette
private val SkyBlueBgTop = Color(0xFFE3F2FD)
private val SkyBlueBgBottom = Color(0xFFFFF8E1)
private val PrimaryRoyal = Color(0xFF1E88E5)
private val AccentOrange = Color(0xFFFF8F00)
private val SuccessGreen = Color(0xFF2E7D32)
private val SuccessLight = Color(0xFFE8F5E9)
private val RetryAmber = Color(0xFFEF6C00)
private val RetryLight = Color(0xFFFFF3E0)
private val ListeningRed = Color(0xFFE53935)

private val MathBuddyColorScheme = lightColorScheme(
    primary = PrimaryRoyal,
    secondary = AccentOrange,
    background = SkyBlueBgTop,
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFF1A237E),
    onSurface = Color(0xFF1A237E)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = MathBuddyColorScheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MathBuddyApp()
                }
            }
        }
    }
}

@Composable
fun MathBuddyApp(viewModel: MultiplicationViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var isPermanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasAudioPermission = isGranted
        if (!isGranted) {
            val activity = context as? ComponentActivity
            isPermanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.RECORD_AUDIO
                )
        }
    }

    // Re-check permission if user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                hasAudioPermission = granted
                if (granted) isPermanentlyDenied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasAudioPermission) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (hasAudioPermission) {
        LaunchedEffect(Unit) {
            viewModel.onPermissionGranted()
        }
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        MultiplicationPracticeScreen(
            uiState = uiState,
            onRepeatClick = { viewModel.repeatQuestion() },
            onNextClick = { viewModel.nextQuestion() }
        )
    } else {
        MicrophonePermissionScreen(
            isPermanentlyDenied = isPermanentlyDenied,
            onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
    }
}

@Composable
fun MicrophonePermissionScreen(
    isPermanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SkyBlueBgTop, SkyBlueBgBottom)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(PrimaryRoyal.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Microphone",
                        tint = PrimaryRoyal,
                        modifier = Modifier.size(52.dp)
                    )
                }

                Text(
                    text = "Let's Use Your Voice!",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1A237E),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "MathBuddy needs the microphone so you can speak your answers out loud!\n\nWe never save any recordings.",
                    fontSize = 18.sp,
                    lineHeight = 26.sp,
                    color = Color(0xFF37474F),
                    textAlign = TextAlign.Center
                )

                Button(
                    onClick = if (isPermanentlyDenied) onOpenSettings else onRequestPermission,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Text(
                      text = if (isPermanentlyDenied) "Open Settings" else "Turn On Microphone",
                      fontSize = 20.sp,
                      fontWeight = FontWeight.Bold
                    )
                   }
           }
       }
   }
}
@Composable
fun MultiplicationPracticeScreen(
    uiState: MultiplicationUiState,
    onRepeatClick: () -> Unit,
    onNextClick: () -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SkyBlueBgTop, SkyBlueBgBottom)))
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header: Title & Star Score Badge
            TopScoreHeader(
                score = uiState.score,
                questionsAttempted = uiState.questionsAttempted
            )

            // Center Equation Card
            EquationCard(uiState = uiState)

            // Dynamic Status Indicator (Speaking / Listening / Processing / Result)
            VoiceStatusIndicator(stage = uiState.stage)

            // Bottom Kid-Friendly Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedButton(
                    onClick = onRepeatClick,
                    shape = RoundedCornerShape(22.dp),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(width = 2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(68.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Repeat Question",
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Repeat",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onNextClick,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryRoyal),
                    modifier = Modifier
                        .weight(1f)
                        .height(68.dp)
                ) {
                    Text(
                        text = "Next",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next Question",
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopScoreHeader(score: Int, questionsAttempted: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "MathBuddy",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = PrimaryRoyal
        )

        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Stars",
                    tint = AccentOrange,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$score / $questionsAttempted",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A237E)
                )
            }
        }
    }
}

@Composable
private fun EquationCard(uiState: MultiplicationUiState) {
    val resultStage = uiState.stage as? PracticeStage.ShowingResult
    val cardBgColor = when {
        resultStage == null -> Color.White
        resultStage.isCorrect -> SuccessLight
        else -> RetryLight
    }
    val borderColor = when {
        resultStage == null -> PrimaryRoyal.copy(alpha = 0.25f)
        resultStage.isCorrect -> SuccessGreen
        else -> RetryAmber
    }

    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(4.dp, borderColor, RoundedCornerShape(32.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Table of ${uiState.question.multiplicand}",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryRoyal,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PrimaryRoyal.copy(alpha = 0.1f))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            // Large, clear multiplication equation
            val answerDisplay = if (resultStage != null) {
                uiState.question.product.toString()
            } else {
                "?"
            }

            Text(
                text = "${uiState.question.multiplicand} × ${uiState.question.multiplier} = $answerDisplay",
                fontSize = 54.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1A237E),
                textAlign = TextAlign.Center,
                letterSpacing = 2.sp
            )

            // Result Feedback Banner
            if (resultStage != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    if (resultStage.isCorrect) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Correct",
                            tint = SuccessGreen,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Awesome! Right Answer!",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen
                        )
                    } else {
                        val heardLabel = resultStage.spokenText?.let { "You said \"$it\". " } ?: ""
                        Text(
                            text = "${heardLabel}Answer is ${uiState.question.product}!",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = RetryAmber,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceStatusIndicator(stage: PracticeStage) {
    val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    AnimatedContent(
        targetState = stage,
        label = "stageTransition"
    ) { currentStage ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(140.dp)
        ) {
            when (currentStage) {
                is PracticeStage.SpeakingQuestion -> {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(PrimaryRoyal),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = "Speaking Question",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    Text(
                        text = "Listen carefully...",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryRoyal
                    )
                }

                is PracticeStage.Listening -> {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
.scale(pulseScale)
.clip(CircleShape)
.background(ListeningRed),
contentAlignment = Alignment.Center
) {
Icon(
imageVector = Icons.Rounded.Mic,
contentDescription = "Listening for Answer",
tint = Color.White,
modifier = Modifier.size(44.dp)
)
}
Text(
text = "Your turn! Say the answer...",
fontSize = 22.sp,
fontWeight = FontWeight.Bold,
color = ListeningRed
)
}
is PracticeStage.Processing -> {
Box(
modifier = Modifier
.size(84.dp)
.clip(CircleShape)
.background(AccentOrange.copy(alpha = 0.15f)),
contentAlignment = Alignment.Center
) {
CircularProgressIndicator(
color = AccentOrange,
strokeWidth = 5.dp,
modifier = Modifier.size(44.dp)
)
}
Text(
text = "Checking your answer...",
fontSize = 22.sp,
fontWeight = FontWeight.Bold,
color = AccentOrange
)
}
is PracticeStage.ShowingResult -> {
Box(
modifier = Modifier
.size(84.dp)
.clip(CircleShape)
.background(if (currentStage.isCorrect) SuccessGreen else AccentOrange),
contentAlignment = Alignment.Center
) {
Icon(
imageVector = if (currentStage.isCorrect) Icons.Rounded.Star else Icons.Rounded.VolumeUp,
contentDescription = "Result",
tint = Color.White,
modifier = Modifier.size(44.dp)
)
}
Text(
text = if (currentStage.isCorrect) "Great job!" else "Let's learn together!",
fontSize = 22.sp,
fontWeight = FontWeight.Bold,
color = if (currentStage.isCorrect) SuccessGreen else RetryAmber
)
}
}
}
}
}
