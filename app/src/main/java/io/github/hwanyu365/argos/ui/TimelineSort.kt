package io.github.hwanyu365.argos.ui

/** 타임라인의 한 묶음. [pkg] 가 없으면 앱으로 묶지 않은 목록이다. */
data class TimelineGroup(val pkg: String?, val label: String?, val totalMs: Long, val rows: List<TimelineRow>)

/** FR#22 타임라인 정렬. */
enum class TimelineSort {
    TIME,
    DURATION,
    APP
    ;

    fun groups(rows: List<TimelineRow>): List<TimelineGroup> {
        val byTime = rows.sortedBy { it.start }
        return when (this) {
            TIME -> listOf(group(null, byTime))
            DURATION -> listOf(group(null, byTime.sortedByDescending { it.durationMs }))
            APP -> byTime.groupBy { it.pkg }.map { (pkg, list) -> group(pkg, list) }.sortedWith(compareByDescending<TimelineGroup> { it.totalMs }.thenBy { it.pkg })
        }
    }

    private fun group(pkg: String?, rows: List<TimelineRow>) = TimelineGroup(pkg, pkg?.let { rows.first().label }, rows.sumOf { it.durationMs }, rows)

    companion object {
        /** 사용 시간순에서 (그대로 보일 것, 끝에 접을 것). 하나뿐이면 접어도 줄이 줄지 않으므로 그대로 둔다. */
        fun foldBrief(rows: List<TimelineRow>): Pair<List<TimelineRow>, List<TimelineRow>> {
            val (brief, shown) = rows.partition { TimelineVisit(listOf(it)).brief }
            return if (brief.size > 1) shown to brief else rows to emptyList()
        }
    }
}
