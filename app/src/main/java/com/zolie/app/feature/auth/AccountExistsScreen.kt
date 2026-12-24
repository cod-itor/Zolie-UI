package com.zolie.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AccountLinkRules
import com.zolie.app.core.auth.LoginOption
import com.zolie.app.core.auth.PendingLink
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

/** "You already have a Zolie account with this email": log in, and Google gets connected after. */
@Composable
fun AccountExistsScreen(
    link: PendingLink,
    onPassword: () -> Unit,
    onEmailCode: () -> Unit,
    onGoogle: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val options = AccountLinkRules.options(link)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = ZolieSpacing.xxl)
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(ZolieSpacing.md))
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                ZolieCircleBackButton(onClick = onBack)
            }
            Spacer(Modifier.height(ZolieSpacing.xxl))
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(ZolieRadius.lg)).background(colors.brandPrimaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(ZolieIcons.Link, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(ZolieSpacing.xl))
            Text(stringResource(R.string.account_exists_title), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(
                text = link.email?.let { stringResource(R.string.account_exists_body, it) } ?: stringResource(R.string.account_exists_body_no_email),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )
            if (link.googleIdToken != null) {
                Spacer(Modifier.height(ZolieSpacing.lg))
                Text(
                    stringResource(R.string.account_exists_google_after),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background(colors.surfaceContainer)
                        .padding(ZolieSpacing.md)
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(vertical = ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            options.forEachIndexed { index, option ->
                val (label, action) = when (option) {
                    LoginOption.PASSWORD -> R.string.account_exists_password to onPassword
                    LoginOption.EMAIL_CODE -> R.string.account_exists_email_code to onEmailCode
                    LoginOption.GOOGLE -> R.string.account_exists_google to onGoogle
                }
                ZolieButton(
                    text = stringResource(label),
                    onClick = action,
                    modifier = Modifier.fillMaxWidth(),
                    style = if (index == 0) ZolieButtonStyle.Primary else ZolieButtonStyle.Tonal,
                    size = ZolieButtonSize.Pill
                )
            }
        }
    }
}
