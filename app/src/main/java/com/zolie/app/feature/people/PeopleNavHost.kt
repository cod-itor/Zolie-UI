package com.zolie.app.feature.people

import com.zolie.app.feature.bubbles.ChatBubblesSettingsScreen
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.di.AppContainer
import com.zolie.app.feature.clips.ClipUploadScreen
import com.zolie.app.feature.clips.ClipsScreen
import com.zolie.app.feature.clips.SoundScreen
import com.zolie.app.feature.explore.HashtagScreen
import com.zolie.app.feature.settings.DataExportScreen
import com.zolie.app.feature.settings.DeactivateScreen
import com.zolie.app.feature.settings.HiddenWordsScreen
import com.zolie.app.feature.settings.LoginActivityScreen
import com.zolie.app.feature.settings.NotificationPreferencesScreen
import com.zolie.app.feature.settings.PeopleListKind
import com.zolie.app.feature.settings.PeopleListScreen
import com.zolie.app.feature.today.TodaySettingsScreen

object PeopleRoutes {
    const val ROOT = "people/root"
    const val REQUESTS = "people/requests"
    const val SUGGESTED = "people/suggested"
    const val CLOSE_FRIENDS = "people/settings/close-friends"
    const val BLOCKED = "people/settings/blocked"
    const val MUTED = "people/settings/muted"
    const val RESTRICTED = "people/settings/restricted"
    const val HIDDEN_WORDS = "people/settings/hidden-words"
    const val LOGIN_ACTIVITY = "people/settings/login-activity"
    const val DATA_EXPORT = "people/settings/data-export"
    const val DEACTIVATE = "people/settings/deactivate"
    const val NOTIFICATIONS = "people/settings/notifications"
    const val CHAT_BUBBLES = "people/settings/chat-bubbles"
    const val TODAY = "people/settings/cambodia-today"

    fun profile(username: String) = "people/profile/${Uri.encode(username)}"
    fun follows(userId: String, username: String, following: Boolean) =
        "people/follows/${Uri.encode(userId)}/${Uri.encode(username)}/$following"
    fun post(id: String) = "people/post/${Uri.encode(id)}"
    fun clip(id: String, commentId: String? = null) =
        "people/clip/${Uri.encode(id)}" + (commentId?.let { "?comment=${Uri.encode(it)}" } ?: "")
    fun sound(id: String) = "people/sound/${Uri.encode(id)}"
    fun upload(soundId: String?) = if (soundId == null) "people/upload" else "people/upload?sound=${Uri.encode(soundId)}"
    fun hashtag(tag: String) = "people/tag/${Uri.encode(tag.removePrefix("#"))}"
    fun collection(id: String, name: String) = "people/collection/${Uri.encode(id)}?name=${Uri.encode(name)}"
}

private fun NavBackStackEntry.arg(name: String): String = arguments?.getString(name).orEmpty()

/** This area's screens, drawn on top of the main shell. The root destination is empty and lets touches through. */
@Composable
fun PeopleNavHost(
    container: AppContainer,
    snackbarHostState: SnackbarHostState,
    onRequireAuth: () -> Unit,
    onShowMessage: (String) -> Unit,
    onEditProfile: () -> Unit,
    onLogOut: (rememberLogin: Boolean) -> Unit,
    onLogOutToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val host = LocalPeopleHost.current
    SideEffect {
        host.requireAuthAction = onRequireAuth
        host.showMessageAction = onShowMessage
    }
    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = host.navController,
            startDestination = PeopleRoutes.ROOT,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { ZolieMotion.slideInForward() },
            exitTransition = { ZolieMotion.slideOutForward() },
            popEnterTransition = { ZolieMotion.slideInBack() },
            popExitTransition = { ZolieMotion.slideOutBack() }
        ) {
            composable(PeopleRoutes.ROOT) { Box(Modifier.fillMaxSize()) }

            screen("people/profile/{username}") {
                UserProfileScreen(it.arg("username"), container, onEditProfile = onEditProfile, onBack = host::back)
            }
            screen("people/follows/{userId}/{username}/{following}") {
                FollowsScreen(
                    userId = it.arg("userId"),
                    username = it.arg("username"),
                    startOnFollowing = it.arg("following").toBoolean(),
                    container = container,
                    onBack = host::back
                )
            }
            screen(PeopleRoutes.REQUESTS) { FollowRequestsScreen(container, onBack = host::back) }
            screen(PeopleRoutes.SUGGESTED) { SuggestedPeopleScreen(container, onBack = host::back) }
            screen("people/post/{id}") { PostViewerScreen(it.arg("id"), container, onBack = host::back) }
            screen("people/collection/{id}?name={name}") {
                CollectionScreen(it.arg("id"), it.arg("name"), container, onBack = host::back)
            }

            screen("people/clip/{id}?comment={comment}") {
                ClipsScreen(container, firstClipId = it.arg("id"), focusCommentId = it.arg("comment").ifBlank { null }, onBack = host::back)
            }
            screen("people/sound/{id}") { SoundScreen(it.arg("id"), container, onBack = host::back) }
            screen("people/upload?sound={sound}") {
                ClipUploadScreen(it.arguments?.getString("sound"), container, onBack = host::back)
            }
            screen("people/tag/{tag}") { HashtagScreen(it.arg("tag"), container, onBack = host::back) }

            screen(PeopleRoutes.CLOSE_FRIENDS) { PeopleListScreen(PeopleListKind.CLOSE_FRIENDS, container, host::back) }
            screen(PeopleRoutes.BLOCKED) { PeopleListScreen(PeopleListKind.BLOCKED, container, host::back) }
            screen(PeopleRoutes.MUTED) { PeopleListScreen(PeopleListKind.MUTED, container, host::back) }
            screen(PeopleRoutes.RESTRICTED) { PeopleListScreen(PeopleListKind.RESTRICTED, container, host::back) }
            screen(PeopleRoutes.HIDDEN_WORDS) { HiddenWordsScreen(container, host::back) }
            screen(PeopleRoutes.LOGIN_ACTIVITY) { LoginActivityScreen(container, host::back, onLogOutToLogin) }
            screen(PeopleRoutes.DATA_EXPORT) { DataExportScreen(container, host::back) }
            screen(PeopleRoutes.DEACTIVATE) { DeactivateScreen(container, host::back) { onLogOut(true) } }
            screen(PeopleRoutes.NOTIFICATIONS) { NotificationPreferencesScreen(container, host::back) }
            screen(PeopleRoutes.CHAT_BUBBLES) { ChatBubblesSettingsScreen(container, host::back) }
            screen(PeopleRoutes.TODAY) { TodaySettingsScreen(container, host::back) }
        }

        if (host.isCoveringShell()) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(ZolieSpacing.lg)
            )
        }
    }
}

/** A destination that also stops touches from reaching the shell underneath. */
private fun NavGraphBuilder.screen(route: String, content: @Composable (NavBackStackEntry) -> Unit) {
    composable(route) { entry ->
        Box(modifier = Modifier.fillMaxSize().pointerInput(Unit) {}) { content(entry) }
    }
}
