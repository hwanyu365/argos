package io.github.hwanyu365.argos.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.hwanyu365.argos.child.Session
import io.github.hwanyu365.argos.data.FamilyRepository
import io.github.hwanyu365.argos.ui.theme.ArgosTheme
import java.time.LocalDate
import java.time.ZoneId

private const val YOUTUBE = "com.google.android.youtube"
private const val CHROME = "com.android.chrome"
private const val GOOGLE = "com.google.android.googlequicksearchbox"
private const val PHONE = "com.google.android.dialer"
private const val CHAT = "example.chat"
private const val GAME = "example.game"
private val LABELS = mapOf(
    "com,google,android,youtube" to "YouTube",
    "com,android,chrome" to "Chrome",
    "com,google,android,googlequicksearchbox" to "Google",
    "com,google,android,dialer" to "전화",
    "com,android,settings" to "설정",
    "com,android,vending" to "Google Play 스토어",
    "example,chat" to "대화방",
    "example,game" to "블록 쌓기 온라인: 끝없는 모험의 시작"
)

/** Firebase 없이 타임라인 화면을 보는 진입점. `adb shell am start -n <패키지>/androidx.compose.ui.tooling.PreviewActivity --es composable io.github.hwanyu365.argos.ui.TimelinePreviewKt.TimelinePreview` */
@Preview
@Composable
fun TimelinePreview() {
    val today = LocalDate.now()
    var date by remember { mutableStateOf(today) }
    var sort by remember { mutableStateOf(TimelineSort.APP) }
    val day = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun s(pkg: String, h: Int, m: Int, sec: Int, title: String? = null, url: String? = null) = (day + (h * 60 + m) * 60_000L).let { Session(pkg, it, it + sec * 1000L, title = title, url = url) }
    val sessions = when (today.toEpochDay() - date.toEpochDay()) {
        0L -> listOf(
            s(PHONE, 7, 40, 4),
            s("com.android.settings", 7, 41, 9),
            s(CHAT, 7, 42, 12),
            s(CHAT, 7, 50, 540),
            s(GOOGLE, 8, 5, 14, "화산은 왜 폭발할까"),
            s(CHROME, 8, 6, 260, "화산 - 나무위키", "namu.wiki"),
            s(CHROME, 8, 11, 95, "마그마와 용암의 차이", "example.com"),
            s(GOOGLE, 8, 13, 8, "용암 온도"),
            s(CHAT, 12, 20, 300),
            s(YOUTUBE, 15, 30, 840, "10분 만에 배우는 종이접기: 공룡 가족 전부 접어 보기 (초보자용 완전판)"),
            s(YOUTUBE, 15, 44, 1260, "우주 정거장의 하루"),
            s(YOUTUBE, 16, 5, 420, "Shorts"),
            s(GAME, 16, 20, 3900),
            s(PHONE, 17, 30, 3),
            s("com.android.vending", 17, 31, 10),
            s(PHONE, 17, 32, 2),
            s(GAME, 20, 0, 1500),
            s(CHROME, 20, 40, 700, url = "example.org/math/fractions"),
            s(CHROME, 21, 0, 180, url = "example.org/math/fractions"),
            s(CHROME, 21, 3, 25, "▶ 새로 나온 운동화 광고", "example.org/math/fractions"),
            s(CHROME, 21, 4, 60),
            s(CHAT, 21, 30, 6)
        )

        1L -> listOf(s(YOUTUBE, 15, 30, 840, "우주 정거장의 하루"))

        2L -> (0 until 18).map { s("example.app$it", 7 + it % 12, it * 3, 2000 - it * 100) }

        3L -> (0 until 300).map { s(YOUTUBE, 9, it, 55, "Shorts · 짧은 영상 $it") }

        else -> emptyList()
    }
    ArgosTheme {
        Surface { Box(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) { TimelineContent(TimelineRow.of(sessions, LABELS), false, date, today, sort, { date = it }, { sort = it }, {}) } }
    }
}

@Preview
@Composable
fun PeriodPreview() {
    val today = LocalDate.now()
    val daily = (0L until 7).associate { today.minusDays(it) to mapOf("com,google,android,youtube" to 2400 + it * 300, "example,game" to 1800L, "com,android,chrome" to 900 - it * 60) }
    ArgosTheme {
        Surface { Box(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) { PeriodTab(FamilyRepository.Usage(daily, daily.mapValues { it.value.values.sum() }, mapOf(today to 600L)), false, 7, LABELS) } }
    }
}

/** 누를 때마다 같은 자리의 앱이 바뀐다. */
@Preview
@Composable
fun AppIconPreview() {
    val apps = listOf(YOUTUBE to "YouTube", CHROME to "Chrome", CHAT to "대화방")
    var i by remember { mutableStateOf(0) }
    val (pkg, label) = apps[i % apps.size]
    ArgosTheme {
        Surface(onClick = { i++ }, modifier = Modifier.safeDrawingPadding()) {
            Column {
                AppIcon(pkg, label, 96.dp)
                Text(label)
            }
        }
    }
}
