package com.zolie.app.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.rememberAnimationsOff

/** What can be created from the + button. */
enum class CreateAction(val labelRes: Int, val icon: ImageVector) {
    POST(R.string.create_menu_post, ZolieIcons.EditNote),
    STORY(R.string.create_menu_story, ZolieIcons.AutoStories),
    CLIP(R.string.create_menu_clip, ZolieIcons.VideoLibrary),
    EVENT(R.string.create_menu_event, ZolieIcons.Event)
}

/** Where the toggle sits so it lands exactly on the empty slot at the end of the dock. */
private val TOGGLE_END = 16.dp
private val TOGGLE_BOTTOM = 12.dp
private val MENU_INSET = 16.dp

/**
 * The + in the dock opens an expressive menu: the + turns into ✕ and the choices spring up above it.
 * A scrim covers the screen behind it; tapping outside, Back or a choice closes it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BoxScope.CreateMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAction: (CreateAction) -> Unit,
    hiddenFraction: () -> Float,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val reduced = rememberAnimationsOff()
    BackHandler(enabled = expanded) { onExpandedChange(false) }
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(160)),
        modifier = Modifier.matchParentSize()
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.38f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onExpandedChange(false) }
        )
    }
    val menuLabel = stringResource(if (expanded) R.string.create_menu_close else R.string.create_menu_open)
    val stateText = stringResource(if (expanded) R.string.create_menu_state_open else R.string.create_menu_state_closed)
    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .offset(x = MENU_INSET - TOGGLE_END, y = MENU_INSET - TOGGLE_BOTTOM)
            .graphicsLayer {
                val hidden = hiddenFraction()
                translationY = hidden * 220f * density
                alpha = 1f - hidden
            },
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                containerColor = { progress -> lerp(colors.brandPrimary, colors.brandPrimaryContainer, progress) },
                containerSize = { CREATE_SIZE },
                // Always a circle, to match the round bar next to it (the default is a rounded square).
                containerCornerRadius = { CREATE_SIZE / 2 },
                modifier = Modifier.semantics {
                    contentDescription = menuLabel
                    stateDescription = stateText
                }
            ) {
                val icon = if (checkedProgress > 0.5f) ZolieIcons.Close else ZolieIcons.Add
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = lerp(Color.White, colors.brandPrimary, checkedProgress),
                    modifier = if (reduced) Modifier.size(26.dp) else Modifier.animateIcon({ checkedProgress })
                )
            }
        }
    ) {
        CreateAction.entries.forEach { action ->
            FloatingActionButtonMenuItem(
                onClick = {
                    onExpandedChange(false)
                    onAction(action)
                },
                text = { Text(stringResource(action.labelRes)) },
                icon = { Icon(action.icon, contentDescription = null) },
                containerColor = colors.brandPrimaryContainer,
                contentColor = colors.brandOnPrimaryContainer
            )
        }
    }
}
