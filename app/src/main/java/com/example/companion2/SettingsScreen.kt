@file:OptIn(ExperimentalLayoutApi::class)

package com.example.companion2

import androidx.compose.runtime.mutableIntStateOf
import androidx.core.net.toUri
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.random.Random
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

// ---------------- Settings screen (long-press the eyes to open) ----------------
//
// Layout: a side list of every section on the left (all visible at once, no hunting), and the
// chosen section on the right, under its title and a big Back button.

// Settings colors: deep near-black, soft holographic cyan, quiet gray text
val Accent = Color(0xFF5CE1FF)
val AccentSoft = Color(0xFFB794FF)  // the violet half of the holographic sheen
val Muted = Color(0xFF8A93A3)
val Ink = Color(0xFFF2F4F7)
val Backdrop = Color(0xFF08090C)
val Panel = Color(0xFF111319)
val Hairline = Color(0xFF232731)

val SettingsColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00141B),
    primaryContainer = Color(0xFF0E3A47),
    onPrimaryContainer = Ink,
    secondary = Accent,
    onSecondary = Color(0xFF00141B),
    secondaryContainer = Color(0xFF16323B),
    onSecondaryContainer = Ink,
    background = Backdrop,
    onBackground = Ink,
    surface = Panel,
    onSurface = Ink,
    surfaceVariant = Color(0xFF1A1D25),
    onSurfaceVariant = Muted,
    outline = Color(0xFF39404D),
    outlineVariant = Hairline
)

// The sections, with a line under each title saying what's in it
private class Section(val id: String, val name: String, val about: String)

// id stays as it is (it picks the page and icon); name and about are what people see
private val SECTIONS = listOf(
    Section("Orbit", "Orbit", "이름, 목소리, 성격, 활발함을 정합니다."),
    Section("Eyes", "눈", "Orbit의 모습을 정합니다. 바꾸면 바로 보입니다."),
    Section("Music", "음악", "그냥 말하세요. Orbit을 누르거나, 손바닥을 들거나, 눈을 가리면 멈춥니다."),
    Section("Privacy", "개인정보", "무엇을 보고 무엇을 기억할지 정합니다."),
    Section("Device", "기기", "키, 자동 시작, 목, 휴대폰 관리.")
)

@Composable
fun SettingsScreen(
    settings: Settings,
    mic: Microphone,
    gemini: GeminiLive,
    wake: WakeWord,
    life: InnerLife,
    neck: Neck,
    heat: HeatWatch,
    sounds: Sounds,
    weather: Weather,
    desk: DeskLink,
    peers: OrbitPeers,
    gestures: Gestures,
    people: People,
    calendar: DayCalendar,
    knowledge: KnowledgeStore,
    player: MusicControl,
    onHatch: () -> Unit,
    onTryMove: (IdleMove) -> Unit,
    onFindScreen: () -> Unit,
    onClose: () -> Unit
) {
    // Opens on Orbit, or on Device if there's no key yet (that's where it goes)
    var tab by remember { mutableIntStateOf(if (gemini.hasKey()) 0 else SECTIONS.lastIndex) }
    // A PIN gate is shown every time settings opens while a PIN is set. Closing settings throws
    // this state away, so the next entry asks for the PIN again.
    var unlocked by remember { mutableStateOf(!settings.isPinEnabled) }

    MaterialTheme(colorScheme = SettingsColors) {
        if (!unlocked && settings.isPinEnabled) {
            PinGate(settings, onUnlocked = { unlocked = true }, onClose = onClose)
        } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF0D0F14), Backdrop)))
        ) {
            Row(Modifier.fillMaxSize().padding(16.dp)) {
                SectionList(tab) { tab = it }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f).fillMaxSize()) {
                    // Title of the section, and the way back to the eyes
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(
                                SECTIONS[tab].name, fontSize = 28.sp, fontWeight = FontWeight.SemiBold,
                                color = Ink, letterSpacing = (-0.3).sp
                            )
                            Text(SECTIONS[tab].about, fontSize = 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BackButton(onClose)
                    }
                    Crossfade(targetState = tab, animationSpec = tween(180), label = "section") { shown ->
                        val id = SECTIONS[shown].id
                        if (id == "Eyes") {
                            // Eyes: live preview on the left, options scrolling on the right
                            Row(Modifier.fillMaxSize().padding(top = 12.dp)) {
                                EyePreview(
                                    settings,
                                    Modifier.weight(0.42f).fillMaxSize().padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(24.dp)).background(Color.Black)
                                )
                                Spacer(Modifier.width(20.dp))
                                SettingsPage(Modifier.weight(0.58f)) { EyesPage(settings) }
                            }
                        } else {
                            SettingsPage(Modifier.fillMaxSize()) {
                                when (id) {
                                    "Orbit" -> OrbitPage(settings, mic, gemini, wake, life, sounds, weather, gestures, onHatch, onTryMove)
                                    "Music" -> MusicPage(settings, player)
                                    "Privacy" -> PrivacyPage(settings, people, calendar, knowledge)
                                    else -> DevicePage(settings, gemini, heat, neck, desk, peers, player, onFindScreen)
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

// The Settings PIN gate: a clean numeric keypad, error text and a cooldown countdown.
// It is only composed while settings are open, so closing settings locks it again.
@Composable
private fun PinGate(settings: Settings, onUnlocked: () -> Unit, onClose: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val lockedSeconds = ((PinLock.cooldownRemainingMs(settings.pinLockState(), now) + 999L) / 1000L).toInt()
    val locked = lockedSeconds > 0
    fun submit() {
        if (locked) return
        if (pin.length < PinLock.MIN_LENGTH) {
            error = "PIN은 숫자 4~6자리입니다."
            return
        }
        val nowMs = System.currentTimeMillis()
        if (settings.tryPin(pin, nowMs)) {
            error = ""
            pin = ""
            onUnlocked()
        } else {
            val waiting = ((PinLock.cooldownRemainingMs(settings.pinLockState(), nowMs) + 999L) / 1000L).toInt()
            error = if (waiting > 0) "5회 연속 틀려서 잠겼습니다. ${waiting}초 후에 다시 시도하세요."
            else "PIN이 일치하지 않습니다."
            pin = ""
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0D0F14), Backdrop))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Panel)
                .border(1.dp, Hairline, RoundedCornerShape(28.dp))
                .padding(horizontal = 28.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("설정 잠금 해제", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(
                if (locked) "${lockedSeconds}초 후에 다시 시도할 수 있습니다."
                else "PIN 4~6자리를 입력해 주세요.",
                fontSize = 14.sp, color = if (locked) Color(0xFFFF8A80) else Muted
            )
            // Dots for the digits typed so far
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0 until PinLock.MAX_LENGTH) {
                    val filled = i < pin.length
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) Accent else Color.Transparent)
                            .border(1.5.dp, if (filled) Accent else Color(0xFF39404D), CircleShape)
                    )
                }
            }
            if (error.isNotEmpty()) Text(error, color = Color(0xFFFF8A80), fontSize = 14.sp)
            // Numeric keypad: 1-9, then 지우기 / 0 / 확인
            val rows = listOf(
                listOf("1", "2", "3"), listOf("4", "5", "6"),
                listOf("7", "8", "9"), listOf("지우기", "0", "확인")
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            val canTap = !locked && (key != "확인" || pin.length >= PinLock.MIN_LENGTH)
                            Box(
                                Modifier
                                    .width(92.dp)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (key == "확인") Accent.copy(alpha = 0.16f) else Color(0xFF15181F))
                                    .border(1.dp, if (key == "확인") Accent else Hairline, RoundedCornerShape(14.dp))
                                    .clickable(enabled = canTap) {
                                        when (key) {
                                            "확인" -> submit()
                                            "지우기" -> {
                                                pin = pin.dropLast(1)
                                                error = ""
                                            }
                                            else -> {
                                                pin = (pin + key).take(PinLock.MAX_LENGTH)
                                                error = ""
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    key,
                                    fontSize = if (key.length > 1) 15.sp else 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!canTap) Muted else if (key == "확인") Accent else Ink
                                )
                            }
                        }
                    }
                }
            }
            TextButton(onClick = onClose) { Text("설정 닫기", color = Muted, fontSize = 15.sp) }
        }
    }
}

// The list of sections down the left side. Every section fits without scrolling on a phone
// held sideways; on a very short screen the list scrolls rather than hiding anything.
@Composable
private fun SectionList(selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier
            .width(212.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .background(Panel)
            .border(1.dp, Hairline, RoundedCornerShape(24.dp))
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        SECTIONS.forEachIndexed { i, section ->
            val on = i == selected
            val tint = if (on) Accent else Muted
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) Accent.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionIcon(section.id, tint)
                Spacer(Modifier.width(12.dp))
                Text(
                    section.name, fontSize = 15.sp, maxLines = 1,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Ink else Muted
                )
            }
        }
    }
}

// Back to the eyes: big and easy to hit, with a soft holographic edge
@Composable
private fun BackButton(onClick: () -> Unit) {
    Box(
        Modifier
            .height(56.dp)
            .width(176.dp)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Accent.copy(alpha = 0.22f), AccentSoft.copy(alpha = 0.22f))))
            .border(1.dp, Brush.horizontalGradient(listOf(Accent, AccentSoft)), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text("뒤로", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
    }
}

// Small line icons for the sections, drawn in code (no icon library needed)
@Composable
private fun SectionIcon(id: String, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val line = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (id) {
            "Orbit" -> {  // a speech bubble
                drawRoundRect(color, Offset(w * 0.08f, h * 0.14f), Size(w * 0.84f, h * 0.58f), CornerRadius(w * 0.2f), style = line)
                drawPath(Path().apply {
                    moveTo(w * 0.3f, h * 0.72f); lineTo(w * 0.24f, h * 0.92f); lineTo(w * 0.5f, h * 0.72f)
                }, color, style = line)
            }
            "Eyes" -> {  // Orbit's two eyes
                drawCircle(color, w * 0.19f, Offset(w * 0.28f, h * 0.5f), style = line)
                drawCircle(color, w * 0.19f, Offset(w * 0.72f, h * 0.5f), style = line)
            }
            "Sound & life" -> {  // a little sound wave
                listOf(0.35f, 0.7f, 1f, 0.55f).forEachIndexed { i, tall ->
                    val x = w * (0.2f + 0.2f * i)
                    drawLine(color, Offset(x, h * (0.5f - 0.38f * tall)), Offset(x, h * (0.5f + 0.38f * tall)), line.width, StrokeCap.Round)
                }
            }
            "Music" -> {  // a music note
                drawCircle(color, w * 0.15f, Offset(w * 0.32f, h * 0.74f), style = line)
                drawLine(color, Offset(w * 0.47f, h * 0.74f), Offset(w * 0.47f, h * 0.14f), line.width, StrokeCap.Round)
                drawPath(Path().apply {
                    moveTo(w * 0.47f, h * 0.14f)
                    cubicTo(w * 0.55f, h * 0.22f, w * 0.7f, h * 0.3f, w * 0.8f, h * 0.32f)
                }, color, style = line)
            }
            "Privacy" -> {  // a padlock
                drawRoundRect(color, Offset(w * 0.2f, h * 0.44f), Size(w * 0.6f, h * 0.44f), CornerRadius(w * 0.08f), style = line)
                drawArc(color, 180f, 180f, false, Offset(w * 0.32f, h * 0.12f), Size(w * 0.36f, h * 0.5f), style = line)
            }
            "Memory" -> {  // a heart
                drawPath(Path().apply {
                    moveTo(w * 0.5f, h * 0.86f)
                    cubicTo(w * 0.02f, h * 0.55f, w * 0.12f, h * 0.06f, w * 0.5f, h * 0.3f)
                    cubicTo(w * 0.88f, h * 0.06f, w * 0.98f, h * 0.55f, w * 0.5f, h * 0.86f)
                    close()
                }, color, style = line)
            }
            "Device" -> {  // a phone on its side, like Orbit's
                drawRoundRect(color, Offset(w * 0.06f, h * 0.24f), Size(w * 0.88f, h * 0.52f), CornerRadius(w * 0.1f), style = line)
                drawCircle(color, w * 0.08f, Offset(w * 0.38f, h * 0.5f), style = line)
                drawCircle(color, w * 0.08f, Offset(w * 0.62f, h * 0.5f), style = line)
            }
            "Moon" -> {  // a crescent moon (spare)
                val moon = Path().apply {
                    op(
                        Path().apply { addOval(Rect(w * 0.12f, h * 0.12f, w * 0.88f, h * 0.88f)) },
                        Path().apply { addOval(Rect(w * 0.36f, h * 0.02f, w * 1.06f, h * 0.72f)) },
                        PathOperation.Difference
                    )
                }
                drawPath(moon, color, style = line)
            }
            "Neck" -> {  // a head on a neck
                drawCircle(color, w * 0.2f, Offset(w * 0.5f, h * 0.3f), style = line)
                drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.82f), line.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.24f, h * 0.86f), Offset(w * 0.76f, h * 0.86f), line.width, StrokeCap.Round)
            }
            "Computer" -> {  // a monitor
                drawRoundRect(color, Offset(w * 0.08f, h * 0.16f), Size(w * 0.84f, h * 0.52f), CornerRadius(w * 0.08f), style = line)
                drawLine(color, Offset(w * 0.5f, h * 0.68f), Offset(w * 0.5f, h * 0.84f), line.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.68f, h * 0.86f), line.width, StrokeCap.Round)
            }
            else -> {  // "i" in a circle
                drawCircle(color, w * 0.42f, Offset(w * 0.5f, h * 0.5f), style = line)
                drawCircle(color, line.width * 0.7f, Offset(w * 0.5f, h * 0.31f))
                drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.7f), line.width, StrokeCap.Round)
            }
        }
    }
}

// A scrolling column of settings, kept to a comfortable reading width
@Composable
fun SettingsPage(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 40.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

// The start of a setting: its name, and a short explanation in plain words
@Composable
fun SettingTitle(title: String, help: String) {
    Column(Modifier.padding(top = 18.dp)) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Spacer(Modifier.height(2.dp))
        Text(help, fontSize = 14.sp, color = Muted, lineHeight = 20.sp)
    }
}

// A row of choices that wraps onto the next line instead of running off the screen
@Composable
fun ChoiceRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

// A pill you pick: glowing outline and tint when chosen, a quiet outline when not
@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (selected) Accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) Accent else Color(0xFF39404D), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 15.sp, color = if (selected) Accent else Ink,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

// The voices as a grid of cards: tap one to choose it and hear it say hello
@Composable
fun VoicePicker(settings: Settings, gemini: GeminiLive) {
    val context = LocalContext.current
    val samples = remember { VoiceSamples(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { samples.stop() } }
    // The sample player works in the background; check on it a few times a second
    var loading by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf("") }
    var tick by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            loading = samples.loading
            playing = samples.playing
            problem = samples.problem
            tick = (System.currentTimeMillis() % 100_000L) / 1000f
            delay(60)
        }
    }
    VOICE_KINDS.forEach { kind ->
        // Grouped: female, male, in between
        val kindLabel = when (kind) {
            "Female" -> "여성"
            "Male" -> "남성"
            else -> "중성"
        }
        Text(kindLabel, fontSize = 12.sp, color = Muted, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VOICES.filter { it.kind == kind }.forEach { voice ->
                val name = voice.name
                val sound = voice.sound
                val chosen = settings.voice == name
                Row(
                    Modifier
                        .width(164.dp)
                        .height(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (chosen) Accent.copy(alpha = 0.14f) else Color(0xFF15181F))
                        .border(1.dp, if (chosen) Accent else Hairline, RoundedCornerShape(16.dp))
                        .clickable {
                            settings.voice = name
                            samples.play(gemini.key(), name, settings.companionName)
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            name, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold, color = if (chosen) Accent else Ink
                        )
                        Text(sound, fontSize = 12.sp, color = Muted, maxLines = 1)
                    }
                    // Little bars dance while it plays; a pulsing dot while the sample is fetched
                    when (name) {
                        playing -> Canvas(Modifier.size(18.dp)) {
                            for (i in 0..2) {
                                val tall = 0.35f + 0.65f * abs(sin(tick * 9f + i * 1.3f))
                                val x = size.width * (0.2f + 0.3f * i)
                                drawLine(
                                    Accent, Offset(x, size.height * (1f - tall)), Offset(x, size.height),
                                    2.5.dp.toPx(), StrokeCap.Round
                                )
                            }
                        }
                        loading -> Canvas(Modifier.size(18.dp)) {
                            drawCircle(Accent, size.width * 0.18f, alpha = 0.4f + 0.6f * abs(sin(tick * 5f)))
                        }
                        else -> Canvas(Modifier.size(18.dp)) {  // a small "play" triangle
                            drawPath(Path().apply {
                                moveTo(size.width * 0.3f, size.height * 0.2f)
                                lineTo(size.width * 0.82f, size.height * 0.5f)
                                lineTo(size.width * 0.3f, size.height * 0.8f)
                                close()
                            }, Muted)
                        }
                    }
                }
            }
        }
    }
    when {
        problem.isNotEmpty() -> Text(problem, color = Accent, fontSize = 14.sp)
        loading != null -> Text("$loading 목소리 가져오는 중 (처음에는 몇 초 걸립니다)…", color = Muted, fontSize = 14.sp)
    }
}

// Entering and testing the Gemini key (settings, and the welcome setup)
@Composable
fun KeySetup(settings: Settings, gemini: GeminiLive) {
    val links = LocalUriHandler.current
    val context = LocalContext.current
    var showKey by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf("") }
    if (!gemini.hasKey()) {
        Text("대화를 시작하려면 키를 추가하세요.", color = Accent, fontSize = 16.sp)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = settings.apiKey,
            onValueChange = { settings.apiKey = it.trim() },
            singleLine = true,
            placeholder = { Text("여기에 키를 붙여넣으세요 (AIza로 시작합니다)") },
            visualTransformation =
                if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "숨기기" else "보기") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { links.openUri("https://aistudio.google.com/apikey") }) {
            Text("무료 키 받기")
        }
        OutlinedButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val pasted = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
            if (!pasted.isNullOrBlank()) {
                settings.apiKey = pasted
                testResult = ""
            }
        }) { Text("붙여넣기") }
        Button(
            onClick = {
                testResult = "테스트 중…"
                testKey(settings.apiKey.ifBlank { BuildConfig.GEMINI_API_KEY }) { testResult = it }
            },
            enabled = gemini.hasKey()
        ) { Text("테스트") }
        Text(testResult, color = if (testResult.startsWith("✓")) Accent else Color.Gray)
    }
    if (settings.apiKey.isBlank() && gemini.hasKey()) {
        Text(
            "키를 입력하지 않아 테스트 빌드의 local.properties 키를 사용 중입니다. " +
                "배포 버전에는 이 키가 없습니다.",
            color = Muted
        )
    }
}

// Live microphone loudness bar, with a white line at the "counts as talking" level
@Composable
fun LevelMeter(mic: Microphone, threshold: Float) {
    var level by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            level = mic.level
            delay(50)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val scale = 0.5f  // the bar's full width = loudness 0.5
        drawRect(Color(0xFF2A2A33))
        drawRect(
            if (level > threshold) Accent else Color.Gray,
            size = Size(size.width * (level / scale).coerceIn(0f, 1f), size.height)
        )
        drawRect(
            Color.White,
            topLeft = Offset(size.width * (threshold / scale) - 2f, 0f),
            size = Size(4f, size.height)
        )
    }
}

// A setting with a title, a short explanation, and an on/off switch on the right
@Composable
fun SwitchSetting(title: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 16.dp)) { SettingTitle(title, help) }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.padding(top = 18.dp))
    }
}

@Composable
fun EyeSettings(settings: Settings) {
    val context = LocalContext.current
    var shareResult by remember { mutableStateOf("") }
    SettingTitle("스타일", "눈의 모습입니다. 바꾸면 미리보기에 바로 보입니다.")
    ChoiceRow {
        Choice("홀로그램", settings.holographic) { settings.holographic = true }
        Choice("클래식", !settings.holographic) { settings.holographic = false }
        TextButton(onClick = { settings.resetEyeLook() }) { Text("모두 초기화") }
    }
    // Share a look with other Orbit owners (or try theirs): it's just a line of text
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Orbit 눈 모양", settings.eyeLookCode()))
            shareResult = "복사됨! 어디에든 붙여넣어 공유하세요."
        }) { Text("내 눈 모양 복사") }
        OutlinedButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val pasted = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            shareResult = if (settings.applyEyeLookCode(pasted)) "✓ 새 눈 모양 적용됨" else
                "Orbit 눈 모양 문자열이 아닙니다 (ORBIT-EYES:로 시작해야 합니다)"
        }) { Text("눈 모양 붙여넣기") }
    }
    if (shareResult.isNotEmpty()) Text(shareResult, color = Accent, fontSize = 14.sp)

    SettingTitle("눈 크기", "")
    Slider(value = settings.eyeSize, onValueChange = { settings.eyeSize = it }, valueRange = 0.6f..1.3f)
    SettingTitle("링 두께", "")
    Slider(
        value = settings.ringThickness,
        onValueChange = { settings.ringThickness = it },
        valueRange = 0.4f..2f
    )

    SwitchSetting(
        "주사선", "옛 CRT 화면 같은 아주 가는 가로줄입니다. 가까이서 보면 잘 보입니다.",
        settings.scanLines
    ) { settings.scanLines = it }
    if (settings.scanLines) {
        SettingTitle(
            "줄 수: ${settings.scanCount.toInt()}",
            "화면 위에서 아래까지 줄의 개수입니다. 적을수록 굵어집니다."
        )
        Slider(
            value = settings.scanCount,
            onValueChange = { settings.scanCount = it },
            valueRange = 30f..400f
        )
        SettingTitle(
            "줄 두께",
            "빛나는 사이에 비해 어두운 줄이 얼마나 굵은지입니다. " +
                "줄이 굵으면 빛 가장자리가 둥글게 변합니다."
        )
        Slider(
            value = settings.scanThickness,
            onValueChange = { settings.scanThickness = it },
            valueRange = 0.1f..0.8f
        )
    }

    if (!settings.holographic) return

    SwitchSetting(
        "색 번짐", "링 주위를 떠도는 청록·자홍빛 가장자리입니다.",
        settings.fringes
    ) { settings.fringes = it }
    if (settings.fringes) {
        SettingTitle("번짐 넓이", "흰 링에서 색이 얼마나 떨어져 있는지입니다.")
        Slider(value = settings.fringeSize, onValueChange = { settings.fringeSize = it }, valueRange = 0.2f..3f)
        SettingTitle("번짐 움직임", "색이 떠도는 속도입니다. 맨 왼쪽이면 멈춥니다.")
        Slider(value = settings.fringeSpeed, onValueChange = { settings.fringeSpeed = it }, valueRange = 0f..3f)
    }

    SwitchSetting("잔상", "눈이 움직일 때 뒤에 남는 흐릿한 색 그림자입니다.", settings.trail) {
        settings.trail = it
    }
    if (settings.trail) {
        SettingTitle("잔상 길이", "")
        Slider(
            value = settings.trailLength,
            onValueChange = { settings.trailLength = it },
            valueRange = 2f..15f
        )
    }

    SettingTitle("빛무리", "링 주위의 부드러운 후광입니다. 맨 왼쪽이면 꺼집니다.")
    Slider(value = settings.glow, onValueChange = { settings.glow = it }, valueRange = 0f..3f)

    SettingTitle("무지개 윤기", "흰색 위에 파스텔빛이 일렁입니다. 맨 왼쪽이면 꺼집니다.")
    Slider(value = settings.sheen, onValueChange = { settings.sheen = it }, valueRange = 0f..1.6f)

    SwitchSetting("밝은 테두리", "링 가장자리를 따라가는 가는 밝은 선입니다.", settings.edges) {
        settings.edges = it
    }
    SwitchSetting("반짝임", "테두리를 따라 작은 빛이 미끄러집니다.", settings.glint) {
        settings.glint = it
    }
}

// The eyes on their own (settings preview, welcome setup): they look about like real eyes:
// short glances, now and then a bigger look around or straight at you, landing with a tiny
// overshoot, and blinking every few seconds
@Composable
fun EyePreview(settings: Settings, modifier: Modifier) {
    val screenHeight = with(LocalDensity.current) {
        LocalConfiguration.current.screenHeightDp.dp.toPx()
    }
    var time by remember { mutableFloatStateOf(0f) }
    var lookX by remember { mutableFloatStateOf(0f) }
    var lookY by remember { mutableFloatStateOf(0f) }
    var open by remember { mutableFloatStateOf(1f) }
    val trails = remember { mapOf(-1 to ArrayDeque<EyeShape>(), 1 to ArrayDeque<EyeShape>()) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        var last = start
        var targetX = 0f
        var targetY = 0f
        var speedX = 0f
        var speedY = 0f
        var nextLook = 600L
        var nextBlink = 1500L
        var blinkAt = -1000L
        while (true) {
            val now = withFrameNanos { it }
            val ms = (now - start) / 1_000_000L
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            last = now
            time = ms / 1000f
            if (ms >= nextLook) {
                val pick = Random.nextFloat()
                when {
                    pick < 0.3f -> { targetX = 0f; targetY = 0f }  // back to you
                    pick < 0.8f -> {  // a small glance nearby
                        targetX = (targetX + (Random.nextFloat() - 0.5f) * 0.6f).coerceIn(-0.8f, 0.8f)
                        targetY = (targetY + (Random.nextFloat() - 0.5f) * 0.4f).coerceIn(-0.5f, 0.5f)
                    }
                    else -> {  // a bigger look around, often with a blink, like real eyes
                        targetX = (Random.nextFloat() - 0.5f) * 1.8f
                        targetY = (Random.nextFloat() - 0.5f) * 1f
                        if (Random.nextBoolean()) blinkAt = ms
                    }
                }
                nextLook = ms + Random.nextLong(700, 2800)
            }
            // Springy follow: about 2.6 bounces a second, damped to a small overshoot
            speedX += (267f * (targetX - lookX) - 20f * speedX) * dt
            speedY += (267f * (targetY - lookY) - 20f * speedY) * dt
            lookX += speedX * dt
            lookY += speedY * dt
            if (ms >= nextBlink) {
                blinkAt = ms
                nextBlink = ms + Random.nextLong(2000, 6000)
            }
            val sinceBlink = ms - blinkAt
            open = when {
                sinceBlink < 90 -> 1f - sinceBlink / 90f
                sinceBlink < 230 -> (sinceBlink - 90) / 140f
                else -> 1f
            }.coerceIn(0.05f, 1f)
        }
    }
    Canvas(modifier.background(Color.Black)) {
        val unit = size.minDimension
        val eyeSize = unit * 0.32f * settings.eyeSize
        val ringWidth = unit * 0.32f * 0.15f * settings.ringThickness
        val turn = abs(lookX)
        for (side in listOf(-1, 1)) {
            // The far eye a little smaller; both narrower to the side, shorter up or down
            val sideScale = 1f - 0.12f * lookX * side
            val eye = EyeShape(
                x = size.width / 2f + lookX * size.width * 0.16f + side * eyeSize * (0.85f - 0.2f * turn),
                y = size.height / 2f + lookY * size.height * 0.16f,
                width = eyeSize * sideScale * (1f - 0.25f * turn),
                height = eyeSize * sideScale * (1f - 0.3f * abs(lookY)) * open
            )
            val trail = trails.getValue(side)
            drawEye(eye, trail, ringWidth, 1f, time, side, settings)
            trail.addLast(eye)
            while (trail.size > settings.trailLength.toInt()) trail.removeFirst()
        }
        // Same line spacing as the real eyes, which fill the whole screen height
        if (settings.scanLines) drawScanLines(screenHeight / settings.scanCount, settings.scanThickness)
    }
}

// Appliance mode: start by itself, stay on screen, come back after a problem.
// Also shown in the welcome setup.
@Composable
fun ApplianceSettings(settings: Settings) {
    val context = LocalContext.current
    val activity = context as? Activity
    // Android's "Display over other apps" permission, checked again when you come back from
    // Android's settings page
    var canOpenItself by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            canOpenItself = android.provider.Settings.canDrawOverlays(context)
            delay(1000)
        }
    }
    fun askToOpenItself() {
        context.startActivity(
            Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:${context.packageName}".toUri()
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    SwitchSetting(
        "휴대폰을 켜면 시작",
        "휴대폰이 다시 시작되면 Orbit이(가) 스스로 열립니다. Android에서는 \"다른 앱 위에 표시\" " +
            "권한이 있어야 해서 이를 요청합니다. 다른 용도로는 쓰지 않습니다.",
        settings.autoStart
    ) { on ->
        settings.autoStart = on
        if (on && !canOpenItself) askToOpenItself()
    }
    if (settings.autoStart && !canOpenItself) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Orbit에 \"다른 앱 위에 표시\"를 허용해야 스스로 열릴 수 있습니다.",
                color = Accent, fontSize = 14.sp, modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { askToOpenItself() }) { Text("허용") }
        }
    }

    SwitchSetting(
        "Orbit에 고정",
        "Orbit을 화면에 붙잡아 두어 홈이나 뒤로 가기로 실수로 벗어나지 않게 합니다(Android의 " +
            "\"앱 고정\"). 벗어나려면 뒤로 가기와 최근 앱을 함께 누르거나 Android 안내를 따르세요. " +
            "삼성: 설정 → 보안 및 개인정보 보호 → 추가 보안 설정 → 앱 고정을 먼저 켜세요.",
        settings.pinned
    ) { on ->
        settings.pinned = on
        try {
            if (on) activity?.startLockTask() else activity?.stopLockTask()
        } catch (e: Exception) {
            Log.w("Orbit", "Pinning failed", e)
        }
    }

    SwitchSetting(
        "문제가 생기면 다시 열기",
        "Orbit이(가) 멈추면 스스로 다시 열립니다(1분 안에 또 멈추면 제외).",
        settings.comeBack
    ) { settings.comeBack = it }
}

@Composable
fun NeckSettings(settings: Settings, neck: Neck, gemini: GeminiLive, onFindScreen: () -> Unit) {
    // Live view of what the neck is doing, refreshed 10 times a second
    var status by remember { mutableStateOf(neck.link.status) }
    var pan by remember { mutableFloatStateOf(neck.pan) }
    var tilt by remember { mutableFloatStateOf(neck.tilt) }
    LaunchedEffect(Unit) {
        while (true) {
            status = neck.link.status
            pan = neck.pan
            tilt = neck.tilt
            delay(100)
        }
    }
    // Leaving this tab always lets go of "hold straight ahead" (and ends the voice test)
    DisposableEffect(Unit) {
        onDispose {
            neck.holdStill = false
            neck.voice.stop()
        }
    }
    var holding by remember { mutableStateOf(false) }

    val askBluetooth = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            neck.link.start()
        } else {
            settings.neckOn = false
            status = "Bluetooth 권한이 허용되지 않아 목을 연결할 수 없습니다"
        }
    }

    SwitchSetting(
        "목",
        "Orbit을 좌우·상하로 움직이는 목(서보 2개와 ESP32 보드)에 앉힐 수 있습니다. 사람 쪽으로 " +
            "고개를 돌리고 감정을 표현합니다. 목의 전원이 켜진 뒤 이 스위치를 켜세요. 페어링 없이 " +
            "휴대폰이 Bluetooth로 직접 찾습니다. 꺼져 있어도 동작 계산과 아래 표시는 됩니다.",
        settings.neckOn
    ) { on ->
        settings.neckOn = on
        if (!on) {
            neck.link.stop()
        } else if (neck.link.hasPermission()) {
            neck.link.start()
        } else {
            askBluetooth.launch(NeckLink.permissions().toTypedArray())
        }
    }
    Text(status, color = Accent, fontSize = 16.sp)
    if (settings.neckOn) {
        OutlinedButton(onClick = { neck.link.forget() }) { Text("목 다시 찾기") }
        NeckUpdate(neck.link)
    }
    VoiceDirectionTest(neck.voice, settings)

    SettingTitle(
        "고개가 향하는 곳",
        "점은 고개가 가리키는 곳, 십자는 정면입니다. 아래 동작을 해 보세요."
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(240.dp).height(120.dp).background(Color.Black)) {
            // The box is the whole allowed range; the cross is straight ahead
            val range = settings.panRange
            val middleY = size.height * settings.tiltUp / (settings.tiltUp + settings.tiltDown)
            drawLine(Color.DarkGray, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height))
            drawLine(Color.DarkGray, Offset(0f, middleY), Offset(size.width, middleY))
            drawRect(Color.Gray, style = Stroke(2f))
            val x = size.width / 2f + pan / range * size.width / 2f
            val y = middleY + if (tilt >= 0f) {
                tilt / settings.tiltDown * (size.height - middleY)
            } else {
                tilt / settings.tiltUp * middleY
            }
            drawCircle(Accent, radius = 10f, center = Offset(x, y))
        }
        Spacer(Modifier.width(24.dp))
        Column {
            Text("좌우: ${pan.roundToInt()}°", color = Color.White, fontSize = 18.sp)
            Text(
                "위아래: ${(-tilt).roundToInt()}° ${if (tilt > 0.5f) "(아래)" else if (tilt < -0.5f) "(위)" else ""}",
                color = Color.White,
                fontSize = 18.sp
            )
        }
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for ((label, move) in listOf(
            "끄덕이기" to "nod", "좌우로 흔들기" to "shake_head", "기쁨" to "happy",
            "슬픔" to "sad", "궁금함" to "curious", "다른 곳 보기" to "look_away"
        )) {
            OutlinedButton(onClick = { gemini.showExpression(move) }) { Text(label) }
        }
    }
    SettingTitle(
        "얼마나 바짝 쫓아보는지",
        "강아지처럼: 가까우면 작고 부드럽게 얼굴을 가운데에 두고, 방 건너편에서는 느슨하게 봅니다. " +
            "'바짝'은 아주 작은 움직임에도 가운데로 다시 맞춥니다."
    )
    ChoiceRow {
        Choice("바짝", settings.watchZone < 0.08f) { settings.watchZone = 0.06f }
        Choice("자연스럽게", settings.watchZone in 0.08f..0.14f) { settings.watchZone = 0.10f }
        Choice("느슨하게", settings.watchZone > 0.14f) { settings.watchZone = 0.18f }
    }
    SettingTitle(
        "회전 속도: ${"%.1f".format(settings.neckFollow)}",
        "고개를 돌릴 때 얼마나 빠르게 도는지입니다."
    )
    Slider(value = settings.neckFollow, onValueChange = { settings.neckFollow = it }, valueRange = 0.3f..2f)

    SettingTitle("회전 범위: ±${settings.panRange.roundToInt()}°", "좌우로 가장 멀리 도는 각도.")
    Slider(value = settings.panRange, onValueChange = { settings.panRange = it }, valueRange = 15f..90f)
    SettingTitle("위 보기: ${settings.tiltUp.roundToInt()}°", "뒤로 가장 젖히는 각도.")
    Slider(value = settings.tiltUp, onValueChange = { settings.tiltUp = it }, valueRange = 5f..40f)
    SettingTitle("아래 보기: ${settings.tiltDown.roundToInt()}°", "앞으로 가장 숙이는 각도.")
    Slider(value = settings.tiltDown, onValueChange = { settings.tiltDown = it }, valueRange = 5f..45f)

    SettingTitle(
        "설정하기",
        "1) '정면 유지'를 누릅니다. 2) 휴대폰이 정면을 똑바로 보고 수평이 될 때까지 아래 두 슬라이더를 " +
            "조절합니다. 3) '정면 유지'를 다시 눌러 놓습니다. 고개가 사람 쪽이 아니라 반대로 돌면 " +
            "'회전 반전'(또는 '기울기 반전')을 켜세요."
    )
    Choice(if (holding) "정면 유지 중 · 눌러서 놓기" else "정면 유지", holding) {
        holding = !holding
        neck.holdStill = holding
    }
    SettingTitle("정면 회전 서보: ${settings.panCenter.roundToInt()}°", "")
    Slider(value = settings.panCenter, onValueChange = { settings.panCenter = it }, valueRange = 90f..180f)
    SettingTitle("정면 기울기 서보: ${settings.tiltCenter.roundToInt()}°", "")
    Slider(value = settings.tiltCenter, onValueChange = { settings.tiltCenter = it }, valueRange = 45f..135f)
    SwitchSetting("회전 반전", "고개가 반대쪽으로 돌면 켜세요.", settings.flipPan) {
        settings.flipPan = it
    }
    SwitchSetting("기울기 반전", "고개가 반대로 기울면 켜세요.", settings.flipTilt) {
        settings.flipTilt = it
    }

    ScreenSpotSettings(settings, neck, gemini, onFindScreen)
}

// "Your screen": show Orbit where your computer screen is, so it can turn and look at it
@Composable
fun ScreenSpotSettings(settings: Settings, neck: Neck, gemini: GeminiLive, onFindScreen: () -> Unit) {
    var aiming by remember { mutableStateOf(false) }
    var aim by remember { mutableStateOf(settings.screenPan to settings.screenTilt) }
    var view by remember { mutableStateOf<ImageBitmap?>(null) }
    DisposableEffect(Unit) { onDispose { neck.manualAim = null } }

    SettingTitle(
        "내 화면",
        "\"이거 어때?\"라고 물으면 Orbit이(가) 컴퓨터 화면 쪽으로 돌아 직접 카메라로 봅니다" +
            "(컴퓨터에 설치할 것은 없습니다). '내 화면 찾기'를 누르거나 \"오비, 내 화면 찾아\"라고 " +
            "말하세요. 스스로 둘러보다가(약 1분) 화면을 향하고, 음성으로 미세 조정을 안내합니다" +
            "(\"조금 왼쪽\", \"위\", \"딱 좋아\"). 후면 카메라로 보기 때문에(기기 → 컴퓨터 화면 보기) " +
            "화면이 뒤나 옆에 있어도 사람을 마주 볼 수 있습니다. 화면이 높이 있으면 '아래 보기'(위)를 " +
            "더 키우세요: 고개를 숙일수록 후면 카메라가 위를 봅니다."
    )
    Button(onClick = onFindScreen, enabled = settings.neckOn) { Text("내 화면 찾기") }
    Text(
        if (settings.screenSpotSet) "저장됨: 좌우 ${settings.screenPan.toInt()}°, 위아래 ${(-settings.screenTilt).toInt()}°"
        else "아직 설정 안 됨",
        color = Accent
    )
    if (!aiming) {
        OutlinedButton(onClick = {
            aiming = true
            aim = settings.screenPan to settings.screenTilt
            neck.manualAim = aim
        }) { Text("직접 맞추기") }
        return
    }
    fun nudge(dPan: Float, dTilt: Float) {
        aim = (aim.first + dPan).coerceIn(-settings.panRange, settings.panRange) to
            (aim.second + dTilt).coerceIn(-settings.tiltUp, settings.tiltDown)
        neck.manualAim = aim
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { nudge(-5f, 0f) }) { Text("◀") }
        OutlinedButton(onClick = { nudge(0f, -4f) }) { Text("▲") }
        OutlinedButton(onClick = { nudge(0f, 4f) }) { Text("▼") }
        OutlinedButton(onClick = { nudge(5f, 0f) }) { Text("▶") }
        Text("좌우 ${aim.first.toInt()}°, 위아래 ${(-aim.second).toInt()}°", color = Color.White)
    }
    Text(
        "화면이 화살표보다 더 멀리 있나요? 위의 회전 범위를 늘리세요. ◀가 반대로 움직여도 " +
            "괜찮습니다. 고개가 움직이는 대로 따라가면 됩니다.",
        color = Muted, fontSize = 14.sp
    )
    ChoiceRow {
        OutlinedButton(onClick = {
            gemini.onLook?.invoke(true) { photo ->
                view = photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
            }
        }) { Text("화면 확인") }
        Button(onClick = {
            settings.screenPan = aim.first
            settings.screenTilt = aim.second
            settings.screenSpotSet = true
            neck.manualAim = null
            aiming = false
        }) { Text("저장") }
        TextButton(onClick = {
            neck.manualAim = null
            aiming = false
        }) { Text("취소") }
    }
    view?.let {
        Image(
            it, contentDescription = "Orbit 카메라에 보이는 화면",
            modifier = Modifier.width(320.dp).height(180.dp)
        )
    }
}

@Composable
fun ComputerSettings(settings: Settings, desk: DeskLink) {
    val name = settings.companionName.ifBlank { "Orbit" }
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var testResult by remember { mutableStateOf("") }
    // The code is only needed while pairing, so it isn't saved. (Versions before pairing saved
    // it: it's filled in here, so after updating, tapping Pair is enough.)
    var code by remember { mutableStateOf(settings.deskCode) }
    // How the agent-news connection is doing (checked once a second while this page is open)
    var agentState by remember { mutableStateOf(desk.agentState) }
    LaunchedEffect(Unit) {
        while (true) {
            agentState = desk.agentState
            delay(1000)
        }
    }

    SwitchSetting(
        "컴퓨터 화면 보기 (물어볼 때)",
        "\"이거 어때?\" 또는 \"이 오류 좀 봐 줘\"라고 말하면 ${name}이(가) 화면 쪽으로 돌아 사진 한 " +
            "장을 찍고 이야기합니다. 컴퓨터에 설치할 것은 없습니다. 스스로는 절대 보지 않습니다. 목이 " +
            "필요합니다: 기기 → 목 → 내 화면에서 화면 위치를 알려 주세요.",
        settings.screenLookOn
    ) { settings.screenLookOn = it }
    if (settings.screenLookOn) {
        SwitchSetting(
            "화면에는 후면 카메라 사용",
            "${name}이(가) 사람을 마주 보기 때문에 화면은 보통 뒤나 옆에 있습니다. 휴대폰 후면 카메라가 " +
                "화면을 보며 전면 카메라는 사람을 봅니다. 화면이 $name 앞에 있으면 끄세요. " +
                "(바꾸면 화면을 다시 찾아야 합니다.)",
            settings.screenBackCamera
        ) {
            settings.screenBackCamera = it
            settings.screenSpotSet = false
        }
        Text(
            when {
                !settings.neckOn -> "목 연결 대기 중 (기기 → 목)."
                !settings.screenSpotSet -> "다음: \"오비, 내 화면 찾아\"라고 말하세요(또는 기기 → 목 → 내 화면 찾기)."
                else -> "✓ 준비됨: 화면 위치를 알고 있습니다."
            },
            color = Accent
        )
    }

    SwitchSetting(
        "컴퓨터에 Orbit Desk",
        "컴퓨터용 작은 무료 프로그램입니다(Orbit GitHub의 desk 폴더). ${name}이(가) 화면 사진 대신 " +
            "진짜 스크린샷을 받고, 컴퓨터의 코딩 에이전트나 스크립트가 ${name}을(를) 통해 알릴 수 " +
            "있습니다. 같은 홈 네트워크가 필요합니다.",
        settings.deskOn
    ) { settings.deskOn = it }

    if (settings.deskOn) {
        SettingTitle(
            "설정하기",
            "1) 컴퓨터에서 Orbit Desk를 실행합니다(Orbit GitHub 페이지의 desk 폴더에 프로그램과 절차가 " +
                "있습니다). 2) '내 컴퓨터 찾기'를 누릅니다. 3) 표시되는 페어링 코드를 입력하고 " +
                "'페어링'을 누릅니다(한 번만 하면 그 뒤로는 암호화된 연결입니다). 4) 테스트."
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                searching = true
                found = null
                desk.find {
                    found = it
                    searching = false
                }
            }, enabled = !searching) { Text(if (searching) "찾는 중…" else "내 컴퓨터 찾기") }
            if (settings.deskSecret.isNotBlank() && settings.deskName.isNotBlank()) {
                Text("페어링됨: ${settings.deskName}", color = Color.White)
            }
        }
        found?.let { list ->
            if (list.isEmpty()) {
                Text(
                    "찾지 못했습니다. Orbit Desk가 실행 중이고 휴대폰이 같은 Wi-Fi인가요? " +
                        "표시된 주소를 직접 입력해도 됩니다.",
                    color = Muted
                )
            }
            list.forEach { (computer, address) ->
                OutlinedButton(onClick = {
                    settings.deskAddress = address
                    settings.deskName = computer
                    found = null
                }) { Text("$computer  ($address)") }
            }
        }
        OutlinedTextField(
            value = settings.deskAddress,
            onValueChange = { settings.deskAddress = it.trim() },
            singleLine = true,
            label = { Text("컴퓨터 주소") },
            placeholder = { Text("예: 192.168.1.23:$DESK_PORT") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
                singleLine = true,
                label = { Text("페어링 코드") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                testResult = "페어링 중…"
                desk.pair(code) {
                    testResult = it
                    if (it.startsWith("✓")) code = ""
                }
            }, enabled = settings.deskAddress.isNotBlank() && code.length == 6) { Text("페어링") }
            if (settings.deskSecret.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    testResult = "테스트 중…"
                    desk.test { testResult = it }
                }, enabled = settings.deskAddress.isNotBlank()) { Text("테스트") }
            }
        }
        if (testResult.isNotEmpty()) Text(testResult, color = Accent)

        if (settings.screenLookOn) {
            SwitchSetting(
                "화면 사진에 사용",
                "진짜 스크린샷이라 글자가 선명하고 각도와 무관합니다. 끄면 ${name}이(가) 카메라를 씁니다.",
                settings.deskScreen
            ) { settings.deskScreen = it }
        }

        SwitchSetting(
            "코딩 에이전트가 알리게 하기",
            "컴퓨터의 코딩 에이전트(Antigravity, Cursor, Codex, Claude Code…)나 스크립트가 끝나거나 " +
                "막히거나 결정이 필요할 때 ${name}이(가) 보며 알려 줍니다. 자리를 비웠으면 돌아왔을 때 " +
                "알려 줍니다. 파란 빛은 에이전트가 기다리는 중이라는 뜻입니다. 에이전트 설정은 desk " +
                "폴더 README를 보세요.",
            settings.agentsOn
        ) { settings.agentsOn = it }
        if (settings.agentsOn) {
            SwitchSetting(
                "소식 소리 내어 말하기",
                "${name}의 목소리로 말합니다(짧은 소식 문구가 Gemini로 가서 음성으로 변환됩니다). 끄면 " +
                    "눈빛과 소리만 냅니다. 집중 세션 중에는 \"확인 필요\"와 문제만 말합니다.",
                settings.agentSpeak
            ) { settings.agentSpeak = it }
            Text(agentState, color = Accent)
            Text(
                "컴퓨터에서 시험해 보기:  python orbit_desk.py notify done \"Hello from my computer\"",
                color = Muted
            )
        }

        SettingTitle("컴퓨터가 어느 쪽인가요?", "${name}이(가) 화면을 볼 때 그쪽을 힐끗봅니다.")
        ChoiceRow {
            Choice("왼쪽", settings.deskOnLeft) { settings.deskOnLeft = true }
            Choice("오른쪽", !settings.deskOnLeft) { settings.deskOnLeft = false }
        }
        SettingTitle(
            "개인정보",
            "Orbit Desk를 쓰면 사진이 홈 네트워크를 통해 컴퓨터에서 이 휴대폰으로, 그리고 물어볼 때만 " +
                "Gemini로 갑니다. 컴퓨터에서 모든 조회와 에이전트 소식을 볼 수 있고 언제든 멈출 수 " +
                "있습니다. 에이전트는 짧은 소식과 반응만 보낼 수 있으며 사진, 소리, 화면은 보낼 수 " +
                "없습니다. 회사 컴퓨터에서는 한 번 더 생각하세요. 회사의 규칙이 적용됩니다."
        )
    }
}

// 0 -> "midnight", 7 -> "7 AM", 12 -> "noon", 22 -> "10 PM" (used in the English weather text)
fun hourLabel(hour: Int) = when {
    hour == 0 -> "midnight"
    hour < 12 -> "$hour AM"
    hour == 12 -> "noon"
    else -> "${hour - 12} PM"
}

// The Korean day-time label for the settings screen: 0 -> 자정, 7 -> 오전 7시, 12 -> 정오, 22 -> 오후 10시
fun hourLabelKo(hour: Int) = when {
    hour == 0 -> "자정"
    hour < 12 -> "오전 ${hour}시"
    hour == 12 -> "정오"
    else -> "오후 ${hour - 12}시"
}

@Composable
fun AboutPage() {
    SettingTitle("Orbit", "오픈소스 AI 책상 친구. 휴대폰이 얼굴입니다.")
    Text("Made by Mike Warren (dinosaurmike) and contributors · MIT license", color = Muted)
    Text("github.com/dinosaurmike/Orbit", color = Accent)
    Text(
        "버전 ${BuildConfig.VERSION_NAME}",
        color = Muted
    )

    SettingTitle("손동작", "눈 화면에서:")
    Text("•  탭: 대화 시작 또는 끝내기", color = Color.White)
    Text("••  두 번 탭: 잠자기 또는 깨우기 (사람이 돌아오면 스스로 깨어납니다)", color = Color.White)
    Text("—  길게 누르기: 이 설정 열기", color = Color.White)
    Text("눈 위를 쓰다듬기: 골골거립니다", color = Color.White)
    Text("손동작 (켜면): 손 흔들기, 좋아요/싫어요, ✌, 🤟, 입에 손가락(\"쉿\")", color = Color.White)

    SettingTitle("할 수 있는 말", "대화 중:")
    Text("\"잘 자\" 또는 \"자라\": 잠자기 (마이크 꺼짐, 돌아오면 깨어납니다)", color = Color.White)
    Text("\"privacy mode\"(프라이버시 모드): 두 번 탭할 때까지 카메라와 마이크 완전 끄기", color = Color.White)
    Text("\"잘 가\" 또는 \"그만\": 듣기 멈추기", color = Color.White)
    Text("\"더 크게\" / \"더 작게\": 볼륨 조절", color = Color.White)
    Text("\"20분 뒤에 … 알려 줘\" / \"5분 타이머\": 소리로 알려 줍니다", color = Color.White)
    Text("\"내 책상에 뭐 있어?\": 아래를 봅니다 (목이 연결되어 있으면 고개를 숙입니다)", color = Color.White)
    Text("\"이거 어때?\": 컴퓨터 화면 쪽으로 돌아봅니다", color = Color.White)
    Text("\"내 화면 찾아\": 컴퓨터 화면을 둘러봅니다 (목 필요)", color = Color.White)
    Text("\"25분 집중 도와줘\": 차분하고 조용히 곁을 지키고 끝나면 축하합니다", color = Color.White)
    Text("\"이건 사라야\": 얼굴을 익힙니다 (누가 누구인지 알기가 켜져 있을 때)", color = Color.White)
    Text("\"이번 주에 뭐 했지?\": 짧게 되돌아봅니다", color = Color.White)
    Text("\"내 생일은 …\": 축하해 줍니다", color = Color.White)
    Text("\"하이 오비\" 또는 \"헤이 오빗\": 둘 다 됩니다", color = Color.White)
    Text("\"돌아오면 인사하지 마\": 인사를 끄거나 다시 켭니다", color = Color.White)

    SettingTitle("개인정보", "휴대폰에 남는 것과 남지 않는 것.")
    Text(
        "잠자는 동안에는 1초에 한 번, 휴대폰 안에서 얼굴만 확인해 돌아오면 깨어납니다. 마이크는 " +
            "꺼져 있습니다. \"privacy mode\"라고 말하면 카메라도 끕니다.",
        color = Color.White
    )
    Text("얼굴 추적은 전부 이 휴대폰 안에서만 하며 카메라 영상은 밖으로 나가지 않습니다.", color = Color.White)
    Text(
        "음성은 대화 중에만(탭한 뒤) Google의 Gemini로 전송됩니다.",
        color = Color.White
    )
    Text(
        "사진은 물어볼 때만 찍고(또는 \"눈에 띄는 것\"을 켜면 하루 한 번 다가올 때), 한 장씩 " +
            "Gemini로 보냅니다.",
        color = Color.White
    )
    Text(
        "컴퓨터 화면은 물어볼 때만(Orbit Desk 설정 시) 한 장씩 봅니다. 컴퓨터에서 모든 조회를 볼 수 " +
            "있고 공유를 멈출 수 있습니다.",
        color = Color.White
    )
    Text(
        "기억 메모는 이 휴대폰에 저장되고 대화가 시작될 때 Gemini로 전송됩니다. 개인정보 페이지에서 " +
            "보거나 지울 수 있습니다.",
        color = Color.White
    )
}

// The neck's firmware: which version it runs, and a one-tap update when the app has a newer one
@Composable
private fun NeckUpdate(link: NeckLink) {
    var firmware by remember { mutableIntStateOf(link.firmware) }
    var progress by remember { mutableFloatStateOf(0f) }
    var updating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var available by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            firmware = link.firmware
            progress = link.updateProgress
            updating = link.updating
            message = link.updateStatus
            available = link.updateAvailable()
            delay(200)
        }
    }
    if (!link.connected && message.isEmpty()) return
    val bundled = link.bundledVersion()
    Text(
        "목 펌웨어: " + (if (firmware > 0) "버전 $firmware" else "확인 중…") +
            when {
                bundled == 0 -> ""
                bundled > firmware -> "  ·  버전 $bundled 설치 준비됨"
                else -> "  ·  최신"
            },
        color = Muted, fontSize = 14.sp
    )
    if (link.bundledNote.isNotEmpty()) Text(link.bundledNote, color = Muted, fontSize = 13.sp)
    if (firmware == 1 && bundled > 1) {
        Text(
            "첫 버전은 Bluetooth로 업데이트할 수 없습니다. USB 케이블로 버전 ${bundled}을(를) 한 번 올린 " +
                "뒤(neck/NECK_SETUP.md)부터는 여기서 업데이트합니다.",
            color = Muted, fontSize = 14.sp
        )
    }
    if (available) {
        Button(onClick = { link.update() }) { Text("목 업데이트 (약 1분)") }
    }
    if (updating) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    }
    if (message.isNotEmpty()) Text(message, color = Accent, fontSize = 14.sp)
}

// Test: can this phone tell which way a voice comes from? (Its two microphones, one at each end.)
@Composable
private fun VoiceDirectionTest(voice: VoiceDirection, settings: Settings) {
    var running by remember { mutableStateOf(false) }
    var direction by remember { mutableFloatStateOf(0f) }
    var fresh by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    var stereo by remember { mutableStateOf<Boolean?>(null) }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            running = voice.running
            direction = voice.direction
            fresh = System.currentTimeMillis() - voice.directionAt < 1500
            level = voice.level
            stereo = voice.stereo
            status = voice.status
            voice.flip = settings.voiceFlip
            delay(80)
        }
    }
    SettingTitle(
        "소리 방향으로 고개 돌리기 (테스트)",
        "이 휴대폰이 소리 방향을 알 수 있을까요? 시작을 누르고 왼쪽, 정면, 오른쪽(팔 길이 이상 떨어져서)에서 " +
            "말하거나 손뼉을 쳐 보세요. 점이 따라와야 합니다. 테스트 중에는 평소 마이크(와 호출어)가 " +
            "잠시 멈춥니다."
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { if (running) voice.stop() else voice.start() }) { Text(if (running) "멈추기" else "테스트 시작") }
        if (running) Text(status, color = Muted, fontSize = 14.sp)
    }
    if (running) {
        Text(
            when (stereo) {
                null -> "진짜 스테레오 확인 중… 소리를 내 보세요"
                true -> "✓ 진짜 스테레오: 양쪽이 다르게 듣습니다"
                false -> "✗ 양쪽이 똑같습니다: 이 휴대폰은 이 방식으로 방향을 알 수 없습니다"
            },
            color = if (stereo == false) Color(0xFFFF8A80) else Accent, fontSize = 14.sp
        )
        // Left … right, with the dot where it thinks you are (bright when it just heard you)
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val y = size.height / 2f
            drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.4f), Offset(size.width / 2f, y - 8.dp.toPx()), Offset(size.width / 2f, y + 8.dp.toPx()), 2.dp.toPx())
            val x = size.width / 2f + direction * size.width / 2f * 0.95f
            drawCircle(Accent.copy(alpha = if (fresh) 1f else 0.3f), 9.dp.toPx(), Offset(x, y))
            drawRect(Accent.copy(alpha = 0.5f), Offset(0f, size.height - 3.dp.toPx()), Size(size.width * level, 3.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("왼쪽", color = Muted, fontSize = 12.sp)
            Text("오른쪽", color = Muted, fontSize = 12.sp)
        }
    }
    SwitchSetting("좌우 바꾸기", "점이 반대 방향으로 가면 켜세요.", settings.voiceFlip) {
        settings.voiceFlip = it
    }
}
