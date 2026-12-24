package com.zolie.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.HashtagsApi
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.ui.pressScale
import com.zolie.app.feature.people.FollowButton
import com.zolie.app.feature.people.LocalPeopleHost
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

enum class HomeModule { PEOPLE, TAGS, CLIPS }

class HomeDiscoverViewModel(
    private val exploreApi: ExploreApi,
    private val hashtagsApi: HashtagsApi,
    private val reelsApi: ReelsApi,
    private val json: Json,
    private val signedIn: Boolean
) : ViewModel() {
    var people by mutableStateOf<List<SuggestionItemDto>>(emptyList())
        private set
    var tags by mutableStateOf<List<HashtagDto>>(emptyList())
        private set
    var clips by mutableStateOf<List<ReelDto>>(emptyList())
        private set

    init {
        load()
    }

    fun load() {
        if (signedIn) {
            viewModelScope.launch {
                val result = safeApiCall(json) { exploreApi.suggestedUsers(limit = PEOPLE_LIMIT) }
                if (result is ApiResult.Success) people = result.data.items.filter { it.user.isMe != true }
            }
        }
        viewModelScope.launch {
            val result = safeApiCall(json) { hashtagsApi.trending() }
            if (result is ApiResult.Success) tags = result.data.filter { it.tag.isNotBlank() }.take(TAGS_LIMIT)
        }
        viewModelScope.launch {
            val result = safeApiCall(json) { reelsApi.feed(limit = CLIPS_LIMIT) }
            if (result is ApiResult.Success) clips = result.data.items.filter { !it.thumbnailUrl.isNullOrBlank() || !it.videoUrl.isNullOrBlank() }
        }
    }

    fun available(): List<HomeModule> = HomeModuleRules.available(people.isNotEmpty(), tags.isNotEmpty(), clips.isNotEmpty())

    companion object {
        const val PEOPLE_LIMIT = 10
        const val TAGS_LIMIT = 10
        const val CLIPS_LIMIT = 8
    }
}

object HomeModuleRules {
    const val FIRST_SLOT = 1
    const val SLOT_GAP = 3

    fun available(people: Boolean, tags: Boolean, clips: Boolean): List<HomeModule> = buildList {
        if (people) add(HomeModule.PEOPLE)
        if (clips) add(HomeModule.CLIPS)
        if (tags) add(HomeModule.TAGS)
    }

    /** Which module (if any) goes after the post at [index]; leftovers are placed after the last post. */
    fun placement(postCount: Int, modules: List<HomeModule>): Map<Int, List<HomeModule>> {
        if (modules.isEmpty()) return emptyMap()
        val result = linkedMapOf<Int, MutableList<HomeModule>>()
        modules.forEachIndexed { i, module ->
            val slot = FIRST_SLOT + i * SLOT_GAP
            val at = if (postCount == 0) -1 else minOf(slot, postCount - 1)
            result.getOrPut(at) { mutableListOf() } += module
        }
        return result
    }
}

@Composable
fun HomeModuleView(module: HomeModule, vm: HomeDiscoverViewModel, onSeeAllPeople: () -> Unit) {
    when (module) {
        HomeModule.PEOPLE -> SuggestedPeopleModule(vm.people, onSeeAllPeople)
        HomeModule.TAGS -> TrendingTagsModule(vm.tags)
        HomeModule.CLIPS -> ClipsPreviewModule(vm.clips)
    }
}

@Composable
private fun ModuleHeader(icon: ImageVector, title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    val colors = ZolieTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(28.dp).clip(CircleShape).background(colors.brandPrimaryContainer)
        ) { Icon(icon, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(16.dp)) }
        Spacer(Modifier.width(ZolieSpacing.sm))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (action != null && onAction != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelLarge,
                color = colors.brandPrimary,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onAction).padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.xs)
            )
        }
    }
}

@Composable
private fun SuggestedPeopleModule(people: List<SuggestionItemDto>, onSeeAll: () -> Unit) {
    val colors = ZolieTheme.colors
    val host = LocalPeopleHost.current
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        ModuleHeader(Icons.Outlined.PersonAddAlt, stringResource(R.string.home_module_people), stringResource(R.string.home_moments_see_all), onSeeAll)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
            items(people, key = { it.user.id }) { item ->
                val source = remember { MutableInteractionSource() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(150.dp)
                        .pressScale(source)
                        .clip(RoundedCornerShape(ZolieRadius.xl))
                        .background(
                            Brush.verticalGradient(listOf(colors.brandPrimaryContainer.copy(alpha = 0.7f), colors.surfaceDefault))
                        )
                        .clickable(interactionSource = source, indication = LocalIndication.current) { host.openProfile(item.user.username) }
                        .padding(ZolieSpacing.md)
                ) {
                    UserAvatarCircle(avatarUrl = item.user.avatarUrl, displayName = item.user.displayName, size = 72.dp)
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    Text(
                        item.user.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        item.reasonLabel?.takeIf { it.isNotBlank() } ?: "@${item.user.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    FollowButton(item.user)
                }
            }
        }
    }
}

@Composable
private fun TrendingTagsModule(tags: List<HashtagDto>) {
    val colors = ZolieTheme.colors
    val host = LocalPeopleHost.current
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        ModuleHeader(Icons.Outlined.Tag, stringResource(R.string.home_module_tags))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            items(tags, key = { it.tag }) { tag ->
                val source = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .pressScale(source)
                        .clip(RoundedCornerShape(ZolieRadius.lg))
                        .background(Brush.linearGradient(listOf(colors.brandPrimary, colors.brandAccent)))
                        .clickable(interactionSource = source, indication = LocalIndication.current) { host.openHashtag(tag.tag) }
                        .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md)
                ) {
                    Text("#${tag.tag}", style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
                    if (tag.postCount > 0) {
                        Text(
                            pluralStringResource(R.plurals.home_tag_posts, tag.postCount.toInt(), tag.postCount.toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipsPreviewModule(clips: List<ReelDto>) {
    val colors = ZolieTheme.colors
    val host = LocalPeopleHost.current
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        ModuleHeader(Icons.Rounded.PlayArrow, stringResource(R.string.home_module_clips))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm), contentPadding = PaddingValues(end = ZolieSpacing.sm)) {
            items(clips, key = { it.id }) { clip ->
                val source = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .aspectRatio(9f / 16f)
                        .pressScale(source)
                        .clip(RoundedCornerShape(ZolieRadius.lg))
                        .background(colors.surfaceContainer)
                        .clickable(interactionSource = source, indication = LocalIndication.current) { host.openClip(clip.id) }
                ) {
                    AsyncImage(
                        model = clip.thumbnailUrl,
                        contentDescription = clip.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
                    )
                    Text(
                        clip.author.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(ZolieSpacing.sm)
                    )
                }
            }
        }
    }
}

@Composable
fun CaughtUpCard(onDiscover: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(Brush.verticalGradient(listOf(colors.brandPrimaryContainer, colors.surfaceDefault)))
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
            .padding(ZolieSpacing.xl)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(56.dp).clip(CircleShape).background(colors.surfaceDefault)
        ) { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.brandPrimary) }
        Spacer(Modifier.height(ZolieSpacing.md))
        Text(stringResource(R.string.home_caught_up_title), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(
            stringResource(R.string.home_caught_up_body),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(ZolieSpacing.md))
        ZolieButton(
            text = stringResource(R.string.home_caught_up_action),
            onClick = onDiscover,
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Small
        )
    }
}
