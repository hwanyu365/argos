package io.github.hwanyu365.argos.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineSortTest {
    private fun row(pkg: String, start: Long, end: Long) = TimelineRow(pkg, pkg.uppercase(), null, start, end)

    private val a1 = row("a", 0, 10)
    private val b1 = row("b", 10, 60)
    private val a2 = row("a", 60, 100)
    private val c1 = row("c", 100, 110)
    private val rows = listOf(a2, c1, b1, a1)

    @Test
    fun `TC#67 시간순은 머리줄 없이 시작 순서로 보여준다`() {
        val group = TimelineSort.TIME.groups(rows).single()
        assertEquals(listOf(a1, b1, a2, c1), group.rows)
        assertNull(group.pkg)
    }

    @Test
    fun `TC#67 사용 시간순은 긴 세션부터, 같으면 먼저 시작한 것부터 보여준다`() {
        val group = TimelineSort.DURATION.groups(rows).single()
        assertEquals(listOf(b1, a2, a1, c1), group.rows)
        assertNull(group.pkg)
    }

    @Test
    fun `TC#67 앱별은 합계가 큰 앱부터 묶고, 같으면 패키지명순, 안은 시간순으로 보여준다`() {
        val groups = TimelineSort.APP.groups(rows)
        assertEquals(listOf("a", "b", "c"), groups.map { it.pkg })
        assertEquals(listOf("A", "B", "C"), groups.map { it.label })
        assertEquals(listOf(50L, 50L, 10L), groups.map { it.totalMs })
        assertEquals(listOf(a1, a2), groups.first().rows)
    }

    @Test
    fun `TC#67 이름이 같은 다른 앱은 따로 묶는다`() {
        val same = listOf(TimelineRow("x", "같음", null, 0, 1), TimelineRow("y", "같음", null, 1, 2))
        assertEquals(listOf("x", "y"), TimelineSort.APP.groups(same).map { it.pkg })
    }

    @Test
    fun `TC#67 기록이 없으면 묶음도 없다`() {
        TimelineSort.entries.forEach { assertEquals(emptyList<TimelineRow>(), it.groups(emptyList()).flatMap { g -> g.rows }) }
    }
}
