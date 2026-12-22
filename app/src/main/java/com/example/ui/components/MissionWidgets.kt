package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.MathDifficulty
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.StatusSuccess
import kotlinx.coroutines.delay
import kotlin.random.Random

private val typingPhrases = listOf(
    "आज एक नया और सुंदर दिन है",
    "मैं समय पर उठकर अपने लक्ष्य पाता हूँ",
    "प्रभात की किरण नई ऊर्जा लाती है",
    "मेहनत और अनुशासन से सफलता मिलती है"
)

@Composable
fun MathMissionCard(
    difficulty: MathDifficulty,
    totalProblems: Int,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    var solved by remember { mutableIntStateOf(0) }
    var problemSeed by remember { mutableIntStateOf(0) }
    var answerInput by remember { mutableStateOf("") }
    var showWrong by remember { mutableStateOf(false) }

    val (questionText, expectedAnswer) = remember(difficulty, problemSeed) {
        when (difficulty) {
            MathDifficulty.EASY -> {
                val a = Random.nextInt(4, 19)
                val b = Random.nextInt(3, 15)
                "$a + $b = ?" to (a + b)
            }
            MathDifficulty.MEDIUM -> {
                val a = Random.nextInt(15, 59)
                val b = Random.nextInt(11, 45)
                if (Random.nextBoolean()) {
                    "$a + $b = ?" to (a + b)
                } else {
                    val hi = maxOf(a, b)
                    val lo = minOf(a, b)
                    "$hi - $lo = ?" to (hi - lo)
                }
            }
            MathDifficulty.HARD -> {
                val a = Random.nextInt(6, 14)
                val b = Random.nextInt(4, 12)
                val c = Random.nextInt(5, 25)
                "($a × $b) + $c = ?" to (a * b + c)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC12192D)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "गणित पहेली (${solved + 1}/$totalProblems)",
                style = MaterialTheme.typography.titleMedium,
                color = DawnAmber
            )
            LinearProgressIndicator(
                progress = { solved.toFloat() / totalProblems.coerceAtLeast(1) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = DawnAmber,
                trackColor = Color.White.copy(alpha = 0.15f)
            )
            Text(
                text = questionText,
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = answerInput,
                onValueChange = {
                    answerInput = it.filter { ch -> ch.isDigit() || ch == '-' }
                    showWrong = false
                },
                label = { Text("उत्तर लिखें") },
                singleLine = true,
                isError = showWrong,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = DawnAmber,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                    focusedLabelColor = DawnAmber,
                    unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
                    cursorColor = DawnAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("math_mission_input")
            )
            if (showWrong) {
                Text(
                    text = "गलत उत्तर, कृपया फिर से प्रयास करें!",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = {
                    val userVal = answerInput.trim().toIntOrNull()
                    if (userVal == expectedAnswer) {
                        val nextSolved = solved + 1
                        if (nextSolved >= totalProblems) {
                            onCompleted()
                        } else {
                            solved = nextSolved
                            problemSeed++
                            answerInput = ""
                            showWrong = false
                        }
                    } else {
                        showWrong = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DawnAmber, contentColor = Color(0xFF2B1700)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("math_mission_submit")
            ) {
                Text("जाँचें", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun ShakeMissionCard(
    currentShakes: Int,
    targetShakes: Int,
    onManualShake: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC12192D)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(DawnAmber.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = "फ़ोन हिलाएँ",
                    tint = DawnAmber,
                    modifier = Modifier.size(38.dp)
                )
            }
            Text(
                text = "फ़ोन को हिलाएँ",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Text(
                text = "$currentShakes / $targetShakes बार",
                style = MaterialTheme.typography.displayMedium,
                color = DawnAmber,
                fontWeight = FontWeight.Bold
            )
            LinearProgressIndicator(
                progress = { (currentShakes.toFloat() / targetShakes.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = DawnAmber,
                trackColor = Color.White.copy(alpha = 0.15f)
            )
            // Fallback tap button for emulators or devices without shake gesture
            Button(
                onClick = onManualShake,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("shake_mission_tap_btn")
            ) {
                Text("टैप करें (+1 हिलाना)")
            }
        }
    }
}

@Composable
fun TypingMissionCard(
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val phrase = remember { typingPhrases.random() }
    var typed by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC12192D)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "यह वाक्य बिल्कुल सही टाइप करें",
                style = MaterialTheme.typography.titleMedium,
                color = DawnAmber
            )
            Text(
                text = phrase,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            OutlinedTextField(
                value = typed,
                onValueChange = {
                    typed = it
                    isError = false
                    if (it.trim() == phrase) {
                        onCompleted()
                    }
                },
                label = { Text("यहाँ लिखें") },
                isError = isError,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = DawnAmber,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                    focusedLabelColor = DawnAmber,
                    unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
                    cursorColor = DawnAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("typing_mission_input")
            )
            if (isError) {
                Text(
                    text = "वाक्य पूरी तरह मेल नहीं खाता",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = {
                    if (typed.trim() == phrase) onCompleted() else isError = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = DawnAmber, contentColor = Color(0xFF2B1700)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("typing_mission_submit")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("सत्यापित करें")
            }
        }
    }
}

@Composable
fun MemoryMissionCard(
    targetCount: Int,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gridSize = 9
    val sequence = remember(targetCount) {
        (0 until gridSize).shuffled().take(targetCount.coerceIn(3, 6))
    }
    var showingPhase by remember { mutableStateOf(true) }
    var activeTile by remember { mutableIntStateOf(-1) }
    val selected = remember { mutableStateListOf<Int>() }
    var wrongFlash by remember { mutableStateOf(false) }

    LaunchedEffect(showingPhase) {
        if (showingPhase) {
            selected.clear()
            wrongFlash = false
            delay(400L)
            for (tile in sequence) {
                activeTile = tile
                delay(550L)
                activeTile = -1
                delay(220L)
            }
            showingPhase = false
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC12192D)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when {
                    wrongFlash -> "गलत क्रम! दोबारा देखें..."
                    showingPhase -> "चमकते टाइल्स का क्रम याद रखें"
                    else -> "उसी क्रम में टैप करें (${selected.size}/${sequence.size})"
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (wrongFlash) MaterialTheme.colorScheme.error else DawnAmber,
                textAlign = TextAlign.Center
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0..2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0..2) {
                            val idx = row * 3 + col
                            val isLit = activeTile == idx
                            val isPicked = idx in selected
                            val bgColor by animateColorAsState(
                                targetValue = when {
                                    isLit -> DawnAmber
                                    isPicked -> StatusSuccess
                                    else -> Color.White.copy(alpha = 0.12f)
                                },
                                label = "tile_color"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.4f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bgColor)
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable(enabled = !showingPhase) {
                                        val expected = sequence.getOrNull(selected.size)
                                        if (idx == expected) {
                                            selected.add(idx)
                                            if (selected.size == sequence.size) {
                                                onCompleted()
                                            }
                                        } else {
                                            wrongFlash = true
                                            showingPhase = true
                                        }
                                    }
                                    .testTag("memory_tile_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isPicked) {
                                    Text(
                                        text = "${selected.indexOf(idx) + 1}",
                                        color = Color(0xFF062C17),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
