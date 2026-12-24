package com.zolie.app.feature.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    ModalBottomSheet(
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
