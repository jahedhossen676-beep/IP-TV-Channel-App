package com.example.ui.screens.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.AppPreferences
import com.example.security.AppLockManager
import com.example.security.AppLockMethod
import com.example.security.AppLockSettings
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import kotlinx.coroutines.launch
import kotlin.math.hypot

@Composable
fun AppLockScreen(
    settings: AppLockSettings,
    onUnlocked: () -> Unit,
    onBiometricPromptStateChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? FragmentActivity }
    val biometricStatus = remember(context) { AppLockManager.checkBiometricStatus(context) }

    var activeInputMode by remember(settings.method, settings.hasPin, settings.hasPattern) {
        mutableStateOf(
            when (settings.method) {
                AppLockMethod.PIN -> if (settings.hasPin) AppLockMethod.PIN else if (settings.hasPattern) AppLockMethod.PATTERN else AppLockMethod.BIOMETRIC
                AppLockMethod.PATTERN -> if (settings.hasPattern) AppLockMethod.PATTERN else if (settings.hasPin) AppLockMethod.PIN else AppLockMethod.BIOMETRIC
                AppLockMethod.BIOMETRIC -> when {
                    biometricStatus.available -> AppLockMethod.BIOMETRIC
                    settings.hasPin -> AppLockMethod.PIN
                    settings.hasPattern -> AppLockMethod.PATTERN
                    else -> AppLockMethod.BIOMETRIC
                }
                AppLockMethod.NONE -> AppLockMethod.NONE
            }
        )
    }

    var pinEntry by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val triggerBiometric: () -> Unit = {
        if (activity != null && biometricStatus.available) {
            errorMessage = null
            onBiometricPromptStateChanged(true)
            AppLockManager.showBiometricPrompt(
                activity = activity,
                onSuccess = {
                    onBiometricPromptStateChanged(false)
                    onUnlocked()
                },
                onError = { err ->
                    onBiometricPromptStateChanged(false)
                    errorMessage = err
                },
                onCancelled = {
                    onBiometricPromptStateChanged(false)
                }
            )
        } else {
            errorMessage = biometricStatus.userMessage
        }
    }

    // Automatically open system biometric prompt if Fingerprint is primary or enabled as quick unlock.
    LaunchedEffect(settings.method, settings.biometricEnabled, biometricStatus.available) {
        if (biometricStatus.available && (settings.method == AppLockMethod.BIOMETRIC || settings.biometricEnabled)) {
            triggerBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .safeDrawingPadding()
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ElectricBlue.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.5f)),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.app_lock_unlock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = CrispWhite
                )
                Text(
                    text = when (activeInputMode) {
                        AppLockMethod.PIN -> "Enter your PIN code to open IP TV Channel"
                        AppLockMethod.PATTERN -> "Draw your unlock pattern to open IP TV Channel"
                        AppLockMethod.BIOMETRIC -> "Verify your fingerprint to continue"
                        AppLockMethod.NONE -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
            }

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LivePulseRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispWhite,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            when (activeInputMode) {
                AppLockMethod.PIN -> {
                    PinPadInput(
                        pin = pinEntry,
                        maxLength = AppLockManager.MAX_PIN_LENGTH,
                        onPinChange = { next ->
                            pinEntry = next
                            errorMessage = null
                            if (next.length in AppLockManager.MIN_PIN_LENGTH..AppLockManager.MAX_PIN_LENGTH &&
                                AppLockManager.verifyPin(next, settings.pinHash)
                            ) {
                                pinEntry = ""
                                onUnlocked()
                            } else if (next.length == AppLockManager.MAX_PIN_LENGTH) {
                                errorMessage = "Incorrect PIN code. Please try again."
                                pinEntry = ""
                            }
                        },
                        onSubmit = {
                            if (AppLockManager.verifyPin(pinEntry, settings.pinHash)) {
                                pinEntry = ""
                                onUnlocked()
                            } else {
                                errorMessage = "Incorrect PIN code. Please try again."
                                pinEntry = ""
                            }
                        }
                    )
                }

                AppLockMethod.PATTERN -> {
                    PatternLockCanvas(
                        onPatternComplete = { dots ->
                            val validation = AppLockManager.validatePattern(dots)
                            if (validation != null) {
                                errorMessage = validation
                            } else if (AppLockManager.verifyPattern(dots, settings.patternHash)) {
                                errorMessage = null
                                onUnlocked()
                            } else {
                                errorMessage = "Incorrect pattern. Please try again."
                            }
                        },
                        modifier = Modifier
                            .size(264.dp)
                            .testTag("app_lock_pattern_canvas")
                    )
                }

                AppLockMethod.BIOMETRIC -> {
                    if (!biometricStatus.available && !settings.hasPin && !settings.hasPattern) {
                        Text(
                            text = "${biometricStatus.userMessage} Set a PIN or Pattern backup in Settings once unlocked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate,
                            textAlign = TextAlign.Center
                        )
                    }
                    Button(
                        onClick = triggerBiometric,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = CrispWhite),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("app_lock_fingerprint_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.app_lock_use_fingerprint),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                AppLockMethod.NONE -> Unit
            }

            // Alternate unlock options
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if ((settings.biometricEnabled || settings.method == AppLockMethod.BIOMETRIC) &&
                    activeInputMode != AppLockMethod.BIOMETRIC &&
                    biometricStatus.available
                ) {
                    OutlinedButton(
                        onClick = triggerBiometric,
                        border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                        modifier = Modifier.testTag("app_lock_switch_fingerprint_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Fingerprint")
                    }
                }
                if (settings.hasPin && activeInputMode != AppLockMethod.PIN) {
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            pinEntry = ""
                            activeInputMode = AppLockMethod.PIN
                        },
                        border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.3f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                        modifier = Modifier.testTag("app_lock_switch_pin_button")
                    ) {
                        Text("Use PIN")
                    }
                }
                if (settings.hasPattern && activeInputMode != AppLockMethod.PATTERN) {
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            activeInputMode = AppLockMethod.PATTERN
                        },
                        border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.3f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                        modifier = Modifier.testTag("app_lock_switch_pattern_button")
                    ) {
                        Text("Use Pattern")
                    }
                }
            }
        }
    }
}

@Composable
private fun PinPadInput(
    pin: String,
    maxLength: Int,
    onPinChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(maxLength) { index ->
                val filled = index < pin.length
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(
                            color = if (filled) ElectricBlueBright else CrispWhite.copy(alpha = 0.22f),
                            shape = CircleShape
                        )
                )
            }
        }

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("BACK", "0", "OK")
        )
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { key ->
                    Surface(
                        onClick = {
                            when (key) {
                                "BACK" -> if (pin.isNotEmpty()) onPinChange(pin.dropLast(1))
                                "OK" -> onSubmit()
                                else -> if (pin.length < maxLength) onPinChange(pin + key)
                            }
                        },
                        shape = CircleShape,
                        color = if (key == "OK") ElectricBlue else DeepNavy,
                        border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("pin_key_$key")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when (key) {
                                "BACK" -> Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Delete digit",
                                    tint = CrispWhite
                                )
                                "OK" -> Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Confirm PIN",
                                    tint = CrispWhite
                                )
                                else -> Text(
                                    text = key,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CrispWhite
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PatternLockCanvas(
    onPatternComplete: (List<Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedDots = remember { mutableStateListOf<Int>() }
    var dragPosition by remember { mutableStateOf<Offset?>(null) }

    val primaryColor = ElectricBlueBright
    val inactiveColor = CrispWhite.copy(alpha = 0.35f)
    val lineColor = ElectricBlueBright.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .background(DeepNavy.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                fun dotCenter(index: Int, width: Float, height: Float): Offset {
                    val col = index % 3
                    val row = index / 3
                    val stepX = width / 3f
                    val stepY = height / 3f
                    return Offset(stepX * (col + 0.5f), stepY * (row + 0.5f))
                }

                fun hitDot(pos: Offset, width: Float, height: Float): Int? {
                    val radius = (minOf(width, height) / 6f) * 0.72f
                    for (i in 0 until 9) {
                        val center = dotCenter(i, width, height)
                        if (hypot(pos.x - center.x, pos.y - center.y) <= radius) {
                            return i
                        }
                    }
                    return null
                }

                detectDragGestures(
                    onDragStart = { start ->
                        selectedDots.clear()
                        dragPosition = start
                        hitDot(start, size.width.toFloat(), size.height.toFloat())?.let { dot ->
                            selectedDots.add(dot)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pos = change.position
                        dragPosition = pos
                        val hit = hitDot(pos, size.width.toFloat(), size.height.toFloat())
                        if (hit != null && !selectedDots.contains(hit)) {
                            selectedDots.add(hit)
                        }
                    },
                    onDragEnd = {
                        dragPosition = null
                        if (selectedDots.isNotEmpty()) {
                            onPatternComplete(selectedDots.toList())
                            selectedDots.clear()
                        }
                    },
                    onDragCancel = {
                        dragPosition = null
                        selectedDots.clear()
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            fun center(index: Int): Offset {
                val col = index % 3
                val row = index / 3
                val stepX = size.width / 3f
                val stepY = size.height / 3f
                return Offset(stepX * (col + 0.5f), stepY * (row + 0.5f))
            }

            // Connector lines
            for (i in 0 until selectedDots.size - 1) {
                drawLine(
                    color = lineColor,
                    start = center(selectedDots[i]),
                    end = center(selectedDots[i + 1]),
                    strokeWidth = 10f,
                    cap = StrokeCap.Round
                )
            }
            val lastDot = selectedDots.lastOrNull()
            val pointer = dragPosition
            if (lastDot != null && pointer != null) {
                drawLine(
                    color = lineColor.copy(alpha = 0.55f),
                    start = center(lastDot),
                    end = pointer,
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )
            }

            // 9 nodes
            for (i in 0 until 9) {
                val c = center(i)
                val active = selectedDots.contains(i)
                drawCircle(
                    color = if (active) primaryColor.copy(alpha = 0.25f) else inactiveColor.copy(alpha = 0.14f),
                    radius = if (active) 34f else 24f,
                    center = c
                )
                drawCircle(
                    color = if (active) primaryColor else inactiveColor,
                    radius = if (active) 14f else 10f,
                    center = c
                )
            }
        }
    }
}

private enum class LockDialogMode {
    NONE,
    SETUP_PIN,
    SETUP_PATTERN,
    VERIFY_TO_DISABLE,
    VERIFY_FOR_PIN_CHANGE,
    VERIFY_FOR_PATTERN_CHANGE
}

@Composable
fun AppLockSettingsCard() {
    val context = LocalContext.current
    val activity = remember(context) { context as? FragmentActivity }
    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val settings by preferences.appLockSettingsFlow.collectAsStateWithLifecycle(initialValue = AppLockSettings())
    val biometricStatus = remember(context) { AppLockManager.checkBiometricStatus(context) }

    var dialogMode by remember { mutableStateOf(LockDialogMode.NONE) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_app_lock_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricBlueBright)
                    Column {
                        Text(stringResource(R.string.app_lock_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (settings.isEffectivelyActive) {
                                "Active • ${settings.method.label}" +
                                    if (settings.biometricEnabled && settings.method != AppLockMethod.BIOMETRIC) " + Fingerprint" else ""
                            } else {
                                "Protect app with PIN, Pattern, or Fingerprint"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.isEffectivelyActive) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = settings.isEffectivelyActive,
                    onCheckedChange = { wantEnable ->
                        statusNotice = null
                        if (wantEnable) {
                            dialogMode = LockDialogMode.SETUP_PIN
                        } else if (settings.isEffectivelyActive) {
                            dialogMode = LockDialogMode.VERIFY_TO_DISABLE
                        }
                    },
                    modifier = Modifier.testTag("settings_app_lock_switch")
                )
            }

            if (statusNotice != null) {
                Text(
                    text = statusNotice.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlueBright
                )
            }

            // Method chips (PIN / Pattern / Fingerprint)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        statusNotice = null
                        dialogMode = if (settings.isEffectivelyActive && settings.method == AppLockMethod.PIN) {
                            LockDialogMode.VERIFY_FOR_PIN_CHANGE
                        } else {
                            LockDialogMode.SETUP_PIN
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (settings.isEffectivelyActive && settings.method == AppLockMethod.PIN) {
                        ElectricBlue
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("settings_lock_method_pin")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Filled.Pin,
                            contentDescription = null,
                            tint = if (settings.method == AppLockMethod.PIN && settings.isEffectivelyActive) CrispWhite else ElectricBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (settings.hasPin) "Change PIN" else "Set PIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.method == AppLockMethod.PIN && settings.isEffectivelyActive) CrispWhite else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    onClick = {
                        statusNotice = null
                        dialogMode = if (settings.isEffectivelyActive && settings.method == AppLockMethod.PATTERN) {
                            LockDialogMode.VERIFY_FOR_PATTERN_CHANGE
                        } else {
                            LockDialogMode.SETUP_PATTERN
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (settings.isEffectivelyActive && settings.method == AppLockMethod.PATTERN) {
                        ElectricBlue
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("settings_lock_method_pattern")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Filled.GridOn,
                            contentDescription = null,
                            tint = if (settings.method == AppLockMethod.PATTERN && settings.isEffectivelyActive) CrispWhite else ElectricBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (settings.hasPattern) "Pattern" else "Set Pattern",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.method == AppLockMethod.PATTERN && settings.isEffectivelyActive) CrispWhite else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    onClick = {
                        if (!biometricStatus.available) {
                            statusNotice = biometricStatus.userMessage
                        } else if (activity == null) {
                            statusNotice = "Fingerprint prompt requires an active screen."
                        } else {
                            AppLockManager.showBiometricPrompt(
                                activity = activity,
                                title = "Enable Fingerprint Lock",
                                subtitle = "Confirm your fingerprint to lock IP TV Channel",
                                onSuccess = {
                                    scope.launch {
                                        val primaryBio = !settings.isEffectivelyActive || (!settings.hasPin && !settings.hasPattern)
                                        preferences.setAppLockBiometricMethod(
                                            biometricEnabled = true,
                                            enableAsPrimary = primaryBio
                                        )
                                        statusNotice = "Fingerprint lock enabled."
                                    }
                                },
                                onError = { err -> statusNotice = err }
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (settings.biometricEnabled || (settings.isEffectivelyActive && settings.method == AppLockMethod.BIOMETRIC)) {
                        ElectricBlue
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("settings_lock_method_fingerprint")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = if (settings.biometricEnabled || settings.method == AppLockMethod.BIOMETRIC) CrispWhite else ElectricBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Fingerprint",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.biometricEnabled || settings.method == AppLockMethod.BIOMETRIC) CrispWhite else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            if (settings.isEffectivelyActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-lock when app goes to background",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.lockOnBackground,
                        onCheckedChange = { enabled ->
                            scope.launch { preferences.setAppLockOnBackground(enabled) }
                        },
                        modifier = Modifier.testTag("settings_lock_background_switch")
                    )
                }
            }
        }
    }

    when (dialogMode) {
        LockDialogMode.SETUP_PIN -> PinSetupDialog(
            onDismiss = { dialogMode = LockDialogMode.NONE },
            onPinSaved = { pinHash ->
                scope.launch {
                    preferences.saveAppLockPin(pinHash, enableLock = true)
                    statusNotice = "PIN Lock enabled (stored as a salted hash)."
                    dialogMode = LockDialogMode.NONE
                }
            }
        )

        LockDialogMode.SETUP_PATTERN -> PatternSetupDialog(
            onDismiss = { dialogMode = LockDialogMode.NONE },
            onPatternSaved = { patternHash ->
                scope.launch {
                    preferences.saveAppLockPattern(patternHash, enableLock = true)
                    statusNotice = "Pattern Lock enabled (stored as a salted hash)."
                    dialogMode = LockDialogMode.NONE
                }
            }
        )

        LockDialogMode.VERIFY_TO_DISABLE,
        LockDialogMode.VERIFY_FOR_PIN_CHANGE,
        LockDialogMode.VERIFY_FOR_PATTERN_CHANGE -> {
            val targetMode = dialogMode
            VerifyExistingLockDialog(
                settings = settings,
                activity = activity,
                onDismiss = { dialogMode = LockDialogMode.NONE },
                onVerified = {
                    when (targetMode) {
                        LockDialogMode.VERIFY_TO_DISABLE -> scope.launch {
                            preferences.disableAppLock()
                            statusNotice = "App Lock turned off."
                            dialogMode = LockDialogMode.NONE
                        }
                        LockDialogMode.VERIFY_FOR_PIN_CHANGE -> dialogMode = LockDialogMode.SETUP_PIN
                        LockDialogMode.VERIFY_FOR_PATTERN_CHANGE -> dialogMode = LockDialogMode.SETUP_PATTERN
                        else -> dialogMode = LockDialogMode.NONE
                    }
                }
            )
        }

        LockDialogMode.NONE -> Unit
    }
}

@Composable
private fun PinSetupDialog(
    onDismiss: () -> Unit,
    onPinSaved: (String) -> Unit
) {
    var firstPin by remember { mutableStateOf("") }
    var draftPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (firstPin.isEmpty()) "Create PIN (4–6 digits)" else "Confirm Your PIN") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) {
                    Text(errorText.orEmpty(), color = LivePulseRed, style = MaterialTheme.typography.bodySmall)
                }
                PinPadInput(
                    pin = draftPin,
                    maxLength = AppLockManager.MAX_PIN_LENGTH,
                    onPinChange = {
                        draftPin = it
                        errorText = null
                    },
                    onSubmit = {
                        val err = AppLockManager.validatePin(draftPin)
                        if (err != null) {
                            errorText = err
                        } else if (firstPin.isEmpty()) {
                            firstPin = draftPin
                            draftPin = ""
                        } else if (draftPin != firstPin) {
                            errorText = "PIN codes do not match. Try again."
                            firstPin = ""
                            draftPin = ""
                        } else {
                            onPinSaved(AppLockManager.hashPin(draftPin))
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = AppLockManager.validatePin(draftPin)
                    if (err != null) {
                        errorText = err
                    } else if (firstPin.isEmpty()) {
                        firstPin = draftPin
                        draftPin = ""
                    } else if (draftPin != firstPin) {
                        errorText = "PIN codes do not match. Try again."
                        firstPin = ""
                        draftPin = ""
                    } else {
                        onPinSaved(AppLockManager.hashPin(draftPin))
                    }
                }
            ) {
                Text(if (firstPin.isEmpty()) "Next" else "Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PatternSetupDialog(
    onDismiss: () -> Unit,
    onPatternSaved: (String) -> Unit
) {
    var firstPattern by remember { mutableStateOf<List<Int>?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (firstPattern == null) "Draw New Pattern (4+ dots)" else "Confirm Your Pattern") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = errorText ?: if (firstPattern == null) "Connect at least 4 dots" else "Draw the same pattern again",
                    color = if (errorText != null) LivePulseRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                PatternLockCanvas(
                    onPatternComplete = { dots ->
                        val err = AppLockManager.validatePattern(dots)
                        if (err != null) {
                            errorText = err
                        } else if (firstPattern == null) {
                            firstPattern = dots
                            errorText = null
                        } else if (firstPattern == dots) {
                            onPatternSaved(AppLockManager.hashPattern(dots))
                        } else {
                            errorText = "Patterns do not match. Please start again."
                            firstPattern = null
                        }
                    },
                    modifier = Modifier.size(230.dp)
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun VerifyExistingLockDialog(
    settings: AppLockSettings,
    activity: FragmentActivity?,
    onDismiss: () -> Unit,
    onVerified: () -> Unit
) {
    var pinEntry by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.biometricEnabled, settings.method) {
        if (activity != null &&
            (settings.method == AppLockMethod.BIOMETRIC || settings.biometricEnabled) &&
            AppLockManager.checkBiometricStatus(activity).available
        ) {
            AppLockManager.showBiometricPrompt(
                activity = activity,
                title = "Verify Identity",
                subtitle = "Confirm your lock to update App Lock settings",
                onSuccess = onVerified,
                onError = { err -> errorText = err }
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verify Current Lock") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) {
                    Text(errorText.orEmpty(), color = LivePulseRed, style = MaterialTheme.typography.bodySmall)
                }
                when {
                    settings.method == AppLockMethod.PIN && settings.hasPin -> {
                        PinPadInput(
                            pin = pinEntry,
                            maxLength = AppLockManager.MAX_PIN_LENGTH,
                            onPinChange = {
                                pinEntry = it
                                errorText = null
                                if (it.length in AppLockManager.MIN_PIN_LENGTH..AppLockManager.MAX_PIN_LENGTH &&
                                    AppLockManager.verifyPin(it, settings.pinHash)
                                ) {
                                    onVerified()
                                }
                            },
                            onSubmit = {
                                if (AppLockManager.verifyPin(pinEntry, settings.pinHash)) onVerified()
                                else {
                                    errorText = "Incorrect PIN."
                                    pinEntry = ""
                                }
                            }
                        )
                    }
                    settings.method == AppLockMethod.PATTERN && settings.hasPattern -> {
                        PatternLockCanvas(
                            onPatternComplete = { dots ->
                                if (AppLockManager.verifyPattern(dots, settings.patternHash)) onVerified()
                                else errorText = "Incorrect pattern."
                            },
                            modifier = Modifier.size(220.dp)
                        )
                    }
                    else -> {
                        Text(
                            "Tap Fingerprint below to verify your identity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (activity != null && (settings.biometricEnabled || settings.method == AppLockMethod.BIOMETRIC)) {
                TextButton(
                    onClick = {
                        AppLockManager.showBiometricPrompt(
                            activity = activity,
                            title = "Verify Identity",
                            subtitle = "Use fingerprint to continue",
                            onSuccess = onVerified,
                            onError = { err -> errorText = err }
                        )
                    }
                ) {
                    Text("Use Fingerprint")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
