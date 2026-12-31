package io.github.hwanyu365.argos.ui

import io.github.hwanyu365.argos.child.Session
import io.github.hwanyu365.argos.data.PkgKey

/** FR#17 타임라인 한 줄. 상세는 제목을 우선한다 (제목이 주소보다 내용을 잘 보여줌). [site] 는 제목과 함께 온 주소다. */
data class TimelineRow(val pkg: String, val label: String, val detail: String?, val start: Long, val end: Long, val link: String? = null, val site: String? = null) {
    // 원격 항목 키(D#6)와 같은 조합이다. 변조된 자녀 기기는 같은 조합을 두 번 올릴 수 있어 [of] 가 하나만 남긴다. 앱 이름은 자녀가 바꿀 수 있어 키로 쓰지 않는다.
    val key get() = "${start}_$pkg"

    val durationMs get() = end - start

    companion object {
        fun of(sessions: List<Session>, labels: Map<String, String>): List<TimelineRow> = sessions.distinctBy { it.start to it.pkg }.sortedBy { it.start }.map {
            TimelineRow(it.pkg, labels[PkgKey.encode(it.pkg)] ?: it.pkg, it.title ?: it.url, it.start, it.end, DetailLink.of(it.pkg, it.title, it.url), it.url?.takeIf { _ -> it.title != null })
        }
    }
}
