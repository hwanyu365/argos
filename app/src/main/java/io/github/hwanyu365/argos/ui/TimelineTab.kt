package io.github.hwanyu365.argos.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hwanyu365.argos.R
import io.github.hwanyu365.argos.child.DailyAggregator
import io.github.hwanyu365.argos.data.FamilyRepository
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.catch

private val SORT_LABELS = listOf(TimelineSort.TIME to R.string.sort_time, TimelineSort.DURATION to R.string.sort_duration, TimelineSort.APP to R.string.sort_app)
private const val BRIEF_KEY = "brief"

/** FR#17·FR#22: 고른 날의 세션을 고른 정렬로 보여준다. 날짜는 오늘부터 보관 기간 안에서 옮긴다. */
@Composable
internal fun TimelineTab(repo: FamilyRepository, fid: String, uid: String, apps: Map<String, String>, onLink: (String) -> Unit) {
    val today = LocalDate.now()
    var date by remember { mutableStateOf(today) }
    var sort by rememberSaveable { mutableStateOf(TimelineSort.TIME) }
    // 구독 오류를 빈 기록으로 바꾸면 '사용하지 않음'으로 오해되므로 따로 표시한다.
    var failed by remember(fid, uid, date) { mutableStateOf(false) }
    val sessions by remember(fid, uid, date) { repo.timeline(fid, uid, date).catch { failed = true } }.collectAsState(null)
    val rows = remember(sessions, apps) { sessions?.let { TimelineRow.of(it, apps) } }
    TimelineContent(rows, failed, date, today, sort, onDate = { date = it }, onSort = { sort = it }, onLink = onLink)
}

@Composable
internal fun TimelineContent(rows: List<TimelineRow>?, failed: Boolean, date: LocalDate, today: LocalDate, sort: TimelineSort, onDate: (LocalDate) -> Unit, onSort: (TimelineSort) -> Unit, onLink: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        DateBar(date, today, onDate)
        SortPicker(sort, onSort)
        when {
            failed -> Text(stringResource(R.string.error_generic), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 16.dp))
            rows == null -> Text("…", modifier = Modifier.padding(top = 16.dp))
            rows.isEmpty() -> Text(stringResource(R.string.timeline_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp))
            // 날짜·정렬이 바뀌면 스크롤 위치와 펼친 상태를 버리고 맨 위부터 보여준다.
            else -> key(date, sort) { TimelineList(rows, date, sort, onLink) }
        }
    }
}

@Composable
private fun DateBar(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit) {
    val oldest = today.minusDays(DailyAggregator.RETENTION_DAYS - 1)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag(stringResource(R.string.resource_language)))
        val text = stringResource(if (date == today) R.string.timeline_today else R.string.timeline_date, date.monthValue, date.dayOfMonth, weekday)
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (date != today) TextButton(onClick = { onDate(today) }) { Text(stringResource(R.string.timeline_go_today)) }
        IconButton(onClick = { onDate(date.minusDays(1)) }, enabled = date > oldest) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.timeline_prev)) }
        IconButton(onClick = { onDate(date.plusDays(1)) }, enabled = date < today) { Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.timeline_next)) }
    }
}

@Composable
private fun SortPicker(sort: TimelineSort, onSort: (TimelineSort) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        SORT_LABELS.forEachIndexed { i, (option, label) ->
            val picked = sort == option
            SegmentedButton(selected = picked, onClick = { onSort(option) }, shape = SegmentedButtonDefaults.itemShape(i, SORT_LABELS.size), icon = {}) {
                // 색에만 기대지 않게 선택된 쪽을 굵게도 표시한다 (NFR#9).
                Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun TimelineList(rows: List<TimelineRow>, date: LocalDate, sort: TimelineSort, onLink: (String) -> Unit) {
    val zone = ZoneId.systemDefault()
    // 실시간으로 줄이 늘어도 같은 항목이 펼쳐져 있도록 위치가 아닌 키로 기억한다.
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    val toggle = { key: String -> open = if (key in open) open - key else open + key }
    val blocks = remember(rows, sort) { if (sort == TimelineSort.TIME) TimelineBlock.of(rows) else emptyList() }
    val apps = remember(rows, sort) { if (sort == TimelineSort.APP) AppUsage.of(rows) else emptyList() }
    val (ranked, brief) = remember(rows, sort) { if (sort == TimelineSort.DURATION) TimelineSort.foldBrief(sort.groups(rows).single().rows) else emptyList<TimelineRow>() to emptyList() }

    // 띠 눈금은 스크롤해도 남아 있어야 아래 앱들의 띠를 읽을 수 있다.
    Column(Modifier.padding(top = 16.dp)) {
        if (sort == TimelineSort.APP) {
            HourAxis(Modifier.padding(start = APP_INDENT))
        } else {
            DayStrip(remember(rows, date, zone) { DaySpan.of(rows, date, zone) }, 20.dp)
            HourAxis(Modifier.padding(top = 4.dp))
        }
        LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            when (sort) {
                TimelineSort.TIME -> timeItems(blocks, zone, open, toggle, onLink)

                TimelineSort.DURATION -> {
                    items(ranked, key = { it.key }) { RankedItem(it, zone, onLink) }
                    if (brief.isNotEmpty()) {
                        item(key = BRIEF_KEY) { BriefHeader(brief.map { it.pkg to it.label }, brief.size, null, BRIEF_KEY in open) { toggle(BRIEF_KEY) } }
                        if (BRIEF_KEY in open) items(brief, key = { it.key }) { RankedItem(it, zone, onLink) }
                    }
                }

                TimelineSort.APP -> apps.forEach { app ->
                    item(key = app.pkg) { AppItem(app, date, zone, app.pkg in open) { toggle(app.pkg) } }
                    if (app.pkg in open) {
                        items(app.contents, key = { "content_${it.row.key}" }) { Box(Modifier.animateItem().padding(start = APP_INDENT)) { ContentItem(it, zone, onLink) } }
                        if (app.contents.isEmpty()) {
                            items(app.visits.flatMap { it.entries }, key = { "entry_${it.row.key}" }) { Box(Modifier.animateItem().padding(start = APP_INDENT)) { EntryItem(it, zone, onLink) } }
                        }
                    }
                }
            }
        }
    }
}

private val ICON = 40.dp
private val APP_INDENT = ICON + 12.dp
private val END_SLOT = 16.dp

private fun LazyListScope.timeItems(blocks: List<TimelineBlock>, zone: ZoneId, open: List<String>, toggle: (String) -> Unit, onLink: (String) -> Unit) {
    blocks.forEachIndexed { i, block ->
        val last = i == blocks.lastIndex
        if (block.brief) {
            val shown = block.key in open
            item(key = "brief_${block.key}") {
                Box(Modifier.rail(top = i > 0, bottom = !last || shown)) {
                    BriefHeader(block.visits.map { it.pkg to it.label }, block.visits.size, clockRange(block.start, block.end, zone), shown) { toggle(block.key) }
                }
            }
            if (shown) block.visits.forEachIndexed { j, visit -> visitItems(visit, zone, first = false, last = last && j == block.visits.lastIndex, onLink) }
        } else {
            visitItems(block.visits.single(), zone, first = i == 0, last = last, onLink)
        }
    }
}

/** 한 덩어리가 수백 줄일 수 있어 줄마다 목록 항목으로 둔다. */
private fun LazyListScope.visitItems(visit: TimelineVisit, zone: ZoneId, first: Boolean, last: Boolean, onLink: (String) -> Unit) {
    val many = visit.entries.size > 1
    item(key = visit.key) { Box(Modifier.rail(top = !first, bottom = !last || many)) { VisitItem(visit, zone, onLink) } }
    if (many) {
        items(visit.entries, key = { "entry_${it.row.key}" }) { Box(Modifier.rail(top = true, bottom = !last || it !== visit.entries.last()).padding(start = APP_INDENT)) { EntryItem(it, zone, onLink) } }
    }
}

/** 아이콘을 세로선으로 이어 순서를 보여준다. */
@Composable
private fun Modifier.rail(top: Boolean, bottom: Boolean): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return fillMaxWidth().drawBehind {
        val x = ICON.toPx() / 2
        val from = if (top) 0f else size.height / 2
        val to = if (bottom) size.height else minOf(size.height / 2, ICON.toPx() / 2)
        if (to > from) drawLine(color, Offset(x, from), Offset(x, to), strokeWidth = 2.dp.toPx())
    }
}

@Composable
private fun VisitItem(visit: TimelineVisit, zone: ZoneId, onLink: (String) -> Unit) {
    // 줄이 여럿이면 내용은 뒤따르는 항목이 보여준다.
    val single = visit.entries.singleOrNull()?.row
    Linkable(single?.link, onLink, Alignment.Top, Modifier.padding(vertical = 6.dp)) {
        AppIcon(visit.pkg, visit.label, ICON)
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(visit.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            single?.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            Caption(captionOf(clockRange(visit.start, visit.end, zone), single?.site))
        }
        Text(duration(visit.durationMs), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun EntryItem(entry: TimelineEntry, zone: ZoneId, onLink: (String) -> Unit) {
    val row = entry.row
    val time = clockRange(row.start, entry.end, zone)
    Linkable(row.link, onLink) {
        Column(Modifier.weight(1f)) {
            Text(row.detail ?: time, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.detail != null) Caption(captionOf(time, row.site))
        }
        Text(duration(entry.durationMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ContentItem(content: AppContent, zone: ZoneId, onLink: (String) -> Unit) {
    val row = content.row
    val count = if (content.count > 1) pluralStringResource(R.plurals.timeline_visits, content.count, content.count) else null
    Linkable(row.link, onLink) {
        Column(Modifier.weight(1f)) {
            Text(row.detail ?: stringResource(R.string.timeline_no_detail), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Caption(captionOf(count, clockRange(row.start, content.end, zone), row.site))
        }
        Text(duration(content.durationMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** FR#20: 링크가 있으면 줄 전체를 누를 수 있고 끝에 열기 아이콘을 붙인다. 링크가 없어도 자리를 비워 사용 시간의 오른쪽 끝을 맞춘다. */
@Composable
private fun Linkable(link: String?, onLink: (String) -> Unit, align: Alignment.Vertical = Alignment.CenterVertically, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val click = if (link == null) Modifier else Modifier.clickable(onClickLabel = stringResource(R.string.link_open)) { onLink(link) }
    Row(modifier.then(click).fillMaxWidth().heightIn(min = if (link == null) 32.dp else 48.dp).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = align) {
        content()
        Box(Modifier.width(END_SLOT).padding(top = if (align == Alignment.Top) 4.dp else 0.dp)) {
            if (link != null) Icon(painterResource(R.drawable.ic_open_in_new), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun captionOf(vararg parts: String?) = parts.filterNotNull().joinToString("  ")

@Composable
private fun RankedItem(row: TimelineRow, zone: ZoneId, onLink: (String) -> Unit) {
    Linkable(row.link, onLink) {
        AppIcon(row.pkg, row.label, ICON)
        Column(Modifier.weight(1f).padding(start = 4.dp, top = 6.dp, bottom = 6.dp)) {
            Text(row.detail ?: row.label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Caption(captionOf(row.label.takeIf { row.detail != null }, clockRange(row.start, row.end, zone)))
            row.site?.let { Caption(it) }
        }
        Text(duration(row.durationMs), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun AppItem(app: AppUsage, date: LocalDate, zone: ZoneId, open: Boolean, onToggle: () -> Unit) {
    Row(Modifier.toggle(open, onToggle).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.pkg, app.label, ICON)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Caption(pluralStringResource(R.plurals.timeline_visits, app.visits.size, app.visits.size))
                }
                Text(duration(app.totalMs), style = MaterialTheme.typography.titleMedium)
                Chevron(open)
            }
            DayStrip(remember(app, date, zone) { DaySpan.of(app.rows, date, zone) }, 10.dp)
        }
    }
}

@Composable
private fun BriefHeader(apps: List<Pair<String, String>>, count: Int, time: String?, open: Boolean, onToggle: () -> Unit) {
    val names = apps.distinctBy { it.first }
    Row(Modifier.toggle(open, onToggle).heightIn(min = 48.dp).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        names.first().let { (pkg, label) -> Box(Modifier.size(ICON), contentAlignment = Alignment.Center) { AppIcon(pkg, label, 24.dp) } }
        Column(Modifier.weight(1f)) {
            Text(pluralStringResource(R.plurals.timeline_brief, count, count), style = MaterialTheme.typography.bodyMedium)
            Caption(captionOf(time, names.joinToString(", ") { it.second }))
        }
        Chevron(open)
    }
}

@Composable
private fun Modifier.toggle(open: Boolean, onToggle: () -> Unit): Modifier {
    val state = stringResource(if (open) R.string.expanded else R.string.collapsed)
    return clickable(onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand), onClick = onToggle).semantics { stateDescription = state }
}

@Composable
private fun Chevron(open: Boolean) {
    val angle by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Icon(painterResource(R.drawable.ic_expand_more), null, Modifier.padding(start = 4.dp).size(20.dp).rotate(angle), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
private fun duration(ms: Long) = formatDuration(ms, stringResource(R.string.unit_sec), stringResource(R.string.unit_min), stringResource(R.string.unit_hour))
