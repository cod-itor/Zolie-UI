package com.zolie.app.feature.people

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.SuggestionGroupDto
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.feature.auth.OnboardingStepBar
import kotlinx.coroutines.launch

/** Drops people already shown in an earlier group, then groups with nobody left. */
fun uniqueGroups(groups: List<SuggestionGroupDto>): List<SuggestionGroupDto> {
    val seen = mutableSetOf<String>()
    return groups.map { group -> group.copy(items = group.items.filter { seen.add(it.user.id) }) }.filter { it.items.isNotEmpty() }
}

class OnboardingPeopleViewModel(private val repository: PeopleRepository) : ViewModel() {
    var groups by mutableStateOf<List<SuggestionGroupDto>?>(null)
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set
    var isFollowing by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set

    /** Set when the step is over, with the number of people now followed. */
    var finishedWith by mutableStateOf<Int?>(null)
        private set

    init {
        viewModelScope.launch {
            // This step is optional: with nobody to suggest, or no answer, sign-up simply goes on.
            val found = (repository.onboardingSuggestions() as? ApiResult.Success)?.let { uniqueGroups(it.data.groups) }.orEmpty()
            if (found.isEmpty()) finishedWith = 0 else groups = found
        }
    }

    fun toggle(id: String) {
        error = null
        selected = if (id in selected) selected - id else selected + id
    }

    val allIds: Set<String> get() = groups.orEmpty().flatMap { it.items }.mapTo(mutableSetOf()) { it.user.id }

    fun toggleAll() {
        selected = if (selected.size == allIds.size) emptySet() else allIds
    }

    fun skip() {
        if (!isFollowing) finishedWith = 0
    }

    fun follow() {
        if (isFollowing || selected.isEmpty()) return
        isFollowing = true
        error = null
        viewModelScope.launch {
            when (val result = repository.followMany(selected.toList())) {
                is ApiResult.Success -> finishedWith = result.data.following
                is ApiResult.Failure -> error = result.error
            }
            isFollowing = false
        }
    }
}

/** The last sign-up step: people to follow, picked by the interests just chosen. */
@Composable
fun OnboardingPeopleStep(repository: PeopleRepository, onDone: (followed: Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val khmer = isKhmerLocale()
    val viewModel = viewModel { OnboardingPeopleViewModel(repository) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(viewModel.finishedWith) { viewModel.finishedWith?.let { done(it) } }

    Column(modifier.fillMaxSize().background(colors.surfaceBackground).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = ZolieSpacing.xxl)) {
            Spacer(Modifier.height(ZolieSpacing.xs))
            TextButton(onClick = viewModel::skip, enabled = !viewModel.isFollowing, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.action_skip), color = colors.textSecondary)
            }
            OnboardingStepBar(currentStep = 3, totalSteps = 3)
            Spacer(Modifier.height(ZolieSpacing.xl))
            Text(
                stringResource(R.string.people_onboarding_title), style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary
            )
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(
                stringResource(R.string.people_onboarding_body), style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary
            )
            Spacer(Modifier.height(ZolieSpacing.sm))
        }
        val groups = viewModel.groups
        if (groups == null) {
            UserRowsSkeleton(Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f)) {
                item(key = "all") {
                    TextButton(onClick = viewModel::toggleAll, modifier = Modifier.padding(horizontal = ZolieSpacing.md)) {
                        val all = viewModel.selected.size == viewModel.allIds.size
                        Text(
                            stringResource(if (all) R.string.people_select_none else R.string.people_select_all), color = colors.textLink
                        )
                    }
                }
                groups.forEachIndexed { index, group ->
                    val title = (if (khmer) group.titleKm ?: group.interest?.nameKm else null) ?: group.title ?: group.interest?.nameEn
                    if (title != null) {
                        item(key = "title-$index") {
                            Text(
                                title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.sm)
                            )
                        }
                    }
                    items(group.items, key = { it.user.id }) { item ->
                        PickRow(item, checked = item.user.id in viewModel.selected) { viewModel.toggle(item.user.id) }
                    }
                }
            }
        }
        HorizontalDivider(color = colors.borderSubtle)
        Column(Modifier.padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg)) {
            viewModel.error?.let {
                Text(
                    it.resolveMessage(context), style = MaterialTheme.typography.bodyMedium, color = colors.statusError,
                    modifier = Modifier.padding(bottom = ZolieSpacing.sm)
                )
            }
            ZolieButton(
                pluralStringResource(R.plurals.people_onboarding_follow, viewModel.selected.size, viewModel.selected.size),
                onClick = viewModel::follow,
                enabled = viewModel.selected.isNotEmpty(),
                loading = viewModel.isFollowing,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PickRow(item: SuggestionItemDto, checked: Boolean, onToggle: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 68.dp)
            .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatarCircle(item.user.avatarUrl, item.user.displayName, size = 48.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)) {
                Text(
                    item.user.displayName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (item.user.verified) VerifiedBadge(size = 14.dp)
            }
            Text(suggestionReason(item), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
        }
        Checkbox(checked = checked, onCheckedChange = null)
    }
}
