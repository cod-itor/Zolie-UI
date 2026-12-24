package com.zolie.app.feature.people

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.realtime.RealtimeEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/** Follow state for the whole signed-in (or guest) session. Lives as long as the main shell. */
class PeopleSessionViewModel(
    repository: PeopleRepository,
    sessionManager: SessionManager,
    events: Flow<RealtimeEvent>
) : ViewModel() {
    val follows = FollowStore(viewModelScope, repository) { delta ->
        (sessionManager.state.value as? SessionState.Authenticated)?.me?.let { me ->
            sessionManager.updateCachedMe(me.copy(followingCount = (me.followingCount + delta).coerceAtLeast(0)))
        }
    }

    /** Posts and clips deleted in this session, hidden from every grid at once. */
    val deletedIds = mutableStateMapOf<String, Boolean>()

    init {
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.Notification>().collect { event ->
                val actor = event.notification.actor ?: return@collect
                if (event.notification.type == NotificationTypeValues.FOLLOW_ACCEPTED) {
                    follows.absorb(actor.id, FollowStatusValues.FOLLOWING)
                }
            }
        }
    }
}

/**
 * Opens this area's screens from anywhere: `LocalPeopleHost.current.openProfile(username)`.
 * Everything opens on top of the main shell with its own back stack.
 */
@Stable
class PeopleHost(
    val navController: NavHostController,
    private val session: PeopleSessionViewModel
) {
    val follows: FollowStore get() = session.follows

    var me by mutableStateOf<MeDto?>(null)
        internal set
    internal var requireAuthAction: () -> Unit = {}
    internal var showMessageAction: (String) -> Unit = {}

    /** Set by the areas that own these screens; a null action hides its button. */
    var openPlaceAction by mutableStateOf<((PlaceDto) -> Unit)?>(null)
    var openPostAction by mutableStateOf<((String) -> Unit)?>(null)
    var openHomeAction by mutableStateOf<(() -> Unit)?>(null)
    var openChatAction by mutableStateOf<((ProfileDto) -> Unit)?>(null)
    var highlightsContent by mutableStateOf<(@Composable (userId: String, isMe: Boolean) -> Unit)?>(null)

    val isGuest: Boolean get() = me == null

    fun requireAuth() = requireAuthAction()
    fun showMessage(message: String) = showMessageAction(message)

    /** Runs [block] for signed-in people and shows the join prompt to guests. */
    fun ifSignedIn(block: () -> Unit) {
        if (isGuest) requireAuth() else block()
    }

    fun isDeleted(id: String): Boolean = id in session.deletedIds
    fun markDeleted(id: String) {
        session.deletedIds[id] = true
    }

    fun openProfile(username: String) = open(PeopleRoutes.profile(username))
    fun openFollows(userId: String, username: String, following: Boolean) =
        ifSignedIn { open(PeopleRoutes.follows(userId, username, following)) }
    fun openFollowRequests() = open(PeopleRoutes.REQUESTS)
    fun openSuggested() = ifSignedIn { open(PeopleRoutes.SUGGESTED) }
    fun openPost(id: String) = openPostAction?.invoke(id) ?: open(PeopleRoutes.post(id))
    fun openClip(id: String, commentId: String? = null) = open(PeopleRoutes.clip(id, commentId))
    fun openSound(id: String) = ifSignedIn { open(PeopleRoutes.sound(id)) }
    fun openClipUpload(soundId: String? = null) = ifSignedIn { open(PeopleRoutes.upload(soundId)) }
    fun openHashtag(tag: String) = open(PeopleRoutes.hashtag(tag))
    fun openCollection(id: String, name: String) = open(PeopleRoutes.collection(id, name))
    fun openSetting(route: String) = ifSignedIn { open(route) }
    fun openTodaySettings() = open(PeopleRoutes.TODAY)

    fun back() {
        if (navController.currentDestination?.route != PeopleRoutes.ROOT) navController.popBackStack()
    }

    fun closeAll() {
        navController.popBackStack(PeopleRoutes.ROOT, inclusive = false)
    }

    private fun open(route: String) {
        navController.navigate(route) { launchSingleTop = true }
    }
}

val LocalPeopleHost = staticCompositionLocalOf<PeopleHost> { error("PeopleHost is only available inside the main shell.") }

@Composable
fun ProvidePeopleHost(container: AppContainer, me: MeDto?, content: @Composable () -> Unit) {
    val navController = rememberNavController()
    val session = viewModel {
        PeopleSessionViewModel(container.peopleRepository(), container.sessionManager, container.realtime.events)
    }
    val host = remember(navController, session) { PeopleHost(navController, session).also { it.me = me } }
    SideEffect { host.me = me }
    CompositionLocalProvider(LocalPeopleHost provides host, content = content)
}

/** True while one of this area's screens covers the main shell. */
@Composable
fun PeopleHost.isCoveringShell(): Boolean {
    val entry by navController.currentBackStackEntryAsState()
    return entry != null && entry?.destination?.route != PeopleRoutes.ROOT
}

fun AppContainer.peopleRepository() = PeopleRepository(profilesApi, exploreApi, reportsApi, json)
fun AppContainer.profileContentRepository() = ProfileContentRepository(postsApi, reelsApi, collectionsApi, json)

fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(send, null))
}

/** Opens a web link; returns false when no app can handle it. */
fun Context.openWebLink(raw: String): Boolean {
    val trimmed = raw.trim()
    val hasScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
    return try {
        startActivity(Intent(Intent.ACTION_VIEW, (if (hasScheme) trimmed else "https://$trimmed").toUri()))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
