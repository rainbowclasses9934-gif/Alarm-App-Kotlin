package com.example.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.AlarmDatabase
import com.example.data.AlarmItem
import com.example.data.AlarmPreferences
import com.example.data.DismissalMission
import com.example.data.PreferencesRepository
import com.example.data.ThemeMode
import com.example.data.TimeUtils
import com.example.data.VolumeButtonAction
import com.example.ui.components.MathMissionCard
import com.example.ui.components.MemoryMissionCard
import com.example.ui.components.ShakeMissionCard
import com.example.ui.components.TypingMissionCard
import com.example.ui.theme.ClockDisplayLarge
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.PrabhatTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class AlarmRingingActivity : ComponentActivity(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var alarmState by mutableStateOf<AlarmItem?>(null)
    private var prefsState by mutableStateOf(AlarmPreferences())
    private var snoozeCountState by mutableIntStateOf(0)
    private var isPreviewState by mutableStateOf(false)
    private var shakeCountState by mutableIntStateOf(0)
    private var lastShakeTime = 0L
    private var wasFaceUp = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        configureLockScreen()

        val alarmId = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_ID, -1)
        isPreviewState = intent.getBooleanExtra(AlarmConstants.EXTRA_IS_PREVIEW, false)
        snoozeCountState = intent.getIntExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, 0)
        val fallbackLabel = intent.getStringExtra(AlarmConstants.EXTRA_LABEL) ?: "CM Alarm"

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        lifecycleScope.launch {
            prefsState = PreferencesRepository(this@AlarmRingingActivity).preferences.first()
            alarmState = if (alarmId > 0) {
                AlarmDatabase.getInstance(this@AlarmRingingActivity).alarmDao().getAlarmById(alarmId)
            } else {
                null
            } ?: AlarmItem(id = alarmId.coerceAtLeast(1), label = fallbackLabel)
        }

        setContent {
            PrabhatTheme(themeMode = ThemeMode.DARK) {
                val alarm = alarmState ?: AlarmItem(label = fallbackLabel)
                val targetShakes = (alarm.missionCount.coerceIn(1, 5)) * 5
                val canSnooze = alarm.snoozeEnabled &&
                    (alarm.maxSnoozeCount == 0 || snoozeCountState < alarm.maxSnoozeCount)

                AlarmRingingScreen(
                    alarm = alarm,
                    use24Hour = prefsState.use24HourFormat,
                    snoozeCount = snoozeCountState,
                    canSnooze = canSnooze,
                    isPreview = isPreviewState,
                    shakeCount = shakeCountState,
                    targetShakes = targetShakes,
                    onManualShake = {
                        shakeCountState++
                        if (shakeCountState >= targetShakes) dismissAlarm()
                    },
                    onSnooze = { snoozeAlarm() },
                    onDismiss = { dismissAlarm() }
                )
            }
        }
    }

    private fun configureLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val alarm = alarmState ?: return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Shake mission detection
        if (alarm.dismissalMission == DismissalMission.SHAKE) {
            val gForce = sqrt((x * x + y * y + z * z).toDouble()) / SensorManager.GRAVITY_EARTH
            val now = System.currentTimeMillis()
            if (gForce > 2.2 && now - lastShakeTime > 320L) {
                lastShakeTime = now
                shakeCountState++
                val target = alarm.missionCount.coerceIn(1, 5) * 5
                if (shakeCountState >= target) {
                    dismissAlarm()
                }
            }
        }

        // Flip-to-snooze detection
        if (prefsState.flipToSnooze && alarm.snoozeEnabled) {
            if (z > 7f) wasFaceUp = true
            if (wasFaceUp && z < -7f) {
                wasFaceUp = false
                snoozeAlarm()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (prefsState.volumeButtonAction) {
                VolumeButtonAction.SNOOZE -> {
                    snoozeAlarm()
                    return true
                }
                VolumeButtonAction.DISMISS -> {
                    if (alarmState?.dismissalMission == DismissalMission.NONE) {
                        dismissAlarm()
                        return true
                    }
                }
                VolumeButtonAction.NONE -> return true
                VolumeButtonAction.VOLUME -> return super.onKeyDown(keyCode, event)
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun snoozeAlarm() {
        val alarm = alarmState
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_SNOOZE_ALARM
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarm?.id ?: -1)
            putExtra(AlarmConstants.EXTRA_SNOOZE_MINUTES, alarm?.snoozeMinutes ?: 5)
            putExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, snoozeCountState)
            putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreviewState)
        }
        sendBroadcast(intent)
        finish()
    }

    private fun dismissAlarm() {
        val alarm = alarmState
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_DISMISS_ALARM
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarm?.id ?: -1)
            putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreviewState)
        }
        sendBroadcast(intent)
        finish()
    }
}

@Composable
private fun AlarmRingingScreen(
    alarm: AlarmItem,
    use24Hour: Boolean,
    snoozeCount: Int,
    canSnooze: Boolean,
    isPreview: Boolean,
    shakeCount: Int,
    targetShakes: Int,
    onManualShake: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ring_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse_scale"
    )

    var missionActive by remember(alarm.dismissalMissionName) {
        mutableStateOf(alarm.dismissalMission != DismissalMission.NONE)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_dawn_bg),
            contentDescription = "CM Alarm पृष्ठभूमि",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xBB0B1020),
                            Color(0x770B1020),
                            Color(0xCC0B1020)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isPreview) {
                Surface(
                    shape = CircleShape,
                    color = DawnAmber.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = "पूर्वावलोकन मोड (टेस्ट)",
                        style = MaterialTheme.typography.labelMedium,
                        color = DawnAmber,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            // Pulsing sunrise bell halo
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(104.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = DawnAmber.copy(alpha = 0.16f),
                        radius = (size.minDimension / 2f) * pulse
                    )
                    drawCircle(
                        color = DawnAmber.copy(alpha = 0.26f),
                        radius = (size.minDimension / 2.7f) * pulse
                    )
                }
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(DawnAmber),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = "अलार्म बज रहा है",
                        tint = Color(0xFF2B1700),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            RingingLiveClock(use24Hour = use24Hour)

            Spacer(Modifier.height(14.dp))

            Text(
                text = alarm.label.ifBlank { "अलार्म" },
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            if (alarm.notes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = alarm.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
            }
            if (snoozeCount > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (alarm.maxSnoozeCount > 0) {
                        "स्नूज़ बार: $snoozeCount / ${alarm.maxSnoozeCount}"
                    } else {
                        "स्नूज़ बार: $snoozeCount"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = DawnAmber
                )
            }

            Spacer(Modifier.height(24.dp))

            if (missionActive) {
                when (alarm.dismissalMission) {
                    DismissalMission.MATH -> MathMissionCard(
                        difficulty = alarm.mathDifficulty,
                        totalProblems = alarm.missionCount.coerceIn(1, 5),
                        onCompleted = {
                            missionActive = false
                            onDismiss()
                        }
                    )
                    DismissalMission.SHAKE -> ShakeMissionCard(
                        currentShakes = shakeCount,
                        targetShakes = targetShakes,
                        onManualShake = onManualShake
                    )
                    DismissalMission.TYPING -> TypingMissionCard(
                        onCompleted = {
                            missionActive = false
                            onDismiss()
                        }
                    )
                    DismissalMission.MEMORY -> MemoryMissionCard(
                        targetCount = (alarm.missionCount + 2).coerceIn(3, 6),
                        onCompleted = {
                            missionActive = false
                            onDismiss()
                        }
                    )
                    DismissalMission.NONE -> Unit
                }
            }

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(20.dp))

            if (canSnooze) {
                OutlinedButton(
                    onClick = onSnooze,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("ring_snooze_button")
                ) {
                    Icon(Icons.Rounded.Snooze, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${alarm.snoozeMinutes} मिनट के लिए स्नूज़ करें",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            if (!missionActive || isPreview) {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DawnAmber,
                        contentColor = Color(0xFF2B1700)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("ring_dismiss_button")
                ) {
                    Icon(Icons.Rounded.AlarmOff, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPreview && missionActive) "पूर्वावलोकन बंद करें" else "अलार्म बंद करें",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RingingLiveClock(use24Hour: Boolean) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val cal = remember(nowMillis) {
        java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val (timeText, period) = remember(cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), use24Hour) {
        TimeUtils.formatTime(
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE),
            use24Hour
        )
    }
    val dateText = remember(cal.get(java.util.Calendar.DAY_OF_YEAR)) {
        TimeUtils.formatDateHindi(nowMillis)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = timeText,
                style = ClockDisplayLarge,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
            if (period.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = period,
                    style = MaterialTheme.typography.titleLarge,
                    color = DawnAmber,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }
        Text(
            text = dateText,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}
