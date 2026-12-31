package io.github.hwanyu365.argos.ui

import io.github.hwanyu365.argos.child.DetailExtractor
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** spec §6.3 X#6: 부모 화면에서 자녀가 보던 상세를 열 링크. */
object DetailLink {
    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
    private const val YOUTUBE_SEARCH = "https://www.youtube.com/results?search_query="
    private const val GOOGLE_SEARCH = "https://www.google.com/search?q="

    // 제어 문자·서식 문자(폭 0·방향 문자)·줄 구분자는 확인 창에서 보이지 않거나 표시를 바꿔 속일 수 있다.
    private val HIDDEN = Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]")

    // 공백 하나, 또는 UTF-8 여러 바이트로 된 글자 하나. ASCII 는 주소의 구조를 바꿀 수 있어 넣지 않는다.
    // Android 의 \p{XDigit} 는 ASCII 밖의 숫자도 받아 바이트로 바꿀 때 실패하므로 쓰지 않는다.
    private val ENCODED_CHAR = Regex("%20|%[CD][0-9A-F]%[89AB][0-9A-F]|%E[0-9A-F](?:%[89AB][0-9A-F]){2}|%F[0-9A-F](?:%[89AB][0-9A-F]){3}", RegexOption.IGNORE_CASE)
    private val READABLE = Regex("[ \\p{L}\\p{M}\\p{N}\\p{P}\\p{S}]")

    /** FR#17 목록에 보일 주소. 확인 창에는 쓰지 않는다. */
    fun readable(url: String): String = ENCODED_CHAR.replace(url) { match ->
        val bytes = match.value.split('%').drop(1).map { it.toInt(16).toByte() }.toByteArray()
        val char = String(bytes, Charsets.UTF_8)
        // 잘못된 인코딩은 대체 문자로 풀려 되돌리면 달라진다.
        if (READABLE.matches(char) && char.toByteArray().contentEquals(bytes)) char else match.value
    }

    /** FR#20 확인 창에 보일 주소. 우리가 만든 검색어만 읽을 수 있게 풀고, 자녀가 올린 주소는 그대로 보여준다. */
    fun display(link: String): String {
        val search = listOf(YOUTUBE_SEARCH, GOOGLE_SEARCH).firstOrNull { link.startsWith(it) } ?: return link
        val query = runCatching { URLDecoder.decode(link.removePrefix(search), "UTF-8") }.getOrNull() ?: return link
        return search + HIDDEN.replace(query, "")
    }

    fun of(pkg: String?, title: String?, url: String?): String? {
        val text = title?.takeIf { it.isNotBlank() }
        if (url != null) {
            val link = web(url) ?: return null
            // 호스트만 알면 주소로는 사이트 첫 화면이 열리므로, 보던 페이지를 제목으로 찾는다.
            return if (text != null && !DetailExtractor.isPlayed(title) && isHostOnly(link)) search(GOOGLE_SEARCH, text) else link
        }
        if (pkg == DetailExtractor.GOOGLE) return text?.takeUnless { DetailExtractor.isPlayed(it) }?.let { search(GOOGLE_SEARCH, it) }
        // YouTube 앱은 영상 ID 를 주지 않으므로 제목으로 검색한다 (GH-47 실측).
        if (pkg != DetailExtractor.YOUTUBE || title == null) return null
        val query = title.removePrefix("${DetailExtractor.SHORTS} · ").takeIf { it.isNotBlank() && title != DetailExtractor.SHORTS } ?: return null
        return search(YOUTUBE_SEARCH, query)
    }

    private fun search(base: String, query: String) = base + URLEncoder.encode(query, "UTF-8")

    private fun isHostOnly(link: String) = URI(link).let { it.rawPath in setOf("", "/") && it.rawQuery == null }

    // 자녀 기기는 변조될 수 있으므로 http(s) 웹 주소만 연다. 가린 토큰이 있는 주소는 열어도 깨진 페이지다.
    private fun web(url: String): String? {
        // 방향·제어 문자가 섞인 주소는 확인 창에서 다르게 보일 수 있으므로 열지 않는다.
        if ('…' in url || HIDDEN.containsMatchIn(url)) return null
        val full = if (SCHEME.containsMatchIn(url)) url else "https://$url"
        val uri = runCatching { URI(full) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        // userinfo(`신뢰할 이름@실제 호스트`)는 확인 창에서 호스트를 착각하게 하므로 열지 않는다.
        if (scheme !in setOf("http", "https") || uri.host.isNullOrEmpty() || uri.rawUserInfo != null) return null
        // 인텐트 해석은 스킴 대소문자를 구분하므로 소문자로 맞춘다.
        return scheme + full.substring(scheme!!.length)
    }
}
