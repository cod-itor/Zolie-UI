package com.zolie.app.feature.sneh

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto

@Composable
fun SnehPlaceholderScreen(
    me: MeDto?,
    onRequireAuth: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val screenBackground = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint
    val isEligible = me?.dating?.eligible == true
    val tabSoonMsg = stringResource(R.string.home_coming_soon_tab)
    val filtersSoonMsg = stringResource(R.string.sneh_coming_soon_filters)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
            .statusBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tab_sneh),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            val isLocked = me != null && !me.dating.eligible
            Surface(
                shape = CircleShape,
                color = if (isLocked) colors.surfaceContainer else colors.brandAccentContainer
            ) {
                Text(
                    text = stringResource(
                        if (isEligible) R.string.sneh_eligible_badge else R.string.sneh_under18_badge
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isLocked) colors.textSecondary else colors.brandAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (isEligible) {
                ZolieHeaderIconButton(
                    icon = Icons.Outlined.Tune,
                    onClick = { onShowMessage(filtersSoonMsg) },
                    contentDescription = stringResource(R.string.a11y_filters)
                )
            }
        }

        if (isEligible) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))

            // Filter Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg)
                    .clip(CircleShape)
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .padding(ZolieSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(colors.brandPrimary)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.sneh_tab_discover),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.brandOnPrimary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable { onShowMessage(tabSoonMsg) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.sneh_tab_likes),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable { onShowMessage(tabSoonMsg) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.sneh_tab_matches),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Body State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = 110.dp)
        ) {
            when {
                me == null -> {
                    ZolieEmptyState(
                        icon = Icons.Outlined.FavoriteBorder,
                        iconTint = colors.brandAccent,
                        title = stringResource(R.string.sneh_guest_title),
                        subtitle = stringResource(R.string.sneh_guest_body),
                        actionLabel = stringResource(R.string.welcome_log_in),
                        onAction = onRequireAuth
                    )
                }

                !me.dating.eligible -> {
                    ZolieEmptyState(
                        icon = Icons.Outlined.Lock,
                        iconTint = colors.textSecondary,
                        title = stringResource(R.string.sneh_under18_title),
                        subtitle = stringResource(R.string.sneh_under18_body)
                    )
                }

                else -> {
                    ZolieEmptyState(
                        icon = Icons.Outlined.FavoriteBorder,
                        iconTint = colors.brandAccent,
                        title = stringResource(R.string.sneh_eligible_title),
                        subtitle = stringResource(R.string.sneh_eligible_body)
                    )
                }
            }
        }
    }
}