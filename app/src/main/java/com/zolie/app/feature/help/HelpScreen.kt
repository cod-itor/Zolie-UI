package com.zolie.app.feature.help

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.HelpApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.dto.HelpArticleDto
import com.zolie.app.core.network.dto.HelpTopicValues
import com.zolie.app.core.network.dto.ReportDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class HelpViewModel(
    private val api: HelpApi,
    private val reportsApi: ReportsApi,
    private val json: Json,
    signedIn: Boolean
) : ViewModel() {
    var topic by mutableStateOf<String?>(null)
        private set
    var articles by mutableStateOf<UiState<List<HelpArticleDto>>>(UiState.Loading)
        private set
    var reports by mutableStateOf<List<ReportDto>>(emptyList())
        private set

    init {
        load()
        if (signedIn) {
            viewModelScope.launch {
                val result = safeApiCall(json) { reportsApi.listMine(limit = REPORTS_SHOWN) }
                if (result is ApiResult.Success) reports = result.data.items
            }
        }
    }

    fun selectTopic(next: String?) {
        if (next == topic) return
        topic = next
        load()
    }

    fun load() {
        articles = UiState.Loading
        val requested = topic
        viewModelScope.launch {
            val result = safeApiCall(json) { api.articles(requested) }
            if (requested != topic) return@launch
            articles = when (result) {
                is ApiResult.Success -> {
                    val list = if (requested == null) result.data.sortedByDescending { it.popular } else result.data
                    if (list.isEmpty()) UiState.Empty else UiState.Content(list)
                }
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    private companion object {
        const val REPORTS_SHOWN = 5
    }
}

object HelpRules {
    fun title(article: HelpArticleDto, khmer: Boolean): String =
        (if (khmer) article.titleKm else article.titleEn).ifBlank { article.titleEn.ifBlank { article.titleKm } }

    fun body(article: HelpArticleDto, khmer: Boolean): String =
        (if (khmer) article.bodyKm else article.bodyEn).ifBlank { article.bodyEn.ifBlank { article.bodyKm } }

    fun search(list: List<HelpArticleDto>, query: String): List<HelpArticleDto> {
        val q = query.trim()
        if (q.isEmpty()) return list
        return list.filter { article ->
            listOf(article.titleEn, article.titleKm, article.bodyEn, article.bodyKm).any { it.contains(q, ignoreCase = true) }
        }
    }
}

const val SUPPORT_EMAIL = "rectordita@gmail.com"

private val TOPICS = listOf(
    null to R.string.help_topic_popular,
    HelpTopicValues.ACCOUNT to R.string.help_topic_account,
    HelpTopicValues.PRIVACY to R.string.help_topic_privacy,
    HelpTopicValues.DATING_SAFETY to R.string.help_topic_dating,
    HelpTopicValues.REPORTING to R.string.help_topic_reporting
)

@Composable
fun HelpScreen(
    container: AppContainer,
    signedIn: Boolean,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val khmer = LocaleController.current() == AppLocale.KHMER
    val vm = viewModel { HelpViewModel(container.helpApi, container.reportsApi, container.json, signedIn) }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<Int?>(null) }
    val open = (vm.articles as? UiState.Content)?.data?.firstOrNull { it.id == openId }

    BackHandler(enabled = open != null) { openId = null }

    fun reportProblem() {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL")).apply {
            putExtra(Intent.EXTRA_SUBJECT, resources.getString(R.string.help_report_subject))
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            onShowMessage(resources.getString(R.string.help_no_mail_app, SUPPORT_EMAIL))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
    ) {
        ZolieTopBar(
            title = stringResource(R.string.help_title),
            onBack = { if (open != null) openId = null else onBack() }
        )
        AnimatedContent(
            targetState = open,
            contentKey = { it?.id },
            transitionSpec = { fadeIn(tween(ZolieMotion.STANDARD_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS)) },
            label = "help"
        ) { article ->
            if (article != null) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(ZolieSpacing.lg)
                ) {
                    Text(HelpRules.title(article, khmer), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(ZolieSpacing.md))
                    Text(HelpRules.body(article, khmer), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ZolieSpacing.xxxl)) {
                    item(key = "search") {
                        ZolieTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(R.string.help_search_hint),
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.iconInactive) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg)
                        )
                    }
                    item(key = "topics") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                        ) {
                            items(TOPICS, key = { it.first ?: "all" }) { (id, label) ->
                                val active = vm.topic == id
                                Surface(shape = CircleShape, color = if (active) colors.brandPrimary else colors.surfaceContainer, onClick = { vm.selectTopic(id) }) {
                                    Text(
                                        stringResource(label),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) colors.brandOnPrimary else colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                                    )
                                }
                            }
                        }
                    }
                    item(key = "articles") {
                        ZolieStateContent(
                            state = vm.articles,
                            onRetry = vm::load,
                            empty = EmptySpec(
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                title = stringResource(R.string.help_empty_title),
                                subtitle = stringResource(R.string.help_empty_body)
                            ),
                            loading = {
                                Column(Modifier.padding(ZolieSpacing.lg), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                                    repeat(4) {
                                        Spacer(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(ZolieRadius.md)).background(colors.surfaceContainer))
                                    }
                                }
                            }
                        ) { list ->
                            val found = HelpRules.search(list, query)
                            Column(Modifier.padding(horizontal = ZolieSpacing.lg)) {
                                if (found.isEmpty()) {
                                    Text(
                                        stringResource(R.string.help_search_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(vertical = ZolieSpacing.lg)
                                    )
                                }
                                found.forEach { article ->
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(ZolieRadius.md))
                                            .clickable { openId = article.id }
                                            .padding(vertical = ZolieSpacing.md)
                                    ) {
                                        Text(HelpRules.title(article, khmer), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                        Text(
                                            HelpRules.body(article, khmer),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "get-help") {
                        Column(Modifier.padding(ZolieSpacing.lg)) {
                            Text(stringResource(R.string.help_get_help), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                            Spacer(Modifier.height(ZolieSpacing.sm))
                            HelpAction(Icons.Outlined.MailOutline, stringResource(R.string.help_report_problem), stringResource(R.string.help_report_problem_body), ::reportProblem)
                            HelpAction(Icons.Outlined.Lock, stringResource(R.string.help_privacy), stringResource(R.string.help_privacy_body), onOpenPrivacy)
                        }
                    }
                    if (vm.reports.isNotEmpty()) {
                        item(key = "reports-title") {
                            Text(
                                stringResource(R.string.help_your_reports),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
                            )
                        }
                        items(vm.reports, key = { it.id }) { report ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                            ) {
                                Icon(Icons.Outlined.Flag, contentDescription = null, tint = colors.iconDefault)
                                Spacer(Modifier.width(ZolieSpacing.md))
                                Text(reportTarget(report.targetType), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                Text(reportStatus(report.status), style = MaterialTheme.typography.labelMedium, color = colors.brandPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpAction(icon: ImageVector, title: String, body: String, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .clickable(onClick = onClick)
            .padding(vertical = ZolieSpacing.md)
    ) {
        Icon(icon, contentDescription = null, tint = colors.brandPrimary)
        Spacer(Modifier.width(ZolieSpacing.lg))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}

@Composable
private fun reportTarget(type: String): String = stringResource(
    when (type) {
        "user" -> R.string.help_report_target_user
        "post" -> R.string.help_report_target_post
        "reel" -> R.string.help_report_target_reel
        "comment" -> R.string.help_report_target_comment
        "story" -> R.string.help_report_target_story
        "message" -> R.string.help_report_target_message
        else -> R.string.help_report_target_other
    }
)

@Composable
private fun reportStatus(status: String): String = stringResource(
    when (status) {
        "reviewing" -> R.string.help_report_reviewing
        "resolved" -> R.string.help_report_resolved
        "dismissed" -> R.string.help_report_dismissed
        else -> R.string.help_report_open
    }
)
