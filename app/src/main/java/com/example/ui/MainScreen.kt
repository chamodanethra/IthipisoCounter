package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.NanoModelStatus
import com.example.data.ChantSession
import com.example.data.DetectionEngineMode
import com.example.data.SettingsRepository
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: ChantViewModel) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Observe state from ViewModel
    val isChanting by viewModel.isChanting.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val partialText by viewModel.partialText.collectAsStateWithLifecycle()
    val currentCount by viewModel.currentCount.collectAsStateWithLifecycle()
    val targetCount by viewModel.targetCount.collectAsStateWithLifecycle()
    val matchedSlots by viewModel.matchedSlots.collectAsStateWithLifecycle()
    val durationSeconds by viewModel.durationSeconds.collectAsStateWithLifecycle()

    val allSessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val todayTotalCount by viewModel.todayTotalCount.collectAsStateWithLifecycle()

    val minRequiredMatches by viewModel.minRequiredMatches.collectAsStateWithLifecycle()
    val cooldownSeconds by viewModel.cooldownSeconds.collectAsStateWithLifecycle()
    val recognitionLanguage by viewModel.recognitionLanguage.collectAsStateWithLifecycle()
    val detectionEngine by viewModel.detectionEngine.collectAsStateWithLifecycle()
    val activeStackLabel by viewModel.activeStackLabel.collectAsStateWithLifecycle()
    val nanoModelStatus by viewModel.nanoModelStatus.collectAsStateWithLifecycle()

    // Screen sheets/dialog state
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var noteInput by remember { mutableStateOf("") }

    // Audio recording permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startSession()
        } else {
            Toast.makeText(
                context,
                "Microphone permission is required to listen and count your chanting live.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(CalmBackground)
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Serene App Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "DAILY RITUAL",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            letterSpacing = 2.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Ithipiso Chant",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = TextWhite
                        )
                    }

                    Row {
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(CalmSurfaceVariant)
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Calibration Settings",
                                tint = TextWhite
                            )
                        }
                    }
                }
            }

            // 2. Serene Hero Banner Image (16:9 aspect ratio, beautifully styled)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CalmSurface)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_serene_lotus),
                            contentDescription = "Serene Golden Lotus Background",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Daily Buddhist Ritual",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextGold
                            )
                            Text(
                                text = "Say the verse $targetCount times, cultivating infinite wisdom.",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // 3. Today's Cumulative Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CalmSurface),
                    border = borderAccent()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TODAY'S DEVOTION",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextMuted,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$todayTotalCount / $targetCount repetitions",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextWhite
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val progress = if (targetCount > 0) todayTotalCount.toFloat() / targetCount else 0f
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = LotusGold,
                                trackColor = CalmAccent
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(if (todayTotalCount >= targetCount) LotusGreen.copy(alpha = 0.15f) else LotusGold.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (todayTotalCount >= targetCount) Icons.Default.CheckCircle else Icons.Default.AutoAwesome,
                                contentDescription = "Goal Status",
                                tint = if (todayTotalCount >= targetCount) LotusGreen else LotusGold,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }

            // Ithipiso Reference Verse Card (Offline practice support)
            item {
                var isExpanded by remember { mutableStateOf(true) }
                var showSinhalaLyrics by remember { mutableStateOf(true) }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isExpanded = !isExpanded },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CalmSurface),
                    border = borderAccent()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Book,
                                    contentDescription = "Verse Lyrics Guide",
                                    tint = LotusGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Full Verse Lyric Guideline",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextWhite
                                )
                            }
                            Text(
                                text = if (isExpanded) "Hide Guide" else "Show Guide",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LotusGold
                            )
                        }
                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(12.dp))
                            // Small tabs to select Language view
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CalmBackground)
                                    .padding(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (showSinhalaLyrics) LotusGold else Color.Transparent)
                                        .clickable { showSinhalaLyrics = true }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "සිංහල (Sinhala)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (showSinhalaLyrics) TextWhite else TextMuted
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (!showSinhalaLyrics) LotusGold else Color.Transparent)
                                        .clickable { showSinhalaLyrics = false }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "English Transliteration",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!showSinhalaLyrics) TextWhite else TextMuted
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            val linesSinhala = listOf(
                                "1. ඉතිපි සෝ භගවා" to "line1",
                                "2. අරහං සම්මා සම්බුද්ධෝ" to "line2",
                                "3. විජ්ජාචරණ සම්පන්නෝ" to "line3",
                                "4. සුගතෝ ලෝකවිදූ" to "line4",
                                "5. අනුත්තරෝ පුරිසධම්ම සාරථි" to "line5",
                                "6. සත්ථා දේව මනුස්සානං" to "line6",
                                "7. බුද්ධෝ භගවාති" to "line7"
                            )

                            val linesEnglish = listOf(
                                "1. Ithipi soo bhagavaa" to "line1",
                                "2. Arahan sammaa sambudhdhoo" to "line2",
                                "3. Wijjaacharana sampannoo" to "line3",
                                "4. Sugathoo lookavidhuu" to "line4",
                                "5. Anuththaroo purisadhamma saarathi" to "line5",
                                "6. Saththaa dheava manussaanan" to "line6",
                                "7. Budhdhoe bhagawaathi" to "line7"
                            )

                            val linesToRender = if (showSinhalaLyrics) linesSinhala else linesEnglish
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                linesToRender.forEach { (lyricText, slotId) ->
                                    val isMatched = slotId in matchedSlots
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isMatched) LotusGold.copy(alpha = 0.12f) else Color.Transparent)
                                            .border(
                                                width = 1.dp,
                                                color = if (isMatched) LotusGold.copy(alpha = 0.4f) else Color.Transparent,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(if (isMatched) LotusGold else Color.Transparent)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (isMatched) LotusGold else TextMuted.copy(alpha = 0.5f),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isMatched) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Matched",
                                                    tint = TextWhite,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = lyricText,
                                            fontSize = 14.sp,
                                            fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isMatched) LotusGold else TextWhite.copy(alpha = 0.75f),
                                            fontStyle = if (showSinhalaLyrics) FontStyle.Normal else FontStyle.Italic
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Reactive Counting Core Area
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = CalmSurface),
                    border = if (isChanting) borderHighlight() else borderAccent()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Live Session Stats row (Timer & Goal)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = "Session Timer",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = formatDuration(durationSeconds),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextWhite
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CalmBackground)
                                    .border(1.dp, CalmAccent, RoundedCornerShape(10.dp))
                                    .clickable { showTargetDialog = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("edit_target_pill"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Target: ",
                                    fontSize = 12.sp,
                                    color = TextMuted
                                )
                                Text(
                                    text = "$targetCount",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextGold
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Configure Target Count",
                                    tint = TextGold,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Active On-Device / Cloud Stack Badge
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(CalmBackground)
                                .border(1.dp, CalmAccent, RoundedCornerShape(20.dp))
                                .clickable { showSettingsDialog = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("active_engine_badge"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (detectionEngine == DetectionEngineMode.GEMINI_CLOUD) Icons.Default.Cloud else Icons.Default.Memory,
                                contentDescription = "Active AI Engine",
                                tint = TextGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeStackLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextMuted
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 1. Concentric Ripple Ring & Bold Typography Counter
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { viewModel.decrementCountManually() },
                                    modifier = Modifier
                                        .size(56.dp)
                                        .testTag("decrement_count_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Remove,
                                        contentDescription = "Decrement",
                                        tint = TextMuted,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                val isFourPlusDigits = targetCount >= 1000 || currentCount >= 1000
                                val displayCount = String.format(
                                    Locale.getDefault(),
                                    if (isFourPlusDigits) "%04d" else "%03d",
                                    currentCount
                                )
                                Text(
                                    text = displayCount,
                                    fontSize = if (currentCount >= 10_000) 64.sp else if (isFourPlusDigits) 78.sp else 104.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextWhite,
                                    letterSpacing = (-2).sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .testTag("current_count_display")
                                )
                                IconButton(
                                    onClick = { viewModel.incrementCountManually() },
                                    modifier = Modifier
                                        .size(56.dp)
                                        .testTag("increment_count_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Increment",
                                        tint = TextMuted,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showTargetDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .testTag("target_count_display"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OF",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextMuted,
                                    letterSpacing = 1.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$targetCount",
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextGold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // Live Recognition Visualizer Bars (Tailored to match template)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            // Scale height based on live rms sound level
                            val normalizedRms = (rmsLevel.coerceIn(0f, 15f) / 15f)
                            val activeState = isChanting
                            
                            val baseHeights = listOf(14.dp, 28.dp, 44.dp, 22.dp, 38.dp, 16.dp)
                            val extraHeights = listOf(20.dp, 32.dp, 38.dp, 26.dp, 34.dp, 22.dp)
                            
                            baseHeights.forEachIndexed { index, base ->
                                val targetHeight = if (activeState) {
                                    base + (extraHeights[index] * normalizedRms)
                                } else {
                                    8.dp
                                }
                                val animatedHeight by animateDpAsState(
                                    targetValue = targetHeight,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessLow
                                    ),
                                    label = "bar_height_$index"
                                )
                                
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .width(6.dp)
                                        .height(animatedHeight)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            if (index % 3 == 2) TextWhite else LotusGold
                                        )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Live Speech Output Text Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CalmBackground)
                                .border(1.dp, CalmAccent, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (partialText.isEmpty()) {
                                Text(
                                    text = if (isChanting) "Listening for your voice... Chime will play on match." else "Microphone inactive. Tap 'Start Listening' below.",
                                    fontSize = 12.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Text(
                                    text = "\"$partialText\"",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = LotusGold,
                                    maxLines = 2,
                                    fontStyle = FontStyle.Italic,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Control buttons panel (Tailored to match template footer)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Reset Session Count Button
                            IconButton(
                                onClick = { viewModel.resetSession() },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(CalmBackground)
                                    .border(1.dp, CalmAccent, CircleShape)
                                    .testTag("reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reset Session Count",
                                    tint = TextWhite
                                )
                            }

                            // Primary Play / Pause Button (LISTENING style)
                            Button(
                                onClick = {
                                    if (isChanting) {
                                        viewModel.pauseSession()
                                    } else {
                                        val hasPermission = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED

                                        if (hasPermission) {
                                            viewModel.startSession()
                                        } else {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .height(60.dp)
                                    .width(180.dp)
                                    .testTag("toggle_listening_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TextWhite,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(30.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isChanting) {
                                        // Pulse indicator mimicking the HTML red animate-pulse dot
                                        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                                        val pulseAlpha by infiniteTransition.animateFloat(
                                            initialValue = 0.4f,
                                            targetValue = 1.0f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(800, easing = LinearEasing),
                                                repeatMode = RepeatMode.Reverse
                                            ),
                                            label = "pulse_alpha"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE74C3C).copy(alpha = pulseAlpha))
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "LISTENING",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            letterSpacing = 1.sp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Mic,
                                            contentDescription = "Start Chanting",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "START CHANT",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                }
                            }

                            // Save Session Button
                            IconButton(
                                onClick = { 
                                    if (currentCount > 0 || durationSeconds > 3) {
                                        noteInput = ""
                                        showSaveDialog = true 
                                    } else {
                                        Toast.makeText(context, "Start chanting to collect repetitions first.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(CalmBackground)
                                    .border(1.dp, CalmAccent, CircleShape)
                                    .testTag("save_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = "Save Progress",
                                    tint = TextWhite
                                )
                            }
                        }
                    }
                }
            }

            // 5. Historic Ritual Log Section (List of saved chants)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Devotion Log",
                            tint = LotusGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Historic Devotion Logs",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                    }

                    Text(
                        text = "${allSessions.size} sessions recorded",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
            }

            if (allSessions.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Book,
                                contentDescription = "Empty History",
                                tint = CalmAccent,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Your daily spiritual path begins here. Perform and save your first session to build your record.",
                                fontSize = 12.sp,
                                color = TextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            } else {
                items(allSessions) { session ->
                    HistoryItemCard(
                        session = session,
                        onDelete = { viewModel.deleteSession(session) }
                    )
                }
            }

            // Margin space at the bottom to avoid notch clipping
            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // --- DIALOG: Save Session Dialog ---
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = {
                Text(
                    text = "Save Spiritual Practice",
                    color = TextGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column {
                    Text(
                        text = "You are saving your ritual of $currentCount repetitions completed in ${formatDuration(durationSeconds)}.",
                        fontSize = 13.sp,
                        color = TextWhite,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Notes (e.g. focused, peaceful, morning chant)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_notes_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LotusGold,
                            unfocusedBorderColor = CalmAccent,
                            focusedTextColor = TextWhite,
                            unfocusedTextColor = TextWhite,
                            focusedContainerColor = CalmBackground,
                            unfocusedContainerColor = CalmBackground
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSession(noteInput)
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LotusGold, contentColor = TextWhite)
                ) {
                    Text("Record", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Discard", color = TextMuted)
                }
            },
            containerColor = CalmSurface
        )
    }

    // --- DIALOG: Quick Target Count Configuration Dialog ---
    if (showTargetDialog) {
        var quickTargetInput by remember(targetCount) { mutableStateOf(targetCount.toString()) }
        val parsedQuickTarget = quickTargetInput.toIntOrNull()
        val isQuickTargetValid = parsedQuickTarget != null &&
            parsedQuickTarget in SettingsRepository.MIN_TARGET_COUNT..SettingsRepository.MAX_TARGET_COUNT

        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = "Target Repetitions",
                        tint = TextGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Configure Target Count",
                        color = TextGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Set your custom chant repetition goal (1 to 100,000) or choose a preset.",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                    OutlinedTextField(
                        value = quickTargetInput,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() } && input.length <= 6) {
                                quickTargetInput = input
                            }
                        },
                        label = { Text("Target Repetitions") },
                        placeholder = { Text("1048") },
                        isError = quickTargetInput.isNotEmpty() && !isQuickTargetValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_target_input"),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (isQuickTargetValid && parsedQuickTarget != null) {
                                    viewModel.updateTarget(parsedQuickTarget)
                                    showTargetDialog = false
                                }
                                keyboardController?.hide()
                            }
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LotusGold,
                            unfocusedBorderColor = CalmAccent,
                            focusedTextColor = TextWhite,
                            unfocusedTextColor = TextWhite,
                            focusedContainerColor = CalmBackground,
                            unfocusedContainerColor = CalmBackground
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(108, 500, 1048, 2000).forEach { preset ->
                            val isSelected = quickTargetInput == preset.toString()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) TextWhite else CalmBackground)
                                    .border(
                                        1.dp,
                                        if (isSelected) TextWhite else CalmAccent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { quickTargetInput = preset.toString() }
                                    .padding(vertical = 8.dp)
                                    .testTag("quick_preset_$preset"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$preset",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) CalmSurface else TextWhite
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isQuickTargetValid && parsedQuickTarget != null) {
                            viewModel.updateTarget(parsedQuickTarget)
                            showTargetDialog = false
                        }
                    },
                    enabled = isQuickTargetValid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextWhite,
                        contentColor = CalmSurface
                    ),
                    modifier = Modifier.testTag("save_quick_target_button")
                ) {
                    Text("Save Goal", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTargetDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            },
            containerColor = CalmSurface
        )
    }

    // --- DIALOG: Calibration Settings Dialog ---
    if (showSettingsDialog) {
        var tempMatches by remember { mutableStateOf(minRequiredMatches.toFloat()) }
        var tempCooldown by remember { mutableStateOf(cooldownSeconds.toFloat().coerceIn(4f, 30f)) }
        var tempTargetInput by remember { mutableStateOf(targetCount.toString()) }
        var tempLang by remember { mutableStateOf(recognitionLanguage) }
        var tempEngine by remember { mutableStateOf(detectionEngine) }

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Calibration Settings",
                        tint = TextGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Recognizer & AI Settings",
                        color = TextGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Configure your target goal, on-device AI stack, and speech recognition calibration.",
                        fontSize = 12.sp,
                        color = TextMuted
                    )

                    // 1. Target Repetitions Field + Quick Presets
                    Column {
                        Text(
                            text = "Daily Repetition Goal (1 - 100,000)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = tempTargetInput,
                            onValueChange = { input ->
                                if (input.all { it.isDigit() } && input.length <= 6) {
                                    tempTargetInput = input
                                }
                            },
                            placeholder = { Text("1048") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_target_input"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LotusGold,
                                unfocusedBorderColor = CalmAccent,
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite,
                                focusedContainerColor = CalmBackground,
                                unfocusedContainerColor = CalmBackground
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(108, 500, 1048, 2000).forEach { preset ->
                                val selected = tempTargetInput == preset.toString()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) TextWhite else CalmBackground)
                                        .border(
                                            1.dp,
                                            if (selected) TextWhite else CalmAccent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { tempTargetInput = preset.toString() }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$preset",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) CalmSurface else TextWhite
                                    )
                                }
                            }
                        }
                    }

                    // 2. Minimum matches slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Min Verse Line Matches: ${tempMatches.toInt()} / 7",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextWhite
                            )
                        }
                        Text(
                            text = "A chant repetition triggers a count if at least this many lines match.",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Slider(
                            value = tempMatches,
                            onValueChange = { tempMatches = it },
                            valueRange = 2f..7f,
                            steps = 4,
                            colors = SliderDefaults.colors(
                                thumbColor = TextWhite,
                                activeTrackColor = TextGold,
                                inactiveTrackColor = CalmAccent
                            )
                        )
                    }

                    // 3. Cooldown slider (supports quick ~5-6s pacing up to 30s)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Debounce Cooldown: ${tempCooldown.toInt()} seconds",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextWhite
                            )
                        }
                        Text(
                            text = "Minimum gap between counts to prevent accidental double-counting.",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Slider(
                            value = tempCooldown,
                            onValueChange = { tempCooldown = it },
                            valueRange = 4f..30f,
                            steps = 25,
                            colors = SliderDefaults.colors(
                                thumbColor = TextWhite,
                                activeTrackColor = TextGold,
                                inactiveTrackColor = CalmAccent
                            )
                        )
                    }

                    // 4. Speech Recognition Language Mode
                    Column {
                        Text(
                            text = "Chant Recognition Accent / Language",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                        Text(
                            text = "Uses Android On-Device SpeechRecognizer when the language pack is installed.",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { tempLang = "en-US" },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (tempLang == "en-US") TextWhite else CalmSurface,
                                    contentColor = if (tempLang == "en-US") CalmSurface else TextMuted
                                ),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (tempLang == "en-US") TextWhite else CalmAccent),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                Text("Pali / English", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { tempLang = "si-LK" },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (tempLang == "si-LK") TextWhite else CalmSurface,
                                    contentColor = if (tempLang == "si-LK") CalmSurface else TextMuted
                                ),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (tempLang == "si-LK") TextWhite else CalmAccent),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                Text("සිංහල (Sinhala)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 5. Upgraded AI & On-Device Detection Engine
                    Column {
                        Text(
                            text = "Chant Detection Engine",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite
                        )
                        Text(
                            text = "Nano Hybrid pairs Android On-Device ASR with Gemini Nano (AICore). Gemini 4 Cloud streams audio to Gemini 4 Hydrogen with 3.5 Flash-Lite failover.",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val engineOptions = listOf(
                                Triple(
                                    DetectionEngineMode.ON_DEVICE_HYBRID,
                                    "On-Device ASR + Gemini Nano",
                                    "Private local verification via Android AICore"
                                ),
                                Triple(
                                    DetectionEngineMode.ON_DEVICE_FAST,
                                    "On-Device ASR (Fast Fuzzy)",
                                    "Ultra-low latency local keyword & phonetic matcher"
                                ),
                                Triple(
                                    DetectionEngineMode.GEMINI_CLOUD,
                                    "Gemini 4 Hydrogen Cloud",
                                    "Multimodal audio streaming (requires internet & key)"
                                )
                            )
                            engineOptions.forEach { (mode, title, subtitle) ->
                                val selected = tempEngine == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) TextWhite else CalmBackground)
                                        .border(
                                            1.dp,
                                            if (selected) TextWhite else CalmAccent,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { tempEngine = mode }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("engine_option_${mode.storageValue}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) CalmSurface else TextWhite
                                        )
                                        Text(
                                            text = subtitle,
                                            fontSize = 10.sp,
                                            color = if (selected) CalmSurface.copy(alpha = 0.8f) else TextMuted
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = LotusGold,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Live Gemini Nano On-Device Model Status Card
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CalmBackground)
                                .border(1.dp, CalmAccent, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            when (val status = nanoModelStatus) {
                                NanoModelStatus.Available -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = "Gemini Nano Ready",
                                            tint = LotusGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Gemini Nano (AICore) ready on-device",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = LotusGreen
                                        )
                                    }
                                }
                                NanoModelStatus.Downloadable -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Gemini Nano available to download",
                                            fontSize = 11.sp,
                                            color = TextWhite,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = { viewModel.downloadNanoModel() },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TextWhite,
                                                contentColor = CalmSurface
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.testTag("download_nano_button")
                                        ) {
                                            Text("Download", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                is NanoModelStatus.Downloading -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = TextGold
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val mb = status.bytesDownloaded / (1024 * 1024)
                                        Text(
                                            text = if (mb > 0) "Downloading Gemini Nano (${mb}MB)..." else "Downloading Gemini Nano...",
                                            fontSize = 11.sp,
                                            color = TextMuted
                                        )
                                    }
                                }
                                NanoModelStatus.Checking -> {
                                    Text(
                                        text = "Checking Android AICore / Gemini Nano status...",
                                        fontSize = 11.sp,
                                        color = TextMuted
                                    )
                                }
                                is NanoModelStatus.Unavailable -> {
                                    Text(
                                        text = "On-device Gemini Nano unavailable (${status.reason}). Using fuzzy phonetic matcher automatically.",
                                        fontSize = 11.sp,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedTarget = tempTargetInput.toIntOrNull() ?: SettingsRepository.DEFAULT_TARGET_COUNT
                        viewModel.updateTarget(parsedTarget)
                        viewModel.updateCalibration(tempMatches.toInt(), tempCooldown.toInt())
                        viewModel.updateRecognitionLanguage(tempLang)
                        viewModel.updateDetectionEngine(tempEngine)
                        showSettingsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = CalmSurface),
                    modifier = Modifier.testTag("apply_settings_button")
                ) {
                    Text("Apply Settings", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            },
            containerColor = CalmSurface
        )
    }
}

@Composable
fun ChantChip(label: String, isMatched: Boolean) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isMatched) LotusGold.copy(alpha = 0.25f) else CalmBackground,
        animationSpec = tween(300),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isMatched) LotusGold else CalmAccent,
        animationSpec = tween(300),
        label = "chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (isMatched) LotusGold else TextMuted,
        animationSpec = tween(300),
        label = "chip_text"
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Normal,
            color = textColor
        )
    }
}

@Composable
fun HistoryItemCard(session: ChantSession, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CalmSurface),
        border = borderAccent()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatDate(session.timestamp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    if (session.countCompleted >= session.targetCount) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(LotusGreen.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "COMPLETE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = LotusGreen
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Count: ${session.countCompleted} / ${session.targetCount}",
                        fontSize = 12.sp,
                        color = TextGold
                    )
                    Text(
                        text = "Time: ${formatDuration(session.durationSeconds)}",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }

                if (session.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Notes: \"${session.notes}\"",
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        color = TextMuted,
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CalmBackground)
                    .testTag("delete_history_item_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Session Log",
                    tint = LotusCopper,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// Border styling helpers
@Composable
fun borderAccent(): BorderStroke {
    return BorderStroke(1.dp, Brush.linearGradient(listOf(CalmAccent, CalmAccent)))
}

@Composable
fun borderHighlight(): BorderStroke {
    return BorderStroke(1.5.dp, Brush.linearGradient(listOf(LotusGold, LotusAmber)))
}

// Utility formatting functions
fun formatDuration(seconds: Int): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }
}

fun formatDate(timestamp: Long): String {
    val date = Date(timestamp)
    val sdf = SimpleDateFormat("MMM d, yyyy - hh:mm a", Locale.getDefault())
    return sdf.format(date)
}
