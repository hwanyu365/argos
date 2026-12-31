package io.github.hwanyu365.argos.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ICON_PX = 144

// 부모 기기에 없는 앱도 기억한다 → 목록에 다시 나올 때마다 조회하지 않는다.
private val cache = LruCache<String, Optional<Bitmap>>(128)

/** FR#25: 부모 기기에 같은 앱이 있으면 그 아이콘, 없으면 이름 첫 글자. 옆에 앱 이름이 있으므로 화면 낭독에서는 뺀다. */
@Composable
internal fun AppIcon(pkg: String, label: String, size: Dp, modifier: Modifier = Modifier) {
    // produceState 는 키가 바뀌어도 이전 값을 지우지 않는다 → 앱이 바뀌면 상태를 새로 만들어 이전 아이콘이 남지 않게 한다.
    key(pkg) { AppIconOf(pkg, label, size, modifier) }
}

/** 이모지로 시작하는 이름도 있으므로 char 가 아니라 코드 포인트로 자른다. */
internal fun initialOf(label: String) = if (label.isEmpty()) "" else label.substring(0, label.offsetByCodePoints(0, 1)).uppercase()

@Composable
private fun AppIconOf(pkg: String, label: String, size: Dp, modifier: Modifier) {
    val pm = LocalContext.current.packageManager
    val icon by produceState(cache.get(pkg), pkg) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { Optional.ofNullable(runCatching { pm.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX) }.getOrNull()) }.also { cache.put(pkg, it) }
        }
    }
    val bitmap = icon?.orElse(null)
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), contentDescription = null, modifier = modifier.size(size))
    } else {
        Box(modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(MaterialTheme.colorScheme.secondaryContainer).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            // 아이콘 크기가 고정이라 글자도 글꼴 배율을 따르지 않게 한다.
            val font = with(LocalDensity.current) { (size * 0.46f).toSp() }
            Text(initialOf(label), fontSize = font, lineHeight = font, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
