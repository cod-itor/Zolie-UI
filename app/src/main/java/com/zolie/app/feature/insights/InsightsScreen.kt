package com.zolie.app.feature.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.InsightsApi
import com.zolie.app.core.network.dto.DailyInsightDto
import com.zolie.app.core.network.dto.InsightsDto
import com.zolie.app.core.network.dto.TopPostDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

enum class InsightMetric { REACH, VISITS, FOLLOWERS }

class InsightsViewModel(private val api: InsightsApi, private val json: Json) : ViewModel() {
    var days by mutableStateOf(DEFAULT_DAYS)
        private set
    var state by mutableStateOf<UiState<InsightsDto>>(UiState.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set

    private var job: Job? = null

    init {
        load()
    }

    fun select(next: Int) {
        if (next == days) return
        days = next
        load()
    }

    fun load() {
        job?.cancel()
        if (state is UiState.Content) refreshing = true else state = UiState.Loading
        val requested = days
        job = viewModelScope.launch {
            val result = safeApiCall(json) { api.mine(requested) }
            state = when (result) {
                is ApiResult.Success -> if (InsightsRules.isEmpty(result.data)) UiState.Empty else UiState.Content(result.data)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
            refreshing = false
        }
    }

    companion object {
        val PERIODS = listOf(7, 14, 28, 90)
        const val DEFAULT_DAYS = 7
    }
}

object InsightsRules {
    fun isEmpty(data: InsightsDto): Boolean =
        data.accountsReached == 0L && data.profileVisits == 0L && data.newFollowers == 0L &&
            data.topPosts.isEmpty() && data.daily.all { it.reach == 0L && it.profileVisits == 0L && it.newFollowers == 0L }

    fun series(daily: List<DailyInsightDto>, metric: InsightMetric): List<Long> = daily.sortedBy { it.date }.map {
        when (metric) {
            InsightMetric.REACH -> it.reach
            InsightMetric.VISITS -> it.profileVisits
            InsightMetric.FOLLOWERS -> it.newFollowers
        }
    }

    fun audienceShare(viewers: Long, total: Long): Float = if (total <= 0) 0f else (viewers.toFloat() / total).coerceIn(0f, 1f)
}

@Composable
fun InsightsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val vm = viewModel { InsightsViewModel(container.insightsApi, container.json) }
    var metric by rememberSaveable { mutableStateOf(InsightMetric.REACH) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
    ) {
        ZolieTopBar(title = stringResource(R.string.insights_title), onBack = onBack)
        LazyRow(
            contentPadding = PaddingValues(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            items(InsightsViewModel.PERIODS) { period ->
                val active = period == vm.days
                Surface(
                    shape = CircleShape,
                    color = if (active) colors.brandPrimary else colors.surfaceContainer,
                    onClick = { vm.select(period) }
                ) {
                    Text(
                        stringResource(R.string.insights_days, period),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) colors.brandOnPrimary else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                    )
                }
            }
        }
        if (vm.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.brandPrimary, trackColor = colors.surfaceContainer)
        ZolieStateContent(
            state = vm.state,
            onRetry = vm::load,
            empty = EmptySpec(
                icon = Icons.Outlined.Insights,
                title = stringResource(R.string.insights_empty_title),
                subtitle = stringResource(R.string.insights_empty_body)
            ),
            loading = { InsightsSkeleton() },
            modifier = Modifier.weight(1f)
        ) { data ->
            LazyColumn(
                contentPadding = PaddingValues(start = ZolieSpacing.lg, end = ZolieSpacing.lg, bottom = ZolieSpacing.xxxl),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "stats") {
                    Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                        StatCard(stringResource(R.string.insights_reached), data.accountsReached, metric == InsightMetric.REACH, Modifier.weight(1f)) { metric = InsightMetric.REACH }
                        StatCard(stringResource(R.string.insights_visits), data.profileVisits, metric == InsightMetric.VISITS, Modifier.weight(1f)) { metric = InsightMetric.VISITS }
                        StatCard(stringResource(R.string.insights_followers), data.newFollowers, metric == InsightMetric.FOLLOWERS, Modifier.weight(1f)) { metric = InsightMetric.FOLLOWERS }
                    }
                }
                item(key = "chart") {
                    Card {
                        Text(
                            stringResource(
                                when (metric) {
                                    InsightMetric.REACH -> R.string.insights_chart_reach
                                    InsightMetric.VISITS -> R.string.insights_chart_visits
                                    InsightMetric.FOLLOWERS -> R.string.insights_chart_followers
                                }
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.height(ZolieSpacing.md))
                        val values = remember(data.daily, metric) { InsightsRules.series(data.daily, metric) }
                        LineChart(values = values, animationKey = "${data.days}-$metric", modifier = Modifier.fillMaxWidth().height(160.dp))
                        val sorted = remember(data.daily) { data.daily.sortedBy { it.date } }
                        if (sorted.size >= 2) {
                            Row(Modifier.fillMaxWidth().padding(top = ZolieSpacing.xs)) {
                                Text(shortDate(sorted.first().date), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                                Spacer(Modifier.weight(1f))
                                Text(shortDate(sorted.last().date), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                            }
                        }
                    }
                }
                item(key = "top") {
                    Card {
                        Text(stringResource(R.string.insights_top_posts), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                        Spacer(Modifier.height(ZolieSpacing.sm))
                        if (data.topPosts.isEmpty()) {
                            Text(stringResource(R.string.insights_no_posts), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        } else {
                            data.topPosts.forEachIndexed { index, post -> TopPostRow(index + 1, post) { onOpenPost(post.postId) } }
                        }
                    }
                }
                item(key = "audience") {
                    Card {
                        Text(stringResource(R.string.insights_audience), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                        Spacer(Modifier.height(ZolieSpacing.sm))
                        val places = data.audience.filter { !it.city.isNullOrBlank() }
                        if (places.isEmpty()) {
                            Text(stringResource(R.string.insights_no_audience), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        } else {
                            val total = places.sumOf { it.viewers }
                            places.forEach { place ->
                                val share = InsightsRules.audienceShare(place.viewers, total)
                                Column(Modifier.padding(vertical = ZolieSpacing.xs)) {
                                    Row {
                                        Text(place.city.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                        Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.surfaceContainer)) {
                                        Box(Modifier.fillMaxWidth(share).height(6.dp).clip(CircleShape).background(colors.brandPrimary))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.surfaceDefault)
            .padding(ZolieSpacing.lg)
    ) { content() }
}

@Composable
private fun StatCard(label: String, value: Long, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(if (selected) colors.brandPrimaryContainer else colors.surfaceDefault)
            .clickable(onClick = onClick)
            .padding(ZolieSpacing.md)
    ) {
        Text(
            NumberFormat.getIntegerInstance().format(value),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (selected) colors.brandOnPrimaryContainer else colors.textPrimary
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 2)
    }
}

@Composable
private fun LineChart(values: List<Long>, animationKey: String, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val progress = remember { Animatable(0f) }
    LaunchedEffect(animationKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(ZolieMotion.EMPHASIZED_MS * 2))
    }
    val line = colors.brandPrimary
    val grid = colors.borderSubtle
    Canvas(modifier) {
        val step = size.height / 3
        repeat(4) { i -> drawLine(grid, Offset(0f, step * i), Offset(size.width, step * i), strokeWidth = 1f) }
        if (values.isEmpty()) return@Canvas
        val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
        val points = values.mapIndexed { i, v ->
            val x = if (values.size == 1) size.width / 2 else size.width * i / (values.size - 1)
            Offset(x, size.height - (v / max) * size.height * 0.92f * progress.value)
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val cur = points[i]
                val midX = (prev.x + cur.x) / 2
                cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
            }
        }
        val area = Path().apply {
            addPath(path)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.28f), line.copy(alpha = 0f))))
        drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(line, radius = 4.dp.toPx(), center = points.last())
    }
}

@Composable
private fun TopPostRow(rank: Int, post: TopPostDto, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .clickable(onClick = onClick)
            .padding(vertical = ZolieSpacing.sm)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(ZolieRadius.sm)).background(colors.brandPrimaryContainer)
        ) { Text("$rank", style = MaterialTheme.typography.labelLarge, color = colors.brandOnPrimaryContainer) }
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                post.caption?.trim()?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.insights_post_untitled),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(
                    R.string.insights_post_meta,
                    pluralStringResource(R.plurals.insights_reactions, post.likeCount, post.likeCount),
                    pluralStringResource(R.plurals.insights_comments, post.commentCount, post.commentCount)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(NumberFormat.getIntegerInstance().format(post.reach), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(stringResource(R.string.insights_reached_short), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
        }
    }
}

@Composable
private fun InsightsSkeleton() {
    val colors = ZolieTheme.colors
    Column(Modifier.padding(ZolieSpacing.lg), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            repeat(3) { Box(Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(ZolieRadius.lg)).background(colors.surfaceContainer)) }
        }
        Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(ZolieRadius.xl)).background(colors.surfaceContainer))
        Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(ZolieRadius.xl)).background(colors.surfaceContainer))
    }
}

private fun shortDate(iso: String): String = runCatching {
    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso.take(10)) ?: return iso
    SimpleDateFormat("d MMM", Locale.getDefault()).format(parsed)
}.getOrDefault(iso)
