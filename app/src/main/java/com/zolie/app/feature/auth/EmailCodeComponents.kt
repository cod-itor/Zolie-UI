package com.zolie.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.EmailCodeTicket
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError

internal const val DEFAULT_CODE_EXPIRY_MINUTES = 10

@Composable
internal fun EmailCodeEntry(
    code: String,
    onCodeChange: (String) -> Unit,
    resendSeconds: Int,
    onResend: () -> Unit,
    enabled: Boolean,
    resendEnabled: Boolean,
    helperText: String?,
    errorText: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.phone_enter_code),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            if (resendSeconds > 0) {
                Text(
                    text = stringResource(R.string.email_code_resend_in, resendSeconds / 60, resendSeconds % 60),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Text(
                    text = stringResource(R.string.phone_resend_now),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (resendEnabled) colors.textLink else colors.textTertiary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = resendEnabled, onClick = onResend)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        OtpSixBoxField(
            code = code,
            onCodeChange = { updated ->
                onCodeChange(AuthValidator.asciiDigits(updated).take(AuthValidator.EMAIL_CODE_LENGTH))
            },
            enabled = enabled,
            onDone = { if (code.length == AuthValidator.EMAIL_CODE_LENGTH) onDone() },
            isError = !errorText.isNullOrBlank()
        )

        if (!errorText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.statusError
            )
        }

        if (!helperText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        }
    }
}

@Composable
internal fun EmailCodeInfoBanner(modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.infoContainer)
            .padding(ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Text(
            text = stringResource(R.string.forgot_info_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
    }
}

@Composable
internal fun emailCodeSentText(displayEmail: String?, expiresInMinutes: Int): String =
    if (!displayEmail.isNullOrBlank()) {
        stringResource(R.string.email_code_sent_to, displayEmail, expiresInMinutes)
    } else {
        stringResource(R.string.email_code_sent_generic, expiresInMinutes)
    }

internal fun EmailCodeTicket.expiresInMinutes(): Int =
    ((expiresInSeconds + 59) / 60).coerceAtLeast(1)

internal fun AppError.resendWaitSeconds(): Int? {
    val api = this as? AppError.Api ?: return null
    if (!api.isRateLimited || api.isTooManyAttempts) return null
    return api.retryAfterSeconds?.toInt()?.takeIf { it > 0 }
}

internal fun AppError.isCodeError(): Boolean {
    val api = this as? AppError.Api ?: return false
    return api.isInvalidCode || api.requiresNewCode
}
