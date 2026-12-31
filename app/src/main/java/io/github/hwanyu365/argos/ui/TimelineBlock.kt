package io.github.hwanyu365.argos.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val GAP_MS = 5 * 60_000L
private const val BRIEF_MS = 60_000L
private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** 덩어리 안의 한 줄. 같은 내용이 이어지면 [row] 하나로 합치고 [durationMs] 는 실제 사용 시간의 합이다. */
data class TimelineEntry(val row: TimelineRow, val end: Long, val durationMs: Long)

/** FR#23 이어서 쓴 같은 앱. [rows] 는 시작순이고 비어 있지 않다. */
data class TimelineVisit(val rows: List<TimelineRow>) {
    val pkg get() = rows.first().pkg
    val label get() = rows.first().label
    val start get() = rows.first().start
    val end get() = rows.maxOf { it.end }
    val durationMs get() = rows.sumOf { it.durationMs }
    val key get() = rows.first().key
    val brief get() = durationMs < BRIEF_MS && rows.all { it.detail == null }

    // Shorts 는 제목마다 기록이 나뉘어 한 덩어리가 수백 줄이 될 수 있다 → 한 번만, 한 번 훑어 계산한다.
    val entries: List<TimelineEntry> by lazy {
        buildList {
            rows.forEach { row ->
                val last = lastOrNull()
                if (last != null && last.row.content == row.content) {
                    set(lastIndex, last.copy(end = maxOf(last.end, row.end), durationMs = last.durationMs + row.durationMs))
                } else {
                    add(TimelineEntry(row, row.end, row.durationMs))
                }
            }
        }
    }

    companion object {
        fun of(rows: List<TimelineRow>): List<TimelineVisit> {
            val groups = mutableListOf<MutableList<TimelineRow>>()
            var end = 0L
            rows.sortedBy { it.start }.forEach { row ->
                val last = groups.lastOrNull()
                if (last != null && last.first().pkg == row.pkg && row.start - end <= GAP_MS) {
                    last += row
                    end = maxOf(end, row.end)
                } else {
                    groups += mutableListOf(row)
                    end = row.end
                }
            }
            return groups.map { TimelineVisit(it) }
        }
    }
}

/** FR#23 시간순 목록의 한 칸. [brief] 면 짧은 덩어리 여럿을 한 줄로 접은 것이다. */
data class TimelineBlock(val visits: List<TimelineVisit>, val brief: Boolean) {
    val start get() = visits.first().start
    val end get() = visits.maxOf { it.end }
    val key get() = visits.first().key

    companion object {
        fun of(rows: List<TimelineRow>): List<TimelineBlock> = TimelineVisit.of(rows).fold(emptyList()) { done, visit ->
            val last = done.lastOrNull()
            if (last != null && visit.brief && last.visits.all { it.brief } && visit.start - last.end <= GAP_MS) {
                done.dropLast(1) + TimelineBlock(last.visits + visit, brief = true)
            } else {
                done + TimelineBlock(listOf(visit), brief = false)
            }
        }
    }
}

/** 앱을 펼쳤을 때의 한 줄. [row] 는 처음 기록, [count] 는 이 내용이 나온 덩어리 수, [durationMs] 는 실제 사용 시간의 합이다. */
data class AppContent(val row: TimelineRow, val count: Int, val end: Long, val durationMs: Long)

/** FR#22 앱별 보기의 한 줄. */
data class AppUsage(val pkg: String, val label: String, val totalMs: Long, val visits: List<TimelineVisit>, val rows: List<TimelineRow>) {
    /** 상세가 하나도 없으면 합쳐도 앱 줄과 같은 내용이라 비워 둔다. */
    val contents: List<AppContent> by lazy {
        if (rows.all { it.detail == null }) return@lazy emptyList()
        val visitsOf = visits.flatMap { visit -> visit.entries.map { it.row.content }.distinct() }.groupingBy { it }.eachCount()
        visits.flatMap { it.entries }.groupBy { it.row.content }
            .map { (content, same) -> AppContent(same.first().row, visitsOf.getValue(content), same.maxOf { it.end }, same.sumOf { it.durationMs }) }
            .sortedWith(compareBy<AppContent> { it.row.detail == null }.thenByDescending { it.durationMs }.thenBy { it.row.start })
    }

    companion object {
        fun of(rows: List<TimelineRow>): List<AppUsage> {
            // 다른 앱이 끼어든 것까지 세야 하므로 앱으로 나누기 전에 묶는다.
            val visits = TimelineVisit.of(rows).groupBy { it.pkg }
            return TimelineSort.APP.groups(rows).map { AppUsage(it.pkg!!, it.label.orEmpty(), it.totalMs, visits.getValue(it.pkg), it.rows) }
        }
    }
}

/** FR#24 하루 길이에 대한 비율로 나타낸 사용 구간. */
data class DaySpan(val from: Float, val to: Float) {
    companion object {
        fun of(rows: List<TimelineRow>, date: LocalDate, zone: ZoneId): List<DaySpan> {
            val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
            // 서머타임이 바뀌는 날은 24시간이 아니다.
            val length = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - dayStart
            return rows.filter { it.end > dayStart && it.start < dayStart + length }.map {
                DaySpan((it.start - dayStart).coerceAtLeast(0).toFloat() / length, (it.end - dayStart).coerceAtMost(length).toFloat() / length)
            }
        }
    }
}

fun clockRange(start: Long, end: Long, zone: ZoneId): String {
    val (from, to) = listOf(start, end).map { Instant.ofEpochMilli(it).atZone(zone).format(CLOCK) }
    return if (from == to) from else "$from–$to"
}
