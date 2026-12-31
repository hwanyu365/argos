package io.github.hwanyu365.argos.ui

import io.github.hwanyu365.argos.child.DetailExtractor
import io.github.hwanyu365.argos.child.Session
import io.github.hwanyu365.argos.data.PkgKey

/** FR#17 보여줄 상세와 그 아래 줄. 제목이 주소보다 내용을 잘 보여주므로 앞에 두되, 페이지에서 재생된 영상은 무엇을 봤는지가 주소라 뒤에 둔다. */
fun detailLines(title: String?, url: String?): Pair<String?, String?> {
    val address = url?.let(DetailLink::readable)
    return when {
        title == null || address == null -> (title ?: address) to null
        DetailExtractor.isPlayed(title) -> address to title
        else -> title to address
    }
}

/** FR#17 타임라인 한 줄. [detail]·[site] 는 [detailLines] 의 두 줄이다. */
data class TimelineRow(val pkg: String, val label: String, val detail: String?, val start: Long, val end: Long, val link: String? = null, val site: String? = null) {
    // 원격 항목 키(D#6)와 같은 조합이다. 변조된 자녀 기기는 같은 조합을 두 번 올릴 수 있어 [of] 가 하나만 남긴다. 앱 이름은 자녀가 바꿀 수 있어 키로 쓰지 않는다.
    val key get() = "${start}_$pkg"

    val durationMs get() = end - start

    /** 같으면 같은 내용을 본 기록이다. */
    val content get() = Triple(detail, site, link)

    companion object {
        fun of(sessions: List<Session>, labels: Map<String, String>): List<TimelineRow> = sessions.distinctBy { it.start to it.pkg }.sortedBy { it.start }.map {
            val (detail, site) = detailLines(it.title, it.url)
            TimelineRow(it.pkg, labels[PkgKey.encode(it.pkg)] ?: it.pkg, detail, it.start, it.end, DetailLink.of(it.pkg, it.title, it.url), site)
        }
    }
}
