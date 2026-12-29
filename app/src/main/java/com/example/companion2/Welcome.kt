package com.example.companion2

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------- Welcome: the first-time setup, a step at a time ----------------
//
// Shown once, after Orbit's very first wake-up. Every step can be skipped, and so can the
// whole thing ("Skip setup", top right); everything here is also in settings.

private class Step(val title: String, val text: String, val next: String = "다음")

@Composable
fun Welcome(settings: Settings, gemini: GeminiLive, onDone: () -> Unit) {
    val name = settings.companionName.ifBlank { "Orbit" }
    val steps = listOf(
        Step(
            "안녕하세요, 저는 ${name}입니다.",
            "저는 책상을 위한 작은 친구예요. 곁을 지켜보고, 말을 걸면 함께 이야기하며, 심심하지 " +
                "않게 곁에 있어 줄게요. 이제 저를 설정해 볼까요? 1분이면 충분해요.",
            next = "시작하기"
        ),
        Step(
            "먼저, 제 목소리를 낼 키가 필요해요",
            "저는 Google의 Gemini로 말해요. 키는 무료예요. '무료 키 받기'를 누르고 로그인해서 " +
                "키를 복사한 뒤, 여기로 돌아와 '붙여넣기'를 누르세요."
        ),
        Step("어떻게 소리 내면 좋을까요?", "이름과 목소리를 골라 주세요. 목소리를 누르면 들어 볼 수 있어요."),
        Step(
            "그리고 당신은 누구인가요?",
            "뭐라고 불러 드릴까요? 비워 둬도 괜찮아요. 처음 대화할 때 여쭤볼게요."
        ),
        Step(
            "편안한 집으로 만들어 주세요",
            "작은 가전처럼 전원을 꽂고 옆으로 눕혀 늘 켜 두면 제일 잘 동작해요. 설정(기기)에서 " +
                "언제든 바꿀 수 있어요."
        ),
        Step(
            "다 준비됐어요!",
            "제 눈을 눌러 대화하거나, \"헤이 오비\"라고 말해 보세요. 두 번 탭하면 잠들고, " +
                "길게 누르면 설정이 열려요.",
            next = "인사하기"
        )
    )
    var step by remember { mutableIntStateOf(0) }

    MaterialTheme(colorScheme = SettingsColors) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF0E1620), Backdrop), radius = 1400f))
        ) {
            Row(Modifier.fillMaxSize().padding(24.dp)) {
                // Orbit itself, looking about, while it talks you through it
                EyePreview(settings, Modifier.weight(0.4f).fillMaxSize().clip(MaterialTheme.shapes.extraLarge))
                Spacer(Modifier.width(32.dp))
                Column(Modifier.weight(0.6f).fillMaxSize()) {
                    // Progress dots, and the way out
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            steps.indices.forEach { i ->
                                val wide by animateDpAsState(if (i == step) 22.dp else 7.dp, tween(250), label = "dot")
                                Box(
                                    Modifier
                                        .height(7.dp)
                                        .width(wide)
                                        .clip(CircleShape)
                                        .background(if (i <= step) Accent else Hairline)
                                )
                            }
                        }
                        if (step < steps.lastIndex) {
                            TextButton(onClick = onDone) { Text("설정 건너뛰기", color = Muted, fontSize = 15.sp) }
                        }
                    }

                    AnimatedContent(
                        targetState = step,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        modifier = Modifier.weight(1f),
                        label = "step"
                    ) { shown ->
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                steps[shown].title, fontSize = 32.sp, fontWeight = FontWeight.SemiBold,
                                color = Ink, letterSpacing = (-0.4).sp
                            )
                            Text(steps[shown].text, fontSize = 16.sp, color = Muted, lineHeight = 23.sp)
                            when (shown) {
                                1 -> KeySetup(settings, gemini)
                                2 -> {
                                    OutlinedTextField(
                                        value = settings.companionName,
                                        onValueChange = { settings.companionName = it },
                                        singleLine = true,
                                        label = { Text("이름") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    VoicePicker(settings, gemini)
                                }
                                3 -> OutlinedTextField(
                                    value = settings.userName,
                                    onValueChange = { settings.userName = it },
                                    singleLine = true,
                                    label = { Text("내 이름") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                4 -> {
                                    ApplianceSettings(settings)
                                    Text(
                                        "팁: 휴대폰의 배터리 보호(삼성: \"배터리 보호\")를 켜 두면 하루 종일 " +
                                            "꽂아 두어도 배터리가 건강하게 유지돼요.",
                                        color = Muted, fontSize = 14.sp
                                    )
                                }
                                5 -> if (!gemini.hasKey()) {
                                    Text(
                                        "아직 키가 없어서 말할 수 없어요. 언제든 추가할 수 있어요: 제 눈을 길게 " +
                                            "누르기 → 대화.",
                                        color = Accent, fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }

                    // Back and Next
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (step > 0) {
                            Text(
                                "뒤로", color = Muted, fontSize = 16.sp,
                                modifier = Modifier.clip(CircleShape).clickable { step-- }.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        val label = when {
                            step == 1 && !gemini.hasKey() -> "나중에"
                            else -> steps[step].next
                        }
                        Button(
                            onClick = { if (step < steps.lastIndex) step++ else onDone() },
                            modifier = Modifier.height(54.dp).width(200.dp)
                        ) { Text(label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}
