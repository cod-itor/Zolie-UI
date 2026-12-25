package com.zolie.app.feature.clips

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VideoLibrary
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.SoundDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.people.LoadMoreEffect
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.emptySpec
import com.zolie.app.feature.people.fullWidthItem
import com.zolie.app.feature.people.mediaGrid
import com.zolie.app.feature.people.toTile
import kotlinx.coroutines.launch

class SoundViewModel(private val id: String, private val repository: ClipsRepository) : PeopleViewModel() {
    var sound by mutableStateOf<UiState<SoundDto>>(UiState.Loading)
        private set
    val clips = CursorPager<ReelDto, String>(viewModelScope, { it.id }) { repository.soundClips(id, it) }

    init {
        load()
    }

    fun load() {
        sound = UiState.Loading
        clips.refresh()
        viewModelScope.launch {
            sound = when (val result = repository.sound(id)) {
                is ApiResult.Success -> UiState.Content(result.data)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }
}

@Composable
fun SoundScreen(id: String, container: AppContainer, onBack: () -> Unit) {
    val host = LocalPeopleHost.current
    val colors = ZolieTheme.colors
    val viewModel = viewModel { SoundViewModel(id, container.clipsRepository()) }
    PagerErrorEffect(viewModel.clips)
    val empty = emptySpec(ZolieIcons.VideoLibrary, R.string.people_sound_empty_title, R.string.people_sound_empty_body)

    PeopleScaffold(title = stringResource(R.string.people_sound_title), onBack = onBack) {
        ZolieStateContent(viewModel.sound, onRetry = viewModel::load, loading = { UserRowsSkeleton() }) { sound ->
            val gridState = rememberLazyGridState()
            LoadMoreEffect(gridState, viewModel.clips)
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                fullWidthItem("sound") {
                    Column(Modifier.padding(ZolieSpacing.lg)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(72.dp).clip(RoundedCornerShape(ZolieRadius.lg)).background(colors.brandPrimaryContainer),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Outlined.MusicNote, null, tint = colors.brandPrimary, modifier = Modifier.size(32.dp)) }
                            Spacer(Modifier.width(ZolieSpacing.lg))
                            Column {
                                Text(sound.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                                sound.artistName?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                                }
                                Text(
                                    pluralStringResource(R.plurals.people_sound_uses, sound.useCount, sound.useCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textTertiary
                                )
                            }
                        }
                        Spacer(Modifier.height(ZolieSpacing.lg))
                        ZolieButton(
                            stringResource(R.string.people_sound_use),
                            onClick = { host.openClipUpload(sound.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                mediaGrid(viewModel.clips, tall = true, empty = empty, toTile = { it.toTile() }, isHidden = host::isDeleted)
            }
        }
    }
}
