package com.example.companion2

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant

// ---------------- The five settings pages ----------------
//
// Each page starts with the few things most people change, then "More…" groups that open for
// everything else. Talking to Orbit changes many of these too ("don't greet me", "louder").

// A group of finer settings that starts closed, so each page stays simple
@Composable
fun MoreOptions(label: String, startOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(startOpen) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF15181F))
            .clickable { open = !open }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
        Text(if (open) "숨기기 ▴" else "보기 ▾", color = Muted, fontSize = 14.sp)
    }
    if (open) {
        Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

// A highlighted card with a title and a few lines
@Composable
fun InfoCard(title: String, text: String, content: @Composable () -> Unit = {}) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Accent.copy(alpha = 0.08f))
            .border(1.dp, Accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text(text, fontSize = 14.sp, color = Muted, lineHeight = 20.sp)
        content()
    }
}

// ---- Orbit: who it is ----

@Composable
fun OrbitPage(
    settings: Settings,
    mic: Microphone,
    gemini: GeminiLive,
    wake: WakeWord,
    life: InnerLife,
    sounds: Sounds,
    weather: Weather,
    gestures: Gestures,
    onHatch: () -> Unit,
    onTryMove: (IdleMove) -> Unit
) {
    val name = settings.companionName.ifBlank { "Orbit" }
    if (!gemini.hasKey()) {
        InfoCard("Gemini 키 없음", "${name}이(가) 말하려면 무료 키가 필요합니다. 기기 페이지에서 추가하세요.")
    }

    SettingTitle("이름", "스스로를 부르는 이름입니다.")
    OutlinedTextField(
        value = settings.companionName,
        onValueChange = { settings.companionName = it },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    SettingTitle("목소리", "목소리를 눌러 들어 보세요.")
    VoicePicker(settings, gemini)

    SettingTitle("성격", "행동하고 말하는 방식입니다.")
    ChoiceRow {
        PERSONALITIES.forEach { (label, text) ->
            Choice(PERSONALITY_LABELS[label] ?: label, settings.personality == text) {
                settings.personality = text
            }
        }
    }

    val lively = settings.liveliness
    SettingTitle(
        "활발함: " + when {
            lively < 0.08f -> "멈춤"
            lively < 0.4f -> "차분"
            lively < 0.75f -> "보통"
            else -> "활발"
        },
        "${name}이(가) 스스로 하는 정도입니다: 시선, 작은 습관, 하품, 반딧불. 맨 왼쪽이면 그저 바라봅니다."
    )
    Slider(
        value = lively,
        onValueChange = {
            settings.liveliness = it
            settings.habits = it >= 0.08f
        },
        valueRange = 0f..1f
    )

    SwitchSetting(
        "\"오비\"라고 말해서 대화하기",
        "이름을 부르면 듣습니다. 휴대폰 안에서만, 이 이름만 따로 학습한 작은 모델로 동작합니다" +
            "(다른 호출어는 처음에 무료 40MB 음성 모델을 내려받습니다). 눈을 눌러도 됩니다.",
        settings.wakeWordOn
    ) {
        settings.wakeWordOn = it
        if (it) wake.prepare()
    }
    if (settings.wakeWordOn) {
        SwitchSetting(
            "이름을 듣는 빠른 귀",
            "\"Orbit\", \"Orby\", \"Or-bee\"만 따로 학습한 작은 모델로, 이름을 다 말하자마자 반응합니다. " +
                "끄면 느린 음성 인식기를 대신 씁니다(다른 호출어에 필요).",
            settings.fastWake
        ) {
            settings.fastWake = it
            wake.prepare()
        }
        if (settings.fastWake) LearnMyVoice(settings, wake, name)
        SwitchSetting(
            "미리 연결",
            "${name}을(를) 마주 보고 말을 걸기 시작하면 Google에 바로 연결해 이름을 말하는 순간 더 빨리 " +
                "응답합니다. 이름을 말하지 않으면 한 말은 전송되지 않습니다.",
            settings.connectEarly
        ) { settings.connectEarly = it }
        SwitchSetting(
            "부르면 \"네?\"라고 대답",
            "이름을 듣는 순간 고른 목소리로 짧게 \"네?\" 또는 \"응?\"이라고 답합니다. 한 번 녹음해 " +
                "휴대폰에 보관합니다.",
            settings.wakeReply
        ) { settings.wakeReply = it }
        WakeWordCheck(wake)
    }

    SwitchSetting(
        "다가오면 인사하기",
        "잠시 자리를 비웠다가 돌아온 걸 보면 인사합니다. 짧은 대화가 시작됩니다.",
        settings.greet
    ) { settings.greet = it }
    if (settings.greet) {
        SettingTitle(
            "도착 인사",
            "${name}이(가) 사람이 다가오면 따뜻하게 건네는 한국어 인사입니다. 비워 두면 기본 인사를 사용합니다."
        )
        OutlinedTextField(
            value = settings.greetingText,
            onValueChange = { settings.greetingText = it },
            singleLine = true,
            placeholder = { Text(DEFAULT_GREETING) },
            modifier = Modifier.fillMaxWidth()
        )
        if (settings.greetingText != DEFAULT_GREETING) {
            TextButton(onClick = { settings.greetingText = DEFAULT_GREETING }) { Text("기본값으로 되돌리기") }
        }
    }

    // Reminders and timers set by voice, with a way to cancel each
    val pending = settings.reminderList()
    if (pending.isNotEmpty()) {
        SettingTitle("알림과 타이머", "음성으로 설정한 것입니다. 시간이 되면 ${name}이(가) 소리로 알려 줍니다.")
        val clock = java.time.format.DateTimeFormatter.ofPattern("EEE h:mm a")
        pending.forEach { reminder ->
            val time = java.time.Instant.ofEpochMilli(reminder.first).atZone(java.time.ZoneId.systemDefault())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${clock.format(time)}   ${reminder.second}", color = Ink, modifier = Modifier.weight(1f))
                TextButton(onClick = { settings.removeReminder(reminder) }) { Text("취소") }
            }
        }
    }

    MoreOptions("대화") {
        SettingTitle("성격 (직접 입력)", "원하면 문구를 고칠 수 있습니다. 다음 대화부터 적용됩니다.")
        OutlinedTextField(
            value = settings.personality,
            onValueChange = { settings.personality = it },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        SwitchSetting(
            "말 끊고 끼어들기",
            "${name}이(가) 말하는 도중에 끼어들 수 있습니다. 대화는 스피커폰 통화처럼 진행되어 자기 소리를 " +
                "걸러 냅니다. 스스로 말을 끊는 일이 잦으면 끄세요.",
            settings.allowInterrupt
        ) { settings.allowInterrupt = it }
        SwitchSetting(
            "자연스러운 대화",
            "목소리 느낌에 맞는 답변, 다른 사람과 이야기할 때는 조용히 있기. 키가 지원하지 않으면 스스로 " +
                "꺼집니다.",
            settings.naturalTalk
        ) { settings.naturalTalk = it }
        SwitchSetting("웹 검색", "뉴스, 경기 결과처럼 최신 정보를 찾아볼 수 있습니다.", settings.webSearch) {
            settings.webSearch = it
        }
        SwitchSetting("표정", "말할 때 눈으로 감정을 표현합니다.", settings.expressions) {
            settings.expressions = it
        }
        SwitchSetting("자막", "말하는 내용을 글자로 함께 보여 줍니다.", settings.captions) {
            settings.captions = it
        }
        SwitchSetting(
            "하단 안내 문구",
            "•  대화   ••  잠자기   —  설정처럼 아래에 작게 나타나는 글자입니다.",
            settings.showHints
        ) { settings.showHints = it }
        if (settings.greet) {
            SettingTitle("자리를 비운 뒤 인사하기: ${settings.greetAfter.toInt()}분", "")
            Slider(value = settings.greetAfter, onValueChange = { settings.greetAfter = it }, valueRange = 2f..60f)
        }
        SettingTitle(
            "조용하면 종료: ${settings.quietTimeout.toInt()}초",
            "아무도 말하지 않고 이만큼 지나면 대화가 스스로 끝나 무료 한도를 아낍니다."
        )
        Slider(value = settings.quietTimeout, onValueChange = { settings.quietTimeout = it }, valueRange = 10f..120f)
        SettingTitle(
            "음성 감지",
            "막대는 마이크 소리이고 흰 선이 말로 치는 기준입니다. 주변 소리가 말로 잡히면 올리고, " +
                "목소리를 놓치면 내리세요."
        )
        LevelMeter(mic, settings.voiceThreshold)
        Slider(value = settings.voiceThreshold, onValueChange = { settings.voiceThreshold = it }, valueRange = 0.02f..0.5f)
        if (settings.wakeWordOn) {
            SettingTitle("호출어", "쉼표로 구분하세요. 예: \"orbit, orby\"")
            OutlinedTextField(
                value = settings.wakePhrase,
                onValueChange = { settings.wakePhrase = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    MoreOptions("날씨") { WeatherSettings(settings, weather) }

    MoreOptions("소리와 습관") {
        SoundsAndHabits(settings, sounds, weather, gestures, onTryMove)
    }

    MoreOptions("나름의 생활") {
        OwnLife(settings, life, onHatch)
    }
}

// The live wake-word check: is sound reaching it, and what does it hear?
@Composable
private fun WakeWordCheck(wake: WakeWord) {
    var wakeStatus by remember { mutableStateOf(wake.status) }
    var wakeCheck by remember { mutableStateOf("") }
    var replyStatus by remember { mutableStateOf(VoiceSamples.replyStatus) }
    LaunchedEffect(Unit) {
        while (true) {
            wakeStatus = wake.status
            replyStatus = VoiceSamples.replyStatus
            val now = System.currentTimeMillis()
            wakeCheck = when {
                now - wake.lastWakeAt < 3000 -> "✓ 들었습니다!"
                !wakeStatus.startsWith("준비") -> ""
                now - wake.lastSoundAt > 2000 -> "소리가 들어오지 않습니다 (마이크 권한이 허용되어 있나요?)"
                wake.lastHeard.isEmpty() -> "듣는 중… 지금 말해 보세요"
                else -> "마지막으로 들은 말: \"${wake.lastHeard}\""
            }
            delay(300)
        }
    }
    Text(wakeStatus, color = Accent, fontSize = 14.sp)
    if (wakeCheck.isNotEmpty()) Text(wakeCheck, color = Muted, fontSize = 14.sp)
    if (replyStatus.isNotEmpty()) Text(replyStatus, color = Muted, fontSize = 14.sp)
}

@Composable
private fun SoundsAndHabits(
    settings: Settings,
    sounds: Sounds,
    weather: Weather,
    gestures: Gestures,
    onTryMove: (IdleMove) -> Unit
) {
    val name = settings.companionName.ifBlank { "Orbit" }
    var gestureStatus by remember { mutableStateOf(gestures.status) }
    LaunchedEffect(Unit) {
        while (true) {
            gestureStatus = gestures.status
            delay(300)
        }
    }

    SwitchSetting(
        "소리",
        "${name}만의 부드러운 소리: 시작, 깨기, 듣기, 잠자기, 알림.",
        settings.soundsOn
    ) { settings.soundsOn = it }
    if (settings.soundsOn) {
        SettingTitle("소리 크기", "")
        Slider(value = settings.soundVolume, onValueChange = { settings.soundVolume = it }, valueRange = 0.05f..1f)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, sound) in listOf(
                "시작" to Sound.WHOOSH, "깨기" to Sound.CHIRP, "듣기" to Sound.LISTEN,
                "대화 끝" to Sound.END, "알림" to Sound.CHIME, "타이머" to Sound.TIMER,
                "잠자기" to Sound.SIGH, "하품" to Sound.YAWN, "골골" to Sound.PURR
            )) {
                OutlinedButton(onClick = { sounds.play(sound) }) { Text(label) }
            }
        }
    }
    Text("습관 하나 해 보기 (눈에 표시됩니다):", color = Muted, fontSize = 14.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (move in IDLE_MOVES) {
            OutlinedButton(onClick = { onTryMove(move) }) { Text(move.name.replace('_', ' ')) }
        }
    }
    SwitchSetting("미소 돌려주기", "당신이 웃으면 함께 웃습니다.", settings.smileBack) { settings.smileBack = it }
    SwitchSetting("쓰다듬기", "눈 위를 쓰다듬으면 골골거립니다.", settings.petting) { settings.petting = it }
    SwitchSetting(
        "손동작",
        "손 흔들기, 👍, 👎, ✌, 🤟에 반응하고 입에 손가락을 대면(\"쉿\") 조용해집니다. 휴대폰 안에서 " +
            "인식합니다(처음 한 번 8MB 모델을 내려받습니다).",
        settings.gesturesOn
    ) { on ->
        settings.gesturesOn = on
        if (on) gestures.prepare()
    }
    if (settings.gesturesOn) Text(gestureStatus, color = Accent, fontSize = 14.sp)
    SwitchSetting(
        "부드러운 권유",
        "책상에 두 시간 앉아 있으면 스트레칭을, 밤 11시가 넘으면 잠자기를 한 번 권합니다.",
        settings.nudges
    ) { settings.nudges = it }
}

@Composable
private fun WeatherSettings(settings: Settings, weather: Weather) {
    val name = settings.companionName.ifBlank { "Orbit" }
    var town by remember { mutableStateOf(settings.weatherTown) }
    var result by remember { mutableStateOf("") }
    var weatherStatus by remember { mutableStateOf(weather.status) }
    LaunchedEffect(Unit) {
        while (true) {
            weatherStatus = weather.status
            delay(300)
        }
    }
    SettingTitle(
        "사는 동네",
        "${name}에게 \"날씨 어때?\"라고 물으면 알려 주고(눈에도 보여 줍니다). 처음 한 번 동네를 묻거나 " +
            "여기에 입력하세요. 동네 이름만 Open-Meteo(무료, 계정 불필요)로 전송됩니다."
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = town,
            onValueChange = { town = it },
            singleLine = true,
            placeholder = { Text("예: 세종시 조치원읍") },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Button(onClick = {
            result = "찾는 중…"
            kotlin.concurrent.thread { result = weather.setTown(town).substringBefore(". Use") }
        }, enabled = town.isNotBlank()) { Text("저장") }
    }
    if (result.isNotEmpty()) Text(result, color = Accent, fontSize = 14.sp)
    SettingTitle("단위", "")
    ChoiceRow {
        Choice("°C", settings.tempUnit == "C") { settings.tempUnit = "C" }
        Choice("°F", settings.tempUnit == "F") { settings.tempUnit = "F" }
    }
    SwitchSetting(
        "아침에 날씨 언급",
        "그날 첫 인사에 날씨를 한 문장으로 덧붙입니다.",
        settings.weatherHello
    ) { settings.weatherHello = it }
    SwitchSetting(
        "매일 아침 눈에 날씨 표시",
        "아침에 처음 사람을 보면 몇 초 동안 오늘 날씨를 눈에 보여 줍니다.",
        settings.weatherOn
    ) { settings.weatherOn = it }
    if (settings.weatherTown.isNotBlank()) {
        OutlinedButton(onClick = { weather.show() }) { Text("지금 보기") }
        if (weatherStatus.isNotEmpty()) Text("$weatherStatus  (뒤로 가기를 누르면 보입니다)", color = Muted, fontSize = 14.sp)
    }
}

@Composable
private fun OwnLife(settings: Settings, life: InnerLife, onHatch: () -> Unit) {
    val name = settings.companionName.ifBlank { "Orbit" }
    var lifeStatus by remember { mutableStateOf(life.status) }
    LaunchedEffect(Unit) {
        while (true) {
            lifeStatus = life.status
            delay(300)
        }
    }
    SwitchSetting(
        "자기만의 취미",
        "${name}이(가) 매일 조금씩 취미를 공부하고(웹 검색을 켠 Gemini 사용) 일기를 씁니다. " +
            "어울릴 때 이야기해 줍니다. 언제든 새 취미를 제안해 보세요.",
        settings.innerLifeOn
    ) { settings.innerLifeOn = it }
    if (settings.innerLifeOn) {
        SettingTitle("취미", "비워 두면 스스로 고릅니다.")
        OutlinedTextField(
            value = settings.hobby,
            onValueChange = { settings.hobby = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SettingTitle("일기", "배운 내용입니다. 최신 내용이 아래에 있습니다.")
        OutlinedTextField(
            value = settings.journal,
            onValueChange = { settings.journal = it },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { life.doHomework() }) { Text("지금 공부하기") }
            Text(lifeStatus, color = Muted, fontSize = 14.sp)
        }
    }
    val days = settings.daysKnown()
    SettingTitle(
        "우리의 인연",
        if (days == null) "${name}이(가) 아직 당신을 제대로 만나지 않았습니다."
        else "${settings.firstMet}에 만났습니다 (${days}일 전)."
    )
    OutlinedButton(onClick = onHatch) { Text("첫 깨어나기 다시 보기") }
}

// ---- Eyes: looks, then fine-tuning ----

val EYE_LOOKS = listOf("Holographic", "Classic", "Neon", "Minimal", "Retro")

// Shown on the look chips (the names above stay as they are: they choose the preset)
private val EYE_LOOK_LABELS = linkedMapOf(
    "Holographic" to "홀로그램",
    "Classic" to "클래식",
    "Neon" to "네온",
    "Minimal" to "미니멀",
    "Retro" to "레트로"
)

@Composable
fun EyesPage(settings: Settings) {
    var look by remember { mutableStateOf("") }
    SettingTitle("눈 모양 스타일", "하나를 고르면 미리보기에 바로 보입니다. 아래에서 세부 조정하세요.")
    ChoiceRow {
        EYE_LOOKS.forEach { name ->
            Choice(EYE_LOOK_LABELS[name] ?: name, look == name) {
                look = name
                settings.applyEyePreset(name)
            }
        }
    }
    SettingTitle("눈 모양", "눈의 모양을 고르세요. 링이 기본 모양입니다.")
    ChoiceRow {
        EYE_SHAPES.forEach { shape ->
            Choice(EYE_SHAPE_LABELS[shape] ?: shape, normalizeEyeShape(settings.eyeShape) == shape) {
                settings.eyeShape = shape
            }
        }
    }
    MoreOptions("세부 조정") { EyeSettings(settings) }
}

// ---- Music ----

@Composable
fun MusicPage(settings: Settings, player: MusicControl) {
    val name = settings.companionName.ifBlank { "Orbit" }
    var access by remember { mutableStateOf(player.hasAccess()) }
    var nowOn by remember { mutableStateOf(player.describe()) }
    var installed by remember { mutableStateOf(player.installedApps()) }
    LaunchedEffect(Unit) {
        while (true) {
            access = player.hasAccess()
            nowOn = player.describe()
            installed = player.installedApps()  // in case one was just installed
            delay(1000)
        }
    }
    val linked = access && installed.isNotEmpty()

    InfoCard(
        "그냥 말하세요",
        "\"재즈 좀 틀어 줘\", \"집중 잘 되는 음악\", \"빗소리 틀어 줘\". 라디오와 ${name}의 소리는 " +
            "계정 없이 됩니다. 멈추려면: ${name}을(를) 누르거나, 손바닥을 들거나, 눈을 가리세요."
    ) {
        Text(nowOn, color = Accent, fontSize = 14.sp)
    }

    // Your own music service, for specific songs and your playlists
    MoreOptions(
        if (linked) "음악 계정  ·  ✓ ${installed.joinToString()}" else "음악 계정 연결",
        startOpen = !linked
    ) {
        Text(
            "특정 곡이나 내 재생목록은 이 휴대폰의 음악 앱을 사용합니다. 한 번만 하면 되는 세 단계:",
            color = Muted, fontSize = 14.sp, lineHeight = 20.sp
        )
        Text("1.  아래에서 쓰는 음악 서비스를 누르세요. 열리면 로그인하세요(없으면 먼저 설치).", color = Ink, fontSize = 15.sp)
        ChoiceRow {
            MUSIC_APPS.filter { it.third != null }.forEach { (_, label, pkg) ->
                val has = label in installed
                Choice(if (has) "$label ✓" else label, has) { player.openOrGet(pkg!!) }
            }
        }
        Text("2.  ${name}이(가) 찾을 수 있게 그 앱에서 아무 곡이나 잠깐 재생하세요.", color = Ink, fontSize = 15.sp)
        Text("3.  버튼을 누르고 목록에서 ${name}을(를) 켠 뒤 여기로 돌아오세요.", color = Ink, fontSize = 15.sp)
        if (access) {
            Text("✓ 완료. 이제 아무 곡, 가수, 재생목록이나 부탁하세요.", color = Accent, fontSize = 15.sp)
        } else {
            Button(onClick = { player.askAccess() }) { Text("${name}이(가) 음악을 제어하게 허용") }
        }
        Text(
            "(Android에서는 3단계를 \"알림 접근\"이라고 부릅니다. ${name}은(는) 음악에만 사용하고 " +
                "알림 내용은 읽지 않습니다.)",
            color = Muted, fontSize = 13.sp
        )
        if (installed.size > 1) {
            SettingTitle("곡 재생에 사용할 앱", "\"틀어 줘\" 할 때 쓸 앱입니다.")
            ChoiceRow {
                Choice("아무거나", settings.musicApp == "") { settings.musicApp = "" }
                MUSIC_APPS.filter { it.second in installed }.forEach { (key, label, _) ->
                    Choice(label, settings.musicApp == key) { settings.musicApp = key }
                }
            }
        }
    }

    MoreOptions("음악 추가 설정") {
        SwitchSetting("눈에 앨범 색 담기", "음악의 색을 눈에 입힙니다.", settings.musicColors) {
            settings.musicColors = it
        }
        SwitchSetting("곡 제목 보기", "노래가 시작되면 아래에 서서히 나타납니다.", settings.musicTitle) {
            settings.musicTitle = it
        }
        SwitchSetting("대화할 때 음악 줄이기", "${name}과(와) 이야기하는 동안 음악을 확 줄입니다.", settings.musicDuck) {
            settings.musicDuck = it
        }
        SwitchSetting(
            "음악 손동작",
            "눈을 쓸어 넘기면 다음 곡(오른쪽→왼쪽), 손바닥을 들면 일시정지, 👍는 좋아요.",
            settings.musicGestures
        ) { settings.musicGestures = it }
        SwitchSetting(
            "춤추기",
            "들리는 음악의 박자에 맞춰 고개를 끄덕이고(목이 있으면 몸을 흔듭니다).",
            settings.musicOn
        ) {
            settings.musicOn = it
            settings.musicDance = it
        }
        SwitchSetting(
            "노래에 반응",
            "좋아하는 곡이 나오면 기뻐 보이고, 가끔 대화 중에 한마디 합니다.",
            settings.musicReact
        ) { settings.musicReact = it }
        SwitchSetting(
            "들은 음악 기억하기",
            "휴대폰에 저장해 좋아하는 곡과 집중할 때 듣는 곡을 압니다.",
            settings.musicMemory
        ) { settings.musicMemory = it }
        if (settings.musicLog.isNotBlank()) TextButton(onClick = { player.forget() }) { Text("들은 기록 잊기") }
    }
}

// ---- Privacy: what it sees and remembers ----

@Composable
fun PrivacyPage(settings: Settings, people: People, calendar: DayCalendar, knowledge: KnowledgeStore) {
    val name = settings.companionName.ifBlank { "Orbit" }
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        settings.calendarOn = ok
    }
    var confirmWipe by remember { mutableStateOf(false) }

    val chosen = settings.privacyPreset()
    SettingTitle("${name}이(가) 알아채는 범위", "하나를 고르면 아래 세부 항목이 함께 바뀝니다. 언제든 조정하세요.")
    ChoiceRow {
        listOf("Private" to "사생활", "Balanced" to "균형", "Social" to "사교").forEach { (preset, label) ->
            Choice(label, chosen == preset) {
                settings.applyPrivacyPreset(preset)
                if (settings.peopleOn) people.prepare()
            }
        }
    }
    Text(
        when (chosen) {
            "Private" -> "사진을 찍지 않고, 인사하지 않으며, 얼굴을 익히지 않습니다. 눌러서 대화하는 건 그대로 됩니다."
            "Balanced" -> "물어볼 때만 보고, 다가오면 인사하며, 말한 내용을 기억합니다."
            "Social" -> "도착하면 하루 한 번 바라보고, 집 안 사람들의 얼굴도 익힙니다."
            else -> "사용자 지정: 세부 항목을 직접 조정했습니다."
        },
        color = Muted, fontSize = 14.sp
    )
    Text(
        "기본 원칙: 얼굴 추적은 휴대폰 안에서만 하고 카메라 영상은 밖으로 나가지 않습니다. 음성은 " +
            "대화 중에만 Google의 Gemini로 전송됩니다. \"privacy mode\"라고 말하면 카메라와 " +
            "마이크를 완전히 끕니다.",
        color = Muted, fontSize = 14.sp
    )

    SwitchSetting(
        "나에 대해 기억하기",
        "당신에 대한 짧은 메모입니다. 휴대폰에 저장하고 대화가 시작될 때마다 Gemini에 보냅니다.",
        settings.memoryOn
    ) { settings.memoryOn = it }
    if (settings.memoryOn) {
        SwitchSetting(
            "대화 기억하기",
            "대화가 끝나면 무슨 이야기를 나눴는지 한 줄 일기로 남깁니다(대화 내용을 바탕으로 Gemini가 작성해 " +
                "휴대폰에 저장). 이어서 이야기할 수 있습니다.",
            settings.diaryOn
        ) { settings.diaryOn = it }
    }
    MoreOptions("${name}이(가) 기억하는 것 보기") {
        SettingTitle("내 이름", "")
        OutlinedTextField(
            value = settings.userName,
            onValueChange = { settings.userName = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SettingTitle("메모", "한 줄에 하나씩. 자유롭게 고치거나 지울 수 있습니다.")
        OutlinedTextField(
            value = settings.memory,
            onValueChange = { settings.memory = it },
            minLines = 6,
            modifier = Modifier.fillMaxWidth()
        )
        val week = settings.momentList().takeLast(12)
        if (week.isNotEmpty()) {
            SettingTitle("최근 기억 조각", "\"이번 주에 뭐 했지?\"에 쓰입니다.")
            week.forEach { Text(it, color = Ink, fontSize = 14.sp) }
            TextButton(onClick = { settings.moments = "" }) { Text("기억 조각 지우기") }
        }
        val waiting = settings.messageList()
        if (waiting.isNotEmpty()) {
            SettingTitle("남아 있는 메시지", "${name}이(가) 그 사람을 보거나(얼굴을 알면) 그 사람이 물으면 전달합니다.")
            waiting.forEach { Text("${it.to}에게, ${it.from}이(가) 남김: ${it.text}", color = Ink, fontSize = 14.sp) }
            TextButton(onClick = { settings.messages = "" }) { Text("이 메시지들 삭제") }
        }
        if (settings.diary.isNotBlank()) {
            SettingTitle("대화 일기", "대화마다 한 줄, 최신이 아래입니다. 자유롭게 고치거나 지울 수 있습니다.")
            OutlinedTextField(
                value = settings.diary,
                onValueChange = { settings.diary = it },
                minLines = 4,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(onClick = { settings.diary = "" }) { Text("일기 지우기") }
        }
        SettingTitle("내 생일", "월-일, 예: 07-21. 말로 알려 줘도 됩니다.")
        OutlinedTextField(
            value = settings.birthday,
            onValueChange = { settings.birthday = it.filter { c -> c.isDigit() || c == '-' }.take(5) },
            singleLine = true,
            placeholder = { Text("MM-DD") },
            modifier = Modifier.width(200.dp)
        )
        Button(onClick = {
            if (confirmWipe) {
                settings.memory = ""
                settings.userName = ""
                settings.moments = ""
                settings.diary = ""
            }
            confirmWipe = !confirmWipe
        }) { Text(if (confirmWipe) "한 번 더 누르면 모두 잊습니다" else "모두 잊기") }
    }

    MoreOptions("최근 대화 자세히 보기") {
        val context = LocalContext.current
        var shown by remember { mutableStateOf(ConvoLog.recent()) }
        var copiedAt by remember { mutableLongStateOf(0L) }
        SwitchSetting(
            "자세한 기록 남기기",
            "최근 ${ConvoLog.KEEP}번의 대화: 왜 시작됐는지, 무엇을 듣고 말했는지, 무엇을 했는지(도구, " +
                "사진). 이 휴대폰에만 보관합니다. ${name}이(가) 이상하게 굴면 원인을 볼 수 있습니다.",
            settings.convoLogOn
        ) {
            settings.convoLogOn = it
            ConvoLog.enabled = it
            if (!it) {
                ConvoLog.clear()
                shown = emptyList()
            }
        }
        if (settings.convoLogOn && shown.isEmpty()) {
            Text("아직 없습니다. ${name}과(와) 대화하면 여기에 나타납니다.", color = Muted, fontSize = 14.sp)
        }
        shown.forEach { convo ->
            Text(
                ConvoLog.asText(convo), color = Ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 8.dp)
            )
            TextButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Orbit 대화", ConvoLog.asText(convo)))
                copiedAt = convo.startedAt
            }) { Text(if (copiedAt == convo.startedAt) "복사됨" else "이 대화 복사") }
        }
        if (shown.isNotEmpty()) {
            TextButton(onClick = {
                ConvoLog.clear()
                shown = emptyList()
            }) { Text("기록 지우기") }
        }
    }

    // Guide pages on this phone, for search_knowledge (empty until pages are added)
    var guideCount by remember { mutableIntStateOf(knowledge.entryCount()) }
    var guideSources by remember { mutableStateOf(knowledge.listSources()) }
    var guideNote by remember { mutableStateOf("") }
    val guideContext = LocalContext.current
    val scope = rememberCoroutineScope()
    // Opened only when the person taps the button: nothing is read from the phone by itself
    val pickGuideFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            // Reading files and writing the database happen off the main thread, so the screen stays smooth
            val message = withContext(Dispatchers.IO) { importGuideFiles(guideContext, knowledge, uris) }
            guideCount = knowledge.entryCount()
            guideSources = knowledge.listSources()
            guideNote = message
        }
    }
    MoreOptions("안내 자료 찾기 (이 휴대폰)") {
        Text(
            if (guideCount == 0) "저장된 안내 페이지가 없습니다. ${name}은(는) 여기 저장한 페이지에서만 답을 찾습니다."
            else "안내 항목 ${guideCount}개가 이 휴대폰에 저장되어 있습니다.",
            color = Muted, fontSize = 14.sp
        )
        OutlinedButton(onClick = {
            pickGuideFiles.launch(arrayOf("text/markdown", "text/plain", "text/*"))
        }) { Text("파일 불러오기 (.md / .txt)") }
        guideSources.filter { it.source.startsWith("file:") }.forEach { file ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(file.source.removePrefix("file:"), color = Ink, fontSize = 14.sp)
                    Text(if (file.count == 1) "1개 항목" else "${file.count}개 항목", color = Muted, fontSize = 12.sp)
                }
                TextButton(onClick = {
                    knowledge.purgeSource(file.source)
                    guideCount = knowledge.entryCount()
                    guideSources = knowledge.listSources()
                    guideNote = ""
                }) { Text("삭제") }
            }
        }
        if (guideNote.isNotBlank()) Text(guideNote, color = Accent, fontSize = 13.sp)
        TextButton(onClick = {
            knowledge.loadSampleFixture()
            guideCount = knowledge.entryCount()
            guideSources = knowledge.listSources()
        }) { Text("예시 안내 불러오기 (테스트용)") }
        if (guideCount > 0) {
            TextButton(onClick = {
                knowledge.purgeAll()
                guideCount = knowledge.entryCount()
                guideSources = knowledge.listSources()
                guideNote = ""
            }) { Text("안내 자료 모두 지우기") }
        }
    }

    // Optional PIN lock for entering settings (off by default: no PIN is set)
    var pinDialog by remember { mutableStateOf<PinDialogMode?>(null) }
    SettingTitle(
        "설정 잠금 (PIN)",
        "이 휴대폰에서 설정 화면을 열 때 PIN을 묻습니다. 숫자 4~6자리로 정하며, PIN은 솔트를 붙인 " +
            "SHA-256 해시로만 저장됩니다. 한 번에 5번 틀리면 30초 동안 잠깁니다."
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (settings.isPinEnabled) {
            OutlinedButton(onClick = { pinDialog = PinDialogMode.CHANGE }) { Text("PIN 변경") }
            OutlinedButton(onClick = { pinDialog = PinDialogMode.REMOVE }) { Text("PIN 해제") }
            Text("사용 중", color = Accent, fontSize = 14.sp)
        } else {
            OutlinedButton(onClick = { pinDialog = PinDialogMode.SET }) { Text("PIN 설정") }
            Text("꺼져 있음", color = Muted, fontSize = 14.sp)
        }
    }
    pinDialog?.let { mode ->
        PinDialog(mode, settings) { pinDialog = null }
    }

    MoreOptions("세부 조정") {
        SwitchSetting(
            "물어볼 때 보게 하기",
            "\"이거 뭐야?\"라고 하면 사진 한 장을 찍어 Gemini로 보냅니다. 스스로는 절대 찍지 않습니다.",
            settings.vision
        ) { settings.vision = it }
        if (settings.vision && settings.greet) {
            SwitchSetting(
                "다가오면 눈에 띄는 것 말하기",
                "하루 한 번, 인사하면서 사진 한 장을 찍어 뭔가를 언급합니다(새 머리 등).",
                settings.noticeThings
            ) { settings.noticeThings = it }
        }
        KnowWhosWho(settings, people)
        SwitchSetting(
            "내 캘린더",
            "이 휴대폰 캘린더에서 오늘 일정을 읽어 하루 일정을 알고, 일정마다 10분 전에 미리 알려 줍니다.",
            settings.calendarOn
        ) { on ->
            if (!on) settings.calendarOn = false
            else if (calendar.allowed()) settings.calendarOn = true
            else askCalendar.launch(android.Manifest.permission.READ_CALENDAR)
        }
    }
}

@Composable
private fun KnowWhosWho(settings: Settings, people: People) {
    val name = settings.companionName.ifBlank { "Orbit" }
    var peopleStatus by remember { mutableStateOf(people.status) }
    var meetingNow by remember { mutableStateOf(false) }
    var newPerson by remember { mutableStateOf("") }
    var knownPeople by remember { mutableStateOf(people.names()) }
    LaunchedEffect(Unit) {
        while (true) {
            peopleStatus = if (people.meeting != null) "잠시 카메라를 봐 주세요…" else people.status
            if (meetingNow && people.meeting == null) {
                meetingNow = false
                knownPeople = people.names()
            }
            delay(300)
        }
    }
    SwitchSetting(
        "누가 누구인지 알기",
        "${name}이(가) 집 안 사람들의 얼굴을 익혀(\"오비, 이건 사라야\") 이름으로 인사합니다. 얼굴 " +
            "\"지문\"(사진이 아닌 숫자)을 휴대폰에 저장합니다. 보안 시스템은 아닙니다.",
        settings.peopleOn
    ) { on ->
        settings.peopleOn = on
        if (on) people.prepare()
    }
    if (settings.peopleOn) {
        Text(peopleStatus, color = Accent, fontSize = 14.sp)
        knownPeople.forEach { person ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(person, color = Ink, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    people.forget(person)
                    knownPeople = people.names()
                }) { Text("잊기") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newPerson,
                onValueChange = { newPerson = it },
                singleLine = true,
                placeholder = { Text("카메라 앞에 있는 사람의 이름") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                people.meet(newPerson)
                meetingNow = true
                newPerson = ""
            }, enabled = newPerson.isNotBlank() && people.ready) { Text("얼굴 익히기") }
        }
    }
}

// ---- Optional Settings PIN lock: set / change / remove dialog ----

private enum class PinDialogMode { SET, CHANGE, REMOVE }

@Composable
private fun PinDialog(mode: PinDialogMode, settings: Settings, onClose: () -> Unit) {
    val needsCurrent = mode != PinDialogMode.SET
    var current by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var currentOk by remember { mutableStateOf(!needsCurrent) }
    var error by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Ticks while the dialog is open so the cooldown countdown stays current
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val lockedSeconds = ((PinLock.cooldownRemainingMs(settings.pinLockState(), now) + 999L) / 1000L).toInt()
    val digits = { s: String -> s.filter { it in '0'..'9' }.take(PinLock.MAX_LENGTH) }
    val title = when (mode) {
        PinDialogMode.SET -> "PIN 설정"
        PinDialogMode.CHANGE -> "PIN 변경"
        PinDialogMode.REMOVE -> "PIN 해제"
    }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Panel)
                .border(1.dp, Hairline, RoundedCornerShape(22.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (!currentOk) {
                Text("현재 PIN을 입력해 주세요.", fontSize = 14.sp, color = Muted)
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = digits(it); error = "" },
                    singleLine = true,
                    label = { Text("현재 PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    enabled = lockedSeconds == 0,
                    modifier = Modifier.fillMaxWidth()
                )
                if (lockedSeconds > 0) {
                    Text("${lockedSeconds}초 후에 다시 시도할 수 있습니다.", color = Color(0xFFFF8A80), fontSize = 14.sp)
                }
                Button(
                    onClick = {
                        val nowMs = System.currentTimeMillis()
                        if (settings.tryPin(current, nowMs)) {
                            error = ""
                            current = ""
                            if (mode == PinDialogMode.REMOVE) {
                                settings.clearPin()
                                onClose()
                            } else {
                                currentOk = true
                            }
                        } else {
                            current = ""
                            val waiting = ((PinLock.cooldownRemainingMs(settings.pinLockState(), nowMs) + 999L) / 1000L).toInt()
                            error = if (waiting > 0) "5회 연속 틀려서 30초 동안 잠겼습니다."
                            else "현재 PIN이 일치하지 않습니다."
                        }
                    },
                    enabled = current.length >= PinLock.MIN_LENGTH && lockedSeconds == 0
                ) { Text("확인") }
            } else {
                Text("새 PIN을 숫자 4~6자리로 입력해 주세요.", fontSize = 14.sp, color = Muted)
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = digits(it); error = "" },
                    singleLine = true,
                    label = { Text("새 PIN (4~6자리)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = digits(it); error = "" },
                    singleLine = true,
                    label = { Text("새 PIN 확인") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val problem = when {
                            !PinLock.isValidPin(newPin) -> "PIN은 숫자 4~6자리여야 합니다."
                            newPin != confirm -> "새 PIN이 서로 일치하지 않습니다."
                            !settings.setPin(newPin) -> "PIN을 저장하지 못했습니다."
                            else -> ""
                        }
                        error = problem
                        if (problem.isEmpty()) onClose()
                    },
                    enabled = newPin.length >= PinLock.MIN_LENGTH && confirm.length >= PinLock.MIN_LENGTH
                ) { Text(if (mode == PinDialogMode.CHANGE) "PIN 변경" else "PIN 설정") }
            }
            if (error.isNotEmpty()) Text(error, color = Color(0xFFFF8A80), fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClose) { Text("취소") }
            }
        }
    }
}

// ---- Device: key, appliance, neck, screen, phone care ----

@Composable
fun DevicePage(
    settings: Settings,
    gemini: GeminiLive,
    heat: HeatWatch,
    neck: Neck,
    desk: DeskLink,
    peers: OrbitPeers,
    player: MusicControl,
    onFindScreen: () -> Unit
) {
    // A quick health check: everything important at a glance, refreshed every second
    StatusChecks(settings, gemini, heat, neck, player)

    // It stopped unexpectedly last time: what went wrong, to copy and share
    val context = LocalContext.current
    var crash by remember { mutableStateOf(CrashReport.read(context.filesDir)) }
    var crashCopied by remember { mutableStateOf(false) }
    crash?.let { report ->
        InfoCard(
            "Orbit이(가) 예기치 않게 멈췄습니다",
            report.lineSequence().first() + ". 도움을 요청할 때 공유할 수 있게 보고서를 복사하세요 " +
                "(Orbit 코드에서 어디서 멈췄는지만 담기고 개인정보는 없습니다)."
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Orbit 오류 보고서", report))
                    crashCopied = true
                }) { Text(if (crashCopied) "복사됨" else "보고서 복사") }
                TextButton(onClick = {
                    CrashReport.clear(context.filesDir)
                    crash = null
                }) { Text("닫기") }
            }
        }
    }

    // A newer Orbit is out (checks GitHub once a day, or right now when you tap Check)
    val updates = remember { Updates(settings, BuildConfig.VERSION_NAME) }
    val links = LocalUriHandler.current
    var checkingUpdate by remember { mutableStateOf(false) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(-1) }
    var updateStatus by remember { mutableStateOf("") }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }

    updates.available()?.let { newer ->
        InfoCard(
            "Orbit $newer 버전이 나왔습니다",
            "현재 ${BuildConfig.VERSION_NAME}입니다. 바로 설치하면 설정, 기억, 키가 그대로 유지됩니다."
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !downloadingUpdate && !checkingUpdate,
                    onClick = {
                        val cached = downloadedApk
                        if (cached != null && cached.exists()) {
                            if (Updates.canInstallPackages(context)) {
                                context.startActivity(Updates.installIntent(context, cached))
                            } else {
                                updateStatus = "Orbit에 앱 설치를 허용한 뒤 설치를 다시 누르세요."
                                context.startActivity(Updates.installSettingsIntent(context))
                            }
                            return@Button
                        }
                        downloadingUpdate = true
                        downloadProgress = 0
                        updateStatus = "다운로드 시작…"
                        kotlin.concurrent.thread(name = "update-download") {
                            try {
                                val apkUrl = settings.latestApkUrl.ifBlank {
                                    when (val res = updates.checkNow()) {
                                        is Updates.CheckResult.Available -> res.apkUrl
                                        is Updates.CheckResult.Failed -> throw IllegalStateException(res.message)
                                        is Updates.CheckResult.UpToDate -> ""
                                    }
                                }
                                if (apkUrl.isBlank()) {
                                    throw IllegalStateException("v${newer}에 아직 APK 파일이 없습니다")
                                }
                                val file = updates.downloadApk(context, apkUrl, newer) { pct ->
                                    downloadProgress = pct
                                    updateStatus = if (pct >= 0) "다운로드 중 $pct%…" else "다운로드 중…"
                                }
                                downloadedApk = file
                                downloadingUpdate = false
                                if (Updates.canInstallPackages(context)) {
                                    updateStatus = "설치 화면 여는 중…"
                                    context.startActivity(Updates.installIntent(context, file))
                                } else {
                                    updateStatus = "Orbit에 앱 설치를 허용한 뒤 설치를 누르세요."
                                    context.startActivity(Updates.installSettingsIntent(context))
                                }
                            } catch (e: Exception) {
                                downloadingUpdate = false
                                updateStatus = e.message ?: "다운로드 실패"
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            downloadingUpdate && downloadProgress >= 0 -> "다운로드 중 $downloadProgress%…"
                            downloadingUpdate -> "다운로드 중…"
                            downloadedApk?.exists() == true -> "$newer 설치"
                            else -> "다운로드 및 설치"
                        }
                    )
                }
                OutlinedButton(onClick = { links.openUri(RELEASES_PAGE) }) { Text("릴리스 노트") }
            }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            enabled = !checkingUpdate && !downloadingUpdate,
            onClick = {
                checkingUpdate = true
                updateStatus = "GitHub 확인 중…"
                kotlin.concurrent.thread(name = "update-check-now") {
                    val res = updates.checkNow()
                    checkingUpdate = false
                    updateStatus = when (res) {
                        is Updates.CheckResult.Available -> "Orbit ${res.version} 설치할 준비가 됐습니다."
                        is Updates.CheckResult.UpToDate -> "최신 버전입니다 (v${res.version})."
                        is Updates.CheckResult.Failed -> "확인 실패: ${res.message}"
                    }
                }
            }
        ) { Text(if (checkingUpdate) "확인 중…" else "업데이트 확인") }
        if (updateStatus.isNotEmpty()) {
            Text(updateStatus, color = Muted, fontSize = 14.sp)
        }
    }
    SwitchSetting(
        "업데이트 알림 받기",
        "하루 한 번 GitHub에 최신 버전 번호를 묻습니다. 개인정보는 보내지 않습니다.",
        settings.updateCheck
    ) { settings.updateCheck = it }

    SettingTitle(
        "근처의 오비들",
        "같은 Wi-Fi에 있는 Orbit끼리 서로 찾아 짧게 주고받으며 떠듭니다."
    )
    SwitchSetting(
        "근처의 Orbit과 대화",
        "당신을 본 Orbit이 양쪽 역할을 해서 걸어 다니며 들을 수 있습니다.",
        settings.peersOn
    ) { settings.peersOn = it }
    if (settings.peersOn) {
        var nearby by remember { mutableStateOf(peers.nearby()) }
        var peerStatus by remember { mutableStateOf(peers.status) }
        LaunchedEffect(Unit) {
            while (true) {
                nearby = peers.nearby()
                peerStatus = peers.status
                delay(2000)
            }
        }
        if (nearby.isEmpty()) {
            Text("이 Wi-Fi에서 아직 다른 Orbit을 찾지 못했습니다.", color = Muted, fontSize = 14.sp)
        } else {
            val labels = OrbitPeers.displayNames(nearby, settings.companionName.trim().ifBlank { "Orbit" })
            nearby.forEach { peer ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(labels[peer.id] ?: peer.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (peer.seesPerson) "근처에 누군가 보임" else "Wi-Fi에서 대기 중",
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                    OutlinedButton(onClick = { peerStatus = peers.chatWith(peer.id) }) {
                        Text("인사 걸기")
                    }
                }
            }
        }
        if (peerStatus.isNotEmpty()) {
            Text(peerStatus, color = Muted, fontSize = 14.sp)
        }
    }

    SettingTitle(
        "Gemini 키",
        "Orbit은 Google의 Gemini로 말합니다. 키는 무료입니다: 무료 키 받기 → 로그인 후 복사 → 붙여넣기 → 테스트."
    )
    KeySetup(settings, gemini)

    ApplianceSettings(settings)

    SwitchSetting(
        "야간 일정",
        "이 시간 동안은 눈이 어두워지거나 잠듭니다(사람을 보면 다시 깨어납니다).",
        settings.nightOn
    ) { settings.nightOn = it }
    if (settings.nightOn) {
        ChoiceRow {
            Choice("어둡게", !settings.nightSleep) { settings.nightSleep = false }
            Choice("잠자기", settings.nightSleep) { settings.nightSleep = true }
        }
        SettingTitle("시작 시각: ${hourLabelKo(settings.nightStart.toInt())}", "")
        Slider(value = settings.nightStart, onValueChange = { settings.nightStart = it }, valueRange = 0f..23f, steps = 22)
        SettingTitle("종료 시각: ${hourLabelKo(settings.nightEnd.toInt())}", "")
        Slider(value = settings.nightEnd, onValueChange = { settings.nightEnd = it }, valueRange = 0f..23f, steps = 22)
    }

    SwitchSetting(
        "GLaDOS 모드",
        "Orbit을 선반이나 천장에 거꾸로 매달 때 씁니다. 눈과 카메라가 바로 서고 목의 회전·기울기도 그에 " +
            "맞게 바뀝니다. 화면 위에 매달면 '내 화면 찾기'가 아래를 봅니다. 매단 뒤에는 목의 위/아래 " +
            "한계를 확인하고, 케이블에 여유 고리를 줘서 무게를 견디지 않게 하세요.",
        settings.glados
    ) { settings.glados = it }

    MoreOptions(if (settings.neckOn) "목" else "목 추가 (선택)") {
        NeckSettings(settings, neck, gemini, onFindScreen)
    }
    MoreOptions("컴퓨터 화면 보기") { ComputerSettings(settings, desk) }
    MoreOptions("시선 추적과 휴대폰 관리") {
        SettingTitle("좌우 따라가기", "좌우로 움직일 때 눈이 따라오는 거리.")
        Slider(value = settings.gainX, onValueChange = { settings.gainX = it }, valueRange = 0.5f..3f)
        SettingTitle("상하 따라가기", "위아래로 움직일 때 눈이 따라오는 거리.")
        Slider(value = settings.gainY, onValueChange = { settings.gainY = it }, valueRange = 0.5f..5f)
        SwitchSetting("좌우 반전", "눈이 반대 방향으로 움직이면 켜세요.", settings.flipX) {
            settings.flipX = it
        }
        SettingTitle(
            "졸기까지: ${settings.dozeAfter.toInt()}분",
            "이만큼 아무도 없으면 눈이 어두워지고 천천히 흔들립니다(화면을 보호하고 휴대폰 열을 줄입니다)."
        )
        Slider(value = settings.dozeAfter, onValueChange = { settings.dozeAfter = it }, valueRange = 1f..15f)
        SettingTitle(
            "그 뒤 잠들기: " + if (settings.sleepAfterDoze < 1f) "안 함" else "${settings.sleepAfterDoze.toInt()}분 더",
            "이만큼 졸다가 완전히 잠듭니다(떠다니는 z 표시). 사람을 보면 다시 깨어납니다."
        )
        Slider(value = settings.sleepAfterDoze, onValueChange = { settings.sleepAfterDoze = it }, valueRange = 0f..60f)
        Text(
            "휴대폰 온도: ${heat.describe()}. 따뜻함(42°C 이상): 눈을 어둡게 하고 얼굴 확인 횟수를 줄입니다. " +
                "뜨거움(46°C 이상): 식을 때까지 잠듭니다.",
            color = Muted, fontSize = 14.sp
        )
    }
    MoreOptions("Orbit 정보") { AboutPage() }
}

// One line of the status card: ✓ working, • fine but worth knowing, ✗ needs attention
private class Check(val state: Int, val text: String)

@Composable
private fun StatusChecks(settings: Settings, gemini: GeminiLive, heat: HeatWatch, neck: Neck, player: MusicControl) {
    val context = LocalContext.current
    var checks by remember { mutableStateOf(emptyList<Check>()) }
    LaunchedEffect(Unit) {
        while (true) {
            heat.check()
            checks = statusChecks(context, settings, gemini, heat, neck, player)
            delay(1000)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Accent.copy(alpha = 0.08f))
            .border(1.dp, Accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("상태", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        checks.forEach { check ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    when (check.state) { 1 -> "✓"; -1 -> "✗"; else -> "•" },
                    color = when (check.state) { 1 -> Color(0xFF7BE495); -1 -> Color(0xFFFF8A80); else -> Color(0xFFFFC857) },
                    fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(24.dp)
                )
                Text(check.text, fontSize = 14.sp, color = Ink, lineHeight = 20.sp)
            }
        }
    }
}

private fun statusChecks(
    context: android.content.Context, settings: Settings, gemini: GeminiLive, heat: HeatWatch, neck: Neck, player: MusicControl
): List<Check> {
    val list = mutableListOf<Check>()
    val allowed = { p: String ->
        androidx.core.content.ContextCompat.checkSelfPermission(context, p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    // Internet
    val net = context.getSystemService(android.net.ConnectivityManager::class.java)
    val online = net?.getNetworkCapabilities(net.activeNetwork)
        ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    list += if (online) Check(1, "인터넷") else Check(-1, "인터넷 없음: 연결되기 전까지 Orbit이(가) 말할 수 없습니다")
    list += if (gemini.hasKey()) Check(1, "Gemini 키 등록됨") else Check(-1, "Gemini 키 없음 (아래에서 추가)")
    // Camera and microphone
    val camera = allowed(android.Manifest.permission.CAMERA)
    val microphone = allowed(android.Manifest.permission.RECORD_AUDIO)
    list += when {
        !camera || !microphone -> Check(-1, "허용 안 됨: " + listOfNotNull(if (!camera) "카메라" else null, if (!microphone) "마이크" else null).joinToString("·") + " (Android 설정 → 앱 → Orbit → 권한)")
        neck.seesYou() -> Check(1, "카메라·마이크 · 지금 사람이 보입니다")
        else -> Check(1, "카메라·마이크 · 지금은 보이는 사람이 없습니다")
    }
    list += if (settings.wakeWordOn) Check(1, "이름을 듣는 중") else Check(0, "호출어 꺼짐 (눈을 눌러 대화하세요)")
    // Neck
    if (settings.neckOn) {
        val link = neck.link
        list += when {
            link.connected -> Check(1, "목 연결됨" + (if (link.firmware > 0) " · 펌웨어 ${link.firmware}" else "") +
                (if (link.updateAvailable()) " · 업데이트 준비됨 (아래 목 항목)" else ""))
            else -> Check(-1, "목: ${link.status}")
        }
        if (link.connected && neck.doing.isNotEmpty()) list += Check(0, "고개: ${neck.doing}")
    } else {
        list += Check(0, "목 없음")
    }
    list += if (player.hasAccess()) Check(1, "음악 앱 연결됨") else Check(0, "음악 앱 연결 안 됨 (라디오는 됩니다)")
    list += if (settings.weatherTown.isNotBlank()) Check(1, "${settings.weatherTown} 날씨") else Check(0, "날씨 지역 미설정 (\"날씨 어때?\"라고 물어보세요)")
    // Power and temperature
    val battery = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    val plugged = (battery?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    val percent = battery?.let {
        val level = it.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
        val scale = it.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) level * 100 / scale else -1
    } ?: -1
    list += if (plugged) Check(1, "전원 연결됨" + (if (percent >= 0) " · 배터리 $percent%" else ""))
    else Check(0, "배터리 사용 중" + (if (percent >= 0) " ($percent%)" else "") + ": 계속 켜 두려면 전원을 꽂으세요")
    list += when (heat.level) {
        0 -> Check(1, "휴대폰 온도: ${heat.describe()}")
        1 -> Check(0, "휴대폰 온도: ${heat.describe()} (잠시 쉬는 중)")
        else -> Check(-1, "휴대폰 온도: ${heat.describe()} (열을 식히려 잠드는 중)")
    }
    return list
}

// "Teach it your voice": say its name 10 times; it learns how sure its ear should be for you
@Composable
fun LearnMyVoice(settings: Settings, wake: WakeWord, name: String) {
    var training by remember { mutableStateOf(wake.training) }
    var takes by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var last by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf("") }
    var hasRecordings by remember { mutableStateOf(wake.myVoiceFolder.list()?.isNotEmpty() == true) }
    // Follow the training while it runs (it happens on the wake word's own thread)
    LaunchedEffect(training) {
        val t = training ?: return@LaunchedEffect
        while (true) {
            takes = t.takes
            ready = t.ready
            last = t.lastScore
            if (t.done) {
                result = t.result
                hasRecordings = true
                training = null
                break
            }
            delay(200)
        }
    }
    val custom = settings.earThreshold < STANDARD_EAR_THRESHOLD
    SettingTitle(
        "내 목소리 가르치기",
        "\"${settings.wakePhrase.split(",").first().trim().replaceFirstChar { it.uppercase() }}\"라고 " +
            "${TRAINING_TAKES}번, 사이를 두고 말하면 ${name}이(가) 당신 목소리를 귀로 배웁니다. 녹음은 이 " +
            "휴대폰에만 남습니다." +
            if (custom) " 지금 내 목소리에 맞춰져 있습니다." else ""
    )
    val t = training
    if (t != null) {
        Text(
            when {
                !ready -> "준비 중…"
                takes == 0 -> "지금 말해 보세요"
                else -> "${TRAINING_TAKES}번 중 ${takes}번  ·  방금: ${(last * 100).toInt()}% 확신"
            },
            color = Accent
        )
        OutlinedButton(onClick = {
            wake.stopTraining()
            training = null
        }) { Text("멈추기") }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                result = ""
                training = wake.startTraining()
                if (training == null) result = "시작할 수 없습니다: 빠른 귀가 아직 준비되지 않았습니다."
            }) { Text(if (custom) "다시 가르치기" else "시작") }
            if (custom) {
                OutlinedButton(onClick = {
                    settings.earThreshold = STANDARD_EAR_THRESHOLD
                    result = "기본 설정으로 돌아갔습니다."
                }) { Text("초기화") }
            }
        }
        if (result.isNotEmpty()) Text(result, color = Accent, fontSize = 14.sp)
        if (hasRecordings) {
            TextButton(onClick = {
                wake.myVoiceFolder.deleteRecursively()
                hasRecordings = false
            }) { Text("내 녹음 삭제") }
        }
    }
}

// ---- Importing guide files (.md / .txt) picked by the person from the phone ----

// Reads at most this many bytes of a picked file (about 256 KB), so a huge file never fills the
// phone's memory. KnowledgeImporter applies the same limit to the text.
private const val MAX_GUIDE_FILE_BYTES = KnowledgeImporter.MAX_FILE_CHARS

// The picked file's display name (never its path): from the content provider, or the last part of the URI
private fun guideFileName(context: Context, uri: Uri): String {
    var name = ""
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) name = cursor.getString(0) ?: ""
        }
    } catch (_: Exception) {
        // Fall back to the URI below
    }
    if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "guide"
    return name
}

// The file's text as UTF-8, or null when it can't be opened or read
private fun readGuideFileText(context: Context, uri: Uri): String? = try {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (total < MAX_GUIDE_FILE_BYTES) {
            val n = input.read(buffer, 0, minOf(buffer.size, MAX_GUIDE_FILE_BYTES - total))
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
        }
        String(out.toByteArray(), Charsets.UTF_8)
    }
} catch (_: Exception) {
    null
}

// Called on a background thread: reads each picked file, turns it into guide pages and stores them
// on the phone (a second import of the same file replaces the first). Returns the short status line.
private fun importGuideFiles(context: Context, knowledge: KnowledgeStore, uris: List<Uri>): String {
    val imported = ArrayList<String>()
    val problems = ArrayList<String>()
    for (uri in uris) {
        val name = KnowledgeImporter.sanitizeFileName(guideFileName(context, uri))
        if (!KnowledgeImporter.isSupportedFile(name)) {
            problems.add("$name 건너뜀 (.md, .txt 파일만 됩니다)")
            continue
        }
        val text = readGuideFileText(context, uri)
        if (text == null) {
            problems.add("${name}을(를) 읽을 수 없습니다")
            continue
        }
        val pages = KnowledgeImporter.importFile(name, text, Instant.now().toString())
        if (pages.isEmpty()) {
            problems.add("${name}에서 글을 찾지 못했습니다")
            continue
        }
        val source = pages.first().source
        val saved = knowledge.replaceSource(source, pages)
        if (saved > 0) {
            imported.add("${source.removePrefix("file:")}에서 ${saved}개 항목")
        } else {
            problems.add("${name}을(를) 저장할 수 없습니다")
        }
    }
    val parts = ArrayList<String>()
    if (imported.isNotEmpty()) parts.add("불러옴: " + imported.joinToString(", "))
    parts.addAll(problems)
    return parts.joinToString(" · ")
}


