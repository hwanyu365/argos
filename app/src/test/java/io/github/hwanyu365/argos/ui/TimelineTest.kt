package io.github.hwanyu365.argos.ui

import io.github.hwanyu365.argos.child.Session
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineTest {
    @Test
    fun `TC#32 선택한 날짜의 세션을 시작 시각 오름차순으로 보여주고 앱 이름을 붙인다`() {
        val rows = TimelineRow.of(
            listOf(Session("com.kakao.talk", 2_000, 62_000), Session("com.google.android.youtube", 1_000, 1_800, title = "Shorts · 고양이")),
            labels = mapOf("com,google,android,youtube" to "YouTube")
        )
        assertEquals(listOf("YouTube", "com.kakao.talk"), rows.map { it.label })
        assertEquals("Shorts · 고양이", rows.first().detail)
        assertEquals(60_000L, rows.last().durationMs)
    }

    @Test
    fun `TC#32 상세는 제목을 우선하고 없으면 주소를 쓴다`() {
        val rows = TimelineRow.of(listOf(Session("c", 0, 1_000, url = "a.com"), Session("d", 2_000, 3_000, title = "t", url = "b.com")), emptyMap())
        assertEquals(listOf("a.com", "t"), rows.map { it.detail })
        assertEquals(listOf("https://a.com", "https://www.google.com/search?q=t"), rows.map { it.link })
    }

    @Test
    fun `TC#69 제목과 주소가 모두 있으면 주소를 따로 보여주고, 하나뿐이면 한 줄만 보여준다`() {
        val rows = TimelineRow.of(listOf(Session("c", 0, 1, title = "t", url = "b.com"), Session("c", 1, 2, url = "a.com"), Session("c", 2, 3, title = "t")), emptyMap())
        assertEquals(listOf("t", "a.com", "t"), rows.map { it.detail })
        assertEquals(listOf("b.com", null, null), rows.map { it.site })
    }

    @Test
    fun `TC#32 이름이 같은 다른 앱이 같은 시각에 시작해도 행 키가 겹치지 않는다`() {
        val rows = TimelineRow.of(listOf(Session("a.x", 0, 1_000), Session("b.x", 0, 1_000)), mapOf("a,x" to "같음", "b,x" to "같음"))
        assertEquals(2, rows.map { it.key }.toSet().size)
    }

    @Test
    fun `TC#79 같은 앱·같은 시작의 기록이 두 번 오면 하나만 보여준다`() {
        assertEquals(listOf("x"), TimelineRow.of(listOf(Session("c", 0, 1, title = "x"), Session("c", 0, 2, title = "y")), emptyMap()).map { it.detail })
    }

    @Test
    fun `TC#81 페이지에서 재생된 영상은 주소를 앞에, 영상 제목을 아래에 보여주고 주소를 연다`() {
        val row = TimelineRow.of(listOf(Session("c", 0, 1, title = "▶ 영상", url = "b.com")), emptyMap()).single()
        assertEquals(listOf("b.com", "▶ 영상", "https://b.com"), listOf(row.detail, row.site, row.link))
    }

    @Test
    fun `TC#81 재생 표시가 붙은 Google 앱 제목은 링크가 없고, YouTube 앱 제목은 그대로 검색한다`() {
        assertEquals(null, DetailLink.of("com.google.android.googlequicksearchbox", "▶ 영상", null))
        assertEquals("https://www.youtube.com/results?search_query=%E2%96%B6+a", DetailLink.of("com.google.android.youtube", "▶ a", null))
    }

    @Test
    fun `TC#81 자녀 카드는 재생된 영상일 때만, 실시간 탭은 늘 주소를 함께 보여준다`() {
        fun card(title: String?, url: String?) = ChildCard("", null, null, null, title, url, true, null)
        val played = card("▶ 영상", "b.com")
        assertEquals(listOf("b.com", "▶ 영상"), played.detailLines(full = false))
        assertEquals(listOf("b.com", "▶ 영상"), played.detailLines(full = true))
        assertEquals(listOf("제목"), card("제목", "b.com").detailLines(full = false))
        assertEquals(listOf("제목", "b.com"), card("제목", "b.com").detailLines(full = true))
        assertEquals(emptyList<String>(), card(null, null).detailLines(full = true))
    }

    private fun shown(url: String) = TimelineRow.of(listOf(Session("com.android.chrome", 0, 1, url = url)), emptyMap()).single().detail

    @Test
    fun `TC#85 주소의 공백과 ASCII 밖의 글자는 풀어서 보여준다`() {
        assertEquals("b.com/w/고양이 a", shown("b.com/w/%EA%B3%A0%EC%96%91%EC%9D%B4%20a"))
        assertEquals("b.com/①e\u0301", shown("b.com/%E2%91%A0e%CC%81"))
        assertEquals("b.com/w/ジョ《é》😀", shown("b.com/w/%e3%82%b8%E3%83%A7%E3%80%8A%C3%A9%E3%80%8B%F0%9F%98%80"))
    }

    @Test
    fun `TC#85 구조를 바꾸거나 보이지 않는 글자와 잘못된 인코딩은 그대로 둔다`() {
        listOf(
            "b.com/%2F%3F%23%40%25%41", "b.com/%2520", "b.com/%0A%00%C2%85", "b.com/%E2%80%AEa%E2%80%8B", "b.com/%C2%A0%E3%80%80%E2%80%A8",
            "b.com/%EA%B3", "b.com/%ED%A0%80", "b.com/%E0%80%AF", "b.com/%EF%BF%BF", "b.com/100%", "b.com/%zz", "b.com/%E\uD835\uDFD8%80%80", "b.com/%C\u0663%A9"
        ).forEach { assertEquals(it, shown(it)) }
        assertEquals("b.com/고%EA%B3", shown("b.com/%EA%B3%A0%EA%B3"))
    }

    @Test
    fun `TC#85 링크와 확인 창은 자녀가 올린 주소 그대로다`() {
        val url = "b.com/w/a%20%EA%B3%A0"
        val row = TimelineRow.of(listOf(Session("com.android.chrome", 0, 1, title = "t", url = url)), emptyMap()).single()
        assertEquals("b.com/w/a 고", row.site)
        assertEquals("https://$url", row.link)
        assertEquals("https://$url", DetailLink.display(row.link!!))
    }

    @Test
    fun `TC#85 자녀 카드와 실시간 탭도 주소를 풀고 제목은 그대로 둔다`() {
        fun card(title: String?) = ChildCard("", null, null, null, title, "b.com/a%20b", true, null)
        assertEquals(listOf("b.com/a b"), card(null).detailLines(full = false))
        assertEquals(listOf("100%20", "b.com/a b"), card("100%20").detailLines(full = true))
        assertEquals(listOf("b.com/a b", "▶ 100%20"), card("▶ 100%20").detailLines(full = true))
    }
}
