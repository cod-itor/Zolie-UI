package com.zolie.app.feature.sneh

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

@Composable
internal fun SnehGuestGate(onRequireAuth: () -> Unit, modifier: Modifier = Modifier) {
    SnehMessageState(
        icon = Icons.Outlined.FavoriteBorder,
        title = stringResource(R.string.sneh_gate_guest_title),
        body = stringResource(R.string.sneh_gate_guest_body),
        primaryLabel = stringResource(R.string.sneh_gate_guest_action),
        onPrimary = onRequireAuth,
        modifier = modifier
    )
}

@Composable
internal fun SnehUnder18Gate(modifier: Modifier = Modifier) {
    SnehMessageState(
        icon = Icons.Outlined.Lock,
        title = stringResource(R.string.sneh_gate_age_title),
        body = stringResource(R.string.sneh_gate_age_body),
        footnote = stringResource(R.string.sneh_gate_age_help),
        modifier = modifier
    )
}

@Composable
internal fun SnehUnavailableGate(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    SnehMessageState(
        icon = Icons.Outlined.HourglassEmpty,
        title = stringResource(R.string.sneh_gate_unavailable_title),
        body = stringResource(R.string.sneh_gate_unavailable_body),
        primaryLabel = stringResource(R.string.action_retry),
        onPrimary = onRetry,
        modifier = modifier
    )
}

@Composable
internal fun SnehInactiveGate(
    isPaused: Boolean,
    isTurningOn: Boolean,
    onTurnOn: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    SnehMessageState(
        icon = if (isPaused) Icons.Outlined.Pause else Icons.Outlined.PowerSettingsNew,
        title = stringResource(if (isPaused) R.string.sneh_gate_paused_title else R.string.sneh_gate_off_title),
        body = stringResource(if (isPaused) R.string.sneh_gate_paused_body else R.string.sneh_gate_off_body),
        primaryLabel = stringResource(R.string.sneh_gate_turn_on),
        onPrimary = onTurnOn,
        primaryLoading = isTurningOn,
        secondaryLabel = stringResource(R.string.sneh_gate_open_profile),
        onSecondary = onOpenProfile,
        modifier = modifier
    )
}

@Composable
internal fun SnehWelcomeGate(onStart: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    var agreed by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.lg)
            .padding(top = ZolieSpacing.lg, bottom = SnehDockSpace),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SnehIconBubble(Icons.Outlined.Favorite)
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        Text(
            text = stringResource(R.string.sneh_welcome_title),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
        Text(
            text = stringResource(R.string.sneh_welcome_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        SnehPanel {
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                WelcomeRule(Icons.Outlined.Shield, stringResource(R.string.sneh_welcome_rule_adults))
                WelcomeRule(Icons.Outlined.VisibilityOff, stringResource(R.string.sneh_welcome_rule_hide))
                WelcomeRule(Icons.Outlined.FavoriteBorder, stringResource(R.string.sneh_welcome_rule_kind))
                WelcomeRule(Icons.Outlined.Flag, stringResource(R.string.sneh_welcome_rule_report))
            }
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ZolieRadius.md))
                .toggleable(value = agreed, role = Role.Checkbox, onValueChange = { agreed = it })
                .padding(ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = agreed, onCheckedChange = null)
            Spacer(modifier = Modifier.width(ZolieSpacing.md))
            Text(
                text = stringResource(R.string.sneh_welcome_agree),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.md))
        ZolieButton(
            text = stringResource(R.string.sneh_welcome_start),
            onClick = onStart,
            enabled = agreed,
            modifier = Modifier.fillMaxWidth(),
            size = ZolieButtonSize.Pill
        )
    }
}

@Composable
private fun WelcomeRule(icon: ImageVector, text: String) {
    val colors = ZolieTheme.colors
    Row {
        Icon(imageVector = icon, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
}

@Composable
internal fun SnehLocationPrompt(
    repository: SnehRepository,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val saved by rememberUpdatedState(onSaved)
    val viewModel = viewModel { SnehLocationViewModel(repository, DeviceSnehLocationSource(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.share() else viewModel.onPermissionDenied()
    }

    LaunchedEffect(viewModel) { viewModel.saved.collect { saved() } }

    fun requestLocation() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.share() else permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.xxl)
            .padding(top = ZolieSpacing.xl, bottom = SnehDockSpace),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SnehIconBubble(Icons.Outlined.LocationOn)
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        Text(
            text = stringResource(R.string.sneh_location_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        SnehPanel {
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                WelcomeRule(Icons.Outlined.Shield, stringResource(R.string.sneh_location_point_rounded))
                WelcomeRule(Icons.Outlined.LocationOn, stringResource(R.string.sneh_location_point_range))
            }
        }
        val problem = viewModel.error?.snehMessage(context) ?: viewModel.issue?.let { stringResource(it.messageRes()) }
        if (problem != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Text(
                text = problem,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.sunContainer)
                    .padding(ZolieSpacing.md)
            )
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.xl))
        ZolieButton(
            text = stringResource(R.string.sneh_location_share),
            onClick = ::requestLocation,
            loading = viewModel.isBusy,
            modifier = Modifier.fillMaxWidth(),
            size = ZolieButtonSize.Pill
        )
        val settingsIntent = viewModel.issue?.settingsIntent(context.packageName)
        if (settingsIntent != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            ZolieButton(
                text = stringResource(R.string.sneh_location_open_settings),
                onClick = { context.startActivity(settingsIntent) },
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Pill
            )
        }
        if (secondaryLabel != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            ZolieButton(
                text = secondaryLabel,
                onClick = onSecondary,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Pill
            )
        }
    }
}

private fun SnehLocationIssue.messageRes(): Int = when (this) {
    SnehLocationIssue.PERMISSION_DENIED -> R.string.sneh_location_denied
    SnehLocationIssue.TURNED_OFF -> R.string.sneh_location_turned_off
    SnehLocationIssue.NOT_FOUND -> R.string.sneh_location_not_found
}

private fun SnehLocationIssue.settingsIntent(packageName: String): Intent? = when (this) {
    SnehLocationIssue.PERMISSION_DENIED ->
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    SnehLocationIssue.TURNED_OFF -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    SnehLocationIssue.NOT_FOUND -> null
}
