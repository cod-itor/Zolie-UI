package com.zolie.app.feature.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.events.EventsRepository
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.places.PlacesRepository
import com.zolie.app.feature.stories.StoriesRepository

/** What every screen of this area needs: data, navigation and who is signed in. */
@Stable
class FeedEnv(
    val container: AppContainer,
    val me: MeDto?,
    val navigator: FeedNavigator,
    val snackbar: SnackbarHostState,
    val onRequireAuth: () -> Unit,
    private val onOpenOwnProfile: () -> Unit,
    private val onOpenProfile: ((UserSummaryDto) -> Unit)? = null
) {
    val isGuest: Boolean get() = me == null
    val feed: FeedRepository get() = container.feedRepository
    val stories = StoriesRepository(container.storiesApi, container.json)
    val events = EventsRepository(container.eventsApi, container.json)
    val places = PlacesRepository(container.placesApi, container.json)
    val realtime: FeedRealtime = if (me == null) FeedRealtime.None else ClientFeedRealtime(container.realtime)

    /** Runs [action] for members; guests get the sign-in prompt. */
    fun member(action: () -> Unit) {
        if (me == null) onRequireAuth() else action()
    }

    fun open(route: FeedRoute) {
        if (route.needsAccount && me == null) onRequireAuth() else navigator.open(route)
    }

    fun profileClick(user: UserSummaryDto): (() -> Unit)? = when {
        me != null && user.id == me.id -> onOpenOwnProfile
        onOpenProfile != null -> ({ onOpenProfile.invoke(user) })
        else -> null
    }
}

/** Bottom sheet that also shows messages, which would otherwise be hidden behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedSheet(snackbar: SnackbarHostState?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ZolieTheme.colors.surfaceDefault
    ) {
        Box {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding(), content = content)
            if (snackbar != null) {
                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(ZolieSpacing.lg)
                )
            }
        }
    }
}

val LocalFeedLinks = staticCompositionLocalOf<((isTag: Boolean, name: String) -> Unit)?> { null }

private val FEED_LINKS = Regex("""(?<![\p{L}\p{N}_])([#@])([\p{L}\p{M}\p{N}_](?:[\p{L}\p{M}\p{N}_.]*[\p{L}\p{M}\p{N}_])?)""")

@Composable
fun linkedText(text: String): AnnotatedString {
    val onLink = LocalFeedLinks.current
    val linkColor = ZolieTheme.colors.textLink
    return remember(text, onLink, linkColor) {
        if (onLink == null) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                var index = 0
                FEED_LINKS.findAll(text).forEach { match ->
                    append(text, index, match.range.first)
                    val isTag = match.groupValues[1] == "#"
                    val name = match.groupValues[2]
                    val style = TextLinkStyles(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold))
                    withLink(LinkAnnotation.Clickable(match.value, style) { onLink(isTag, name) }) { append(match.value) }
                    index = match.range.last + 1
                }
                append(text, index, text.length)
            }
        }
    }
}
