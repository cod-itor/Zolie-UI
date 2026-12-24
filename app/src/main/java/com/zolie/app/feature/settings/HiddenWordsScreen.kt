package com.zolie.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.HiddenWordsDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.UserRowsSkeleton
import kotlinx.coroutines.launch

const val HIDDEN_WORDS_MAX = 100
const val HIDDEN_WORD_LENGTH = 50

/** Adds words split by commas or new lines, without repeats, up to the server's limits. */
fun addHiddenWords(current: List<String>, input: String): List<String> {
    val typed = input.split(',', '\n').map { it.trim().take(HIDDEN_WORD_LENGTH) }.filter { it.isNotEmpty() }
    return (current + typed).distinctBy { it.lowercase() }.take(HIDDEN_WORDS_MAX)
}

class HiddenWordsViewModel(private val repository: SafetyRepository) : PeopleViewModel() {
    var state by mutableStateOf<UiState<HiddenWordsDto>>(UiState.Loading)
        private set
    var isSaving by mutableStateOf(false)
        private set
    var draft by mutableStateOf("")

    init {
        load()
    }

    fun load() {
        state = UiState.Loading
        viewModelScope.launch {
            state = when (val result = repository.hiddenWords()) {
                is ApiResult.Success -> UiState.Content(result.data)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun add() {
        val current = state.dataOrNull() ?: return
        if (draft.isBlank() || isSaving) return
        val typed = draft
        save(current.copy(words = addHiddenWords(current.words, typed))) { draft = typed }
        draft = ""
    }

    fun remove(word: String) {
        val current = state.dataOrNull() ?: return
        save(current.copy(words = current.words - word))
    }

    fun setHideOffensive(on: Boolean) {
        val current = state.dataOrNull() ?: return
        save(current.copy(hideOffensive = on))
    }

    private fun save(next: HiddenWordsDto, onFailed: () -> Unit = {}) {
        val before = state.dataOrNull() ?: return
        if (isSaving || next == before) return
        isSaving = true
        state = UiState.Content(next)
        viewModelScope.launch {
            when (val result = repository.saveHiddenWords(next)) {
                is ApiResult.Success -> state = UiState.Content(result.data)
                is ApiResult.Failure -> {
                    state = UiState.Content(before)
                    onFailed()
                    showError(result.error)
                }
            }
            isSaving = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HiddenWordsScreen(container: AppContainer, onBack: () -> Unit) {
    val colors = ZolieTheme.colors
    val viewModel = viewModel { HiddenWordsViewModel(container.safetyRepository()) }
    MessageEffect(viewModel)
    PeopleScaffold(title = stringResource(R.string.people_hidden_words), onBack = onBack) {
        ZolieStateContent(viewModel.state, onRetry = viewModel::load, loading = { UserRowsSkeleton(count = 3) }) { hidden ->
            Column(
                modifier = Modifier.imePadding().verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
            ) {
                Text(
                    stringResource(R.string.people_hidden_words_body),
                    style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary
                )
                SettingsCardGroup {
                    SettingsToggleRow(
                        icon = Icons.Outlined.Shield,
                        title = stringResource(R.string.people_hide_offensive),
                        subtitle = stringResource(R.string.people_hide_offensive_sub),
                        checked = hidden.hideOffensive,
                        enabled = !viewModel.isSaving,
                        onCheckedChange = viewModel::setHideOffensive
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ZolieTextField(
                        value = viewModel.draft,
                        onValueChange = { viewModel.draft = it },
                        placeholder = stringResource(R.string.people_hidden_words_hint),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { viewModel.add() }),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(ZolieSpacing.sm))
                    ZolieButton(
                        stringResource(R.string.people_add), viewModel::add, size = ZolieButtonSize.Small,
                        enabled = viewModel.draft.isNotBlank() && !viewModel.isSaving && hidden.words.size < HIDDEN_WORDS_MAX
                    )
                }
                Text(
                    stringResource(R.string.people_hidden_words_count, hidden.words.size, HIDDEN_WORDS_MAX),
                    style = MaterialTheme.typography.bodySmall, color = colors.textTertiary
                )
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    hidden.words.forEach { word ->
                        Row(
                            modifier = Modifier
                                .padding(vertical = 2.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainer)
                                .clickable(enabled = !viewModel.isSaving) { viewModel.remove(word) }
                                .heightIn(min = 44.dp)
                                .padding(horizontal = ZolieSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(word, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            Spacer(Modifier.width(ZolieSpacing.sm))
                            Icon(
                                ZolieIcons.Close, stringResource(R.string.people_a11y_remove_word, word),
                                tint = colors.textTertiary, modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
