package io.github.hwanyu365.argos.child

/** 접근성 노드에서 필요한 값만 옮긴 것. 추출 규칙을 Android 없이 시험하기 위해 둔다. */
interface UiNode {
    val viewId: String?
    val text: String?
    val desc: String?
    val focused: Boolean
    val cls: String?
    val children: List<UiNode>
}

data class MediaInfo(val pkg: String, val playing: Boolean, val title: String?)

/** spec §6.3. 읽는 범위는 X#0 으로 한정한다. */
object DetailExtractor {
    const val YOUTUBE = "com.google.android.youtube"
    const val GOOGLE = "com.google.android.googlequicksearchbox"

    // X#2: 실기기에서 확인한 브라우저만 (GH-1). 다른 브라우저는 확인 후 추가한다.
    private val URL_BARS = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text"
    )

    // X#2b: 다른 앱이 연 페이지(Custom Tab)의 제목. 이때 주소창은 호스트만 보여준다.
    private const val CUSTOM_TAB_TITLE = "com.android.chrome:id/title_bar"

    // X#7: 검색 결과 화면에만 있고 입력 중에는 없는 노드라, 입력 중인 글자를 읽지 않는다.
    private const val GOOGLE_QUERY = "$GOOGLE:id/googleapp_srp_search_box"
    const val SHORTS = "Shorts"

    /** X#4: 페이지 제목이나 검색어가 아니라 그 안에서 재생된 영상의 제목이라는 표시. */
    const val PLAYED = "▶ "
    private const val SHORTS_FOOTER = "$YOUTUBE:id/reel_player_footer_container"

    /** 접근성 서비스 설정의 대상 앱. OS 가 이 앱들의 화면만 전달하므로 X#0 이 코드가 아니라 설정으로도 보장된다. */
    val WATCHED_PACKAGES: Set<String> = URL_BARS.keys + GOOGLE + YOUTUBE

    // 화면에 보이지 않는 방향 제어 문자 (삼성 인터넷이 주소 앞에 붙인다).
    private val BIDI = Regex("[\u200E\u200F\u202A-\u202E\u2066-\u2069]")

    /** X#1: 포그라운드 앱의 재생 중인 미디어 제목. 브라우저·Google 앱의 제목 자리는 페이지 제목·검색어이므로 표시를 붙인다 (X#4). */
    fun mediaTitle(foreground: String, sessions: List<MediaInfo>): String? = sessions.firstOrNull { it.pkg == foreground && it.playing && !it.title.isNullOrBlank() }?.title
        ?.let { title -> if (foreground == GOOGLE || foreground in URL_BARS) unmark(title)?.takeUnless { looksLikeAddress(it.trim()) }?.let { PLAYED + it } else title }

    /** X#0·X#1b·X#2·X#3: 지원 앱이 아니면 아무것도 읽지 않는다(null). */
    fun fromScreen(pkg: String, root: UiNode): Detail? {
        URL_BARS[pkg]?.let { id ->
            val bar = find(root) { it.viewId == id } ?: return null
            // X#3: 편집 중인 주소창의 글자는 방문 주소가 아니라 입력 중인 검색어일 수 있다.
            if (bar.focused) return null
            val address = clean(bar.text) ?: return null
            return page(address, clean(find(root) { it.viewId == CUSTOM_TAB_TITLE }?.text))
        }
        if (pkg == GOOGLE) {
            val query = find(root) { it.viewId == GOOGLE_QUERY }?.let { box -> find(box) { clean(it.text) != null } } ?: return null
            return if (query.focused) null else Detail(title = clean(query.text))
        }
        if (pkg == YOUTUBE) {
            val footer = find(root) { it.viewId == SHORTS_FOOTER } ?: return null
            // 실측(GH-36): 순서가 '@채널 → @채널 구독 → 제목 → …' 이다. 마지막 '@' 문구 뒤의, 버튼 안 라벨이 아닌 첫 문구가 제목이다.
            // 채널 앞에 붙는 라벨(예: 자동 더빙)과 버튼 안 라벨(구독·좋아요 수)은 이렇게 걸러진다.
            val labels = labelsOutsideButtons(footer).toList()
            val title = labels.drop(labels.indexOfLast { it.startsWith("@") } + 1).firstOrNull()
            return Detail(title = title?.let { "$SHORTS · $it" } ?: SHORTS)
        }
        return null
    }

    private fun clean(text: String?): String? = text?.replace(BIDI, "")?.trim()?.takeIf { it.isNotEmpty() }

    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
    private val ADDRESS = Regex("[^\\s/?#]+[.:][^\\s/?#]+[/?#]\\S+")

    /** X#2b: 제목이 없는 페이지는 제목 자리에 쿼리까지 든 주소가 나온다. 제목으로 올리면 X#5 를 우회하므로 주소로 정리한다. */
    private fun page(address: String, title: String?): Detail {
        if (title == null || !isAddress(title, address)) return Detail(title = title, url = sanitizeUrl(address))
        return Detail(url = sanitizeUrl(title.replace(SCHEME, "").takeIf { startsAt(it, address) } ?: address))
    }

    private fun isAddress(title: String, host: String): Boolean = looksLikeAddress(title) || startsAt(title, host)

    private fun looksLikeAddress(title: String): Boolean = SCHEME.containsMatchIn(title) || ADDRESS.matches(title)

    private fun startsAt(address: String, host: String): Boolean = address.startsWith(host) && address.getOrNull(host.length).let { it == null || it in "/?#" }

    // X#5: 무엇을 찾아봤는지(검색어)와 어떤 영상인지(v)만 남긴다. 저장소 소유자 결정 (GH-36).
    private val KEPT_QUERY = setOf("q", "query", "search_query", "v")
    private val TOKEN = Regex("(?=.*[0-9])(?=.*[A-Za-z])[A-Za-z0-9_-]{24,}")

    /** X#5: 쿼리는 검색어·영상 ID 만 남기고 지운다. 로그인 토큰·추적 값이 Firebase 로 올라가지 않게 한다. */
    fun sanitizeUrl(url: String): String {
        val noFragment = url.substringBefore('#')
        // 경로 조각 중 24자 이상의 영문·숫자 덩어리는 토큰으로 보고 가린다 (영상 ID 같은 짧은 식별자는 남는다).
        val path = noFragment.substringBefore('?').split('/').joinToString("/") { if (TOKEN.matches(it)) "…" else it }
        val kept = noFragment.substringAfter('?', "").split('&').filter { it.substringBefore('=') in KEPT_QUERY && it.contains('=') }
        return if (kept.isEmpty()) path else "$path?${kept.joinToString("&")}"
    }

    /** X#1b 가 붙인 Shorts 표시인지. 일반 영상 제목이 우연히 'Shorts' 로 시작하는 경우와 구분한다. */
    fun isShortsTitle(title: String?): Boolean = title == SHORTS || title?.startsWith("$SHORTS · ") == true

    /** X#4: 페이지 안 광고도 미디어 세션을 만들므로, 화면에서 읽은 제목을 앞세우고 영상 제목은 구분해 남긴다. */
    fun combine(mediaTitle: String?, screen: Detail?): Detail {
        val url = screen?.url ?: return Detail(title = if (isShortsTitle(screen?.title) && mediaTitle != null && !isPlayed(mediaTitle)) mediaTitle else screen?.title?.let(::unmark) ?: mediaTitle)
        if (screen.title != null) return Detail(unmark(screen.title), url)
        // 제목 없는 페이지의 미디어 제목이 주소일 수 있다 (X#2b 와 같은 이유로 쓰지 않는다).
        val media = mediaTitle?.let(::unmark)?.takeUnless { isAddress(it.trim(), hostOf(url)) } ?: return Detail(url = url)
        return Detail(if (isYouTube(url)) media else PLAYED + media, url)
    }

    fun isPlayed(title: String?): Boolean = title?.startsWith(PLAYED) == true

    // 페이지가 스스로 붙인 표시로 영상 기록처럼 보이지 않게 한다.
    private fun unmark(title: String): String? = generateSequence(title) { it.removePrefix(PLAYED) }.first { !isPlayed(it) }.takeIf { it.isNotBlank() }

    private fun hostOf(url: String): String = url.replace(SCHEME, "").substringBefore('/').substringBefore('?')

    private fun isYouTube(url: String): Boolean = hostOf(url).lowercase().let { it == "youtube.com" || it.endsWith(".youtube.com") || it == "youtu.be" }

    /** X#0: 웹 페이지 본문으로는 내려가지 않는다. */
    private fun find(node: UiNode, pred: (UiNode) -> Boolean): UiNode? = when {
        pred(node) -> node
        node.cls == "WebView" -> null
        else -> node.children.firstNotNullOfOrNull { find(it, pred) }
    }

    private val BUTTONS = setOf("Button", "RadioButton", "ImageButton", "ToggleButton", "CheckBox")

    /** 문서 순서대로 각 노드의 글자(없으면 설명). 버튼은 자기 설명(예: '@채널 구독')만 내고 안쪽 라벨은 건너뛴다. */
    private fun labelsOutsideButtons(node: UiNode): Sequence<String> {
        val own = sequenceOf((node.text?.takeIf { it.isNotBlank() } ?: node.desc)?.trim()).filterNotNull().filter { it.isNotEmpty() }
        return if (node.cls in BUTTONS) own else own + node.children.asSequence().flatMap { labelsOutsideButtons(it) }
    }
}
