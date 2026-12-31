package io.github.hwanyu365.argos.ui

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineBlockTest {
    private val min = 60_000L

    private fun row(pkg: String, start: Long, end: Long, detail: String? = null, site: String? = null, link: String? = null) = TimelineRow(pkg, pkg.uppercase(), detail, start, end, link, site)

    private fun shape(rows: List<TimelineRow>) = TimelineBlock.of(rows).map { b -> b.brief to b.visits.map { it.rows.size } }

    @Test
    fun `TC#72 이웃한 같은 앱은 사이가 5분 이하면 한 덩어리로 묶는다`() {
        val rows = listOf(row("a", 0, 2 * min), row("a", 7 * min, 9 * min), row("a", 14 * min + 1, 20 * min))
        assertEquals(listOf(false to listOf(2), false to listOf(1)), shape(rows))
    }

    @Test
    fun `TC#72 다른 앱이 끼어들면 나누고, 입력 순서와 무관하게 시작순으로 본다`() {
        val rows = listOf(row("a", 4 * min, 6 * min), row("b", 2 * min, 4 * min), row("a", 0, 2 * min))
        assertEquals(listOf("a", "b", "a"), TimelineBlock.of(rows).map { it.visits.single().pkg })
    }

    @Test
    fun `TC#72 먼저 끝난 기록이 뒤에 와도 덩어리의 끝은 가장 늦은 시각이다`() {
        val visit = TimelineBlock.of(listOf(row("a", 0, 10 * min), row("a", min, 2 * min), row("a", 12 * min, 13 * min))).single().visits.single()
        assertEquals(13 * min, visit.end)
        assertEquals(12 * min, visit.durationMs)
    }

    @Test
    fun `TC#72 상세·주소·링크가 모두 같은 이웃만 한 줄로 합친다`() {
        val visit = TimelineVisit(listOf(row("a", 0, 1, "t", "x.com", "l"), row("a", 2, 4, "t", "x.com", "l"), row("a", 4, 5, "t", "y.com", "l"), row("a", 5, 6, "t", "y.com", "m"), row("a", 6, 7)))
        assertEquals(listOf(3L, 1L, 1L, 1L), visit.entries.map { it.durationMs })
        assertEquals(listOf(4L, 5L, 6L, 7L), visit.entries.map { it.end })
    }

    @Test
    fun `TC#73 상세 없는 1분 미만 덩어리가 이어지면 한 줄로 접는다`() {
        val rows = listOf(row("a", 0, 1_000), row("b", 2_000, 3_000), row("c", 4_000, 5_000))
        assertEquals(listOf(true to listOf(1, 1, 1)), shape(rows))
    }

    @Test
    fun `TC#73 하나뿐이거나 상세가 있거나 1분 이상이거나 떨어져 있으면 접지 않는다`() {
        assertEquals(listOf(false), TimelineBlock.of(listOf(row("a", 0, 1_000))).map { it.brief })
        assertEquals(listOf(false, false), TimelineBlock.of(listOf(row("a", 0, 1_000), row("b", 2_000, 3_000, "검색어"))).map { it.brief })
        assertEquals(listOf(false, false), TimelineBlock.of(listOf(row("a", 0, 1_000), row("b", 2_000, 2_000 + min))).map { it.brief })
        assertEquals(listOf(false, false), TimelineBlock.of(listOf(row("a", 0, 1_000), row("b", 1_001 + 5 * min, 2_000 + 5 * min))).map { it.brief })
    }

    @Test
    fun `TC#73 접은 줄 앞뒤의 긴 기록은 그대로 둔다`() {
        val rows = listOf(row("a", 0, min), row("b", min, min + 1), row("c", min + 1, min + 2), row("d", min + 2, 3 * min))
        assertEquals(listOf(false to listOf(1), true to listOf(1, 1), false to listOf(1)), shape(rows))
    }

    @Test
    fun `TC#74 앱별 요약은 합계순이고 횟수는 덩어리 수다`() {
        val rows = listOf(row("a", 0, min), row("a", min, 2 * min), row("b", 2 * min, 12 * min), row("a", 12 * min, 13 * min))
        val apps = AppUsage.of(rows)
        assertEquals(listOf("b", "a"), apps.map { it.pkg })
        assertEquals(listOf(10 * min, 3 * min), apps.map { it.totalMs })
        assertEquals(listOf(1, 2), apps.map { it.visits.size })
    }

    @Test
    fun `TC#74 사용 시간순은 상세 없는 1분 미만이 둘 이상일 때만 뒤로 접는다`() {
        val long = row("a", 0, 5 * min)
        val named = row("b", 6 * min, 6 * min + 2, "검색어")
        val s1 = row("c", 7 * min, 7 * min + 9)
        val s2 = row("d", 8 * min, 8 * min + 5)
        assertEquals(listOf(long, named) to listOf(s1, s2), TimelineSort.foldBrief(listOf(long, s1, s2, named)))
        assertEquals(listOf(long, s1, named) to emptyList<TimelineRow>(), TimelineSort.foldBrief(listOf(long, s1, named)))
    }

    @Test
    fun `TC#75 띠 구간은 그날 안의 비율이고 밖은 잘라낸다`() {
        val zone = ZoneId.of("Asia/Seoul")
        val date = LocalDate.of(2026, 1, 2)
        val day = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val h = 3_600_000L
        val spans = DaySpan.of(listOf(row("a", day + 6 * h, day + 12 * h), row("a", day - h, day + 3 * h), row("a", day + 23 * h, day + 25 * h), row("a", day - 2 * h, day - h), row("a", day + 24 * h, day + 25 * h)), date, zone)
        assertEquals(listOf(DaySpan(0.25f, 0.5f), DaySpan(0f, 0.125f), DaySpan(23 / 24f, 1f)), spans)
    }

    @Test
    fun `TC#75 23시간인 날은 그날 길이로 나눈다`() {
        val zone = ZoneId.of("America/New_York")
        val date = LocalDate.of(2026, 3, 8)
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(22 / 23f, DaySpan.of(listOf(row("a", end - 3_600_000L, end)), date, zone).single().from, 1e-6f)
    }

    @Test
    fun `TC#76 같은 분에 끝나면 시각 하나, 아니면 시작과 끝을 보여준다`() {
        val zone = ZoneId.of("UTC")
        assertEquals("00:01", clockRange(min, min + 59_000, zone))
        assertEquals("00:01–00:03", clockRange(min, 3 * min, zone))
    }

    @Test
    fun `TC#73 사이가 정확히 5분이면 접는다`() {
        assertEquals(listOf(true to listOf(1, 1)), shape(listOf(row("a", 0, 1_000), row("b", 1_000 + 5 * min, 2_000 + 5 * min))))
    }

    @Test
    fun `TC#78 앱 이름 첫 글자는 이모지도 온전히 자르고 영문은 대문자로 쓴다`() {
        assertEquals(listOf("🎮", "대", "E", ""), listOf("🎮게임", "대화방", "example", "").map { initialOf(it) })
    }

    @Test
    fun `TC#82 앱을 펼치면 같은 내용을 합쳐 합계순으로 보여주고 상세 없는 기록은 끝에 둔다`() {
        val rows = listOf(
            row("a", 0, min, "x.com", link = "x"),
            row("a", min, 9 * min),
            row("b", 9 * min, 10 * min),
            row("a", 10 * min, 13 * min, "y.com", link = "y"),
            row("a", 13 * min, 17 * min, "x.com", link = "x"),
            row("a", 17 * min, 18 * min, "x.com", "▶ 영상", "x")
        )
        val contents = AppUsage.of(rows).first { it.pkg == "a" }.contents
        assertEquals(listOf("x.com", "y.com", "x.com", null), contents.map { it.row.detail })
        assertEquals(listOf(5 * min, 3 * min, min, 8 * min), contents.map { it.durationMs })
        assertEquals(listOf(2, 1, 1, 1), contents.map { it.count })
        assertEquals(0L to 17 * min, contents.first().let { it.row.start to it.end })
    }

    @Test
    fun `TC#82 상세가 하나도 없는 앱은 합치지 않는다`() {
        assertEquals(emptyList<AppContent>(), AppUsage.of(listOf(row("a", 0, min), row("a", 20 * min, 21 * min))).single().contents)
    }

    @Test
    fun `TC#82 제목이 같아도 주소가 다르면 따로 두고, 합계가 같으면 먼저 시작한 것부터 보여준다`() {
        val rows = listOf(row("a", 0, min, "홈", "y.com"), row("a", min, 2 * min, "홈", "x.com"))
        assertEquals(listOf("y.com", "x.com"), AppUsage.of(rows).single().contents.map { it.row.site })
    }

    @Test
    fun `TC#84 펼친 줄의 횟수는 그 내용이 나온 덩어리 수라 앱 줄의 횟수를 넘지 않는다`() {
        val rows = listOf(
            row("a", 0, min, "x.com"),
            row("a", min, 2 * min, "y.com"),
            row("a", 2 * min, 3 * min, "x.com"),
            row("a", 3 * min, 4 * min, "y.com"),
            row("a", 4 * min, 5 * min, "x.com"),
            row("a", 20 * min, 21 * min, "x.com")
        )
        val app = AppUsage.of(rows).single()
        assertEquals(2, app.visits.size)
        assertEquals(listOf(Triple("x.com", 2, 4 * min), Triple("y.com", 1, 2 * min)), app.contents.map { Triple(it.row.detail, it.count, it.durationMs) })
    }
}
