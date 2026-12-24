package com.zolie.app.feature.chat

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

/** [permissions]: the first one is needed, the others are asked along with it. */
internal enum class ChatPermission(
    val permissions: List<String>,
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val blocked: Int
) {
    CAMERA(
        listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO), Icons.Rounded.PhotoCamera,
        R.string.chat_camera_permission_title, R.string.chat_camera_permission_body, R.string.chat_camera_permission_blocked
    ),
    MICROPHONE(
        listOf(Manifest.permission.RECORD_AUDIO), Icons.Rounded.Mic,
        R.string.chat_mic_permission_title, R.string.chat_mic_permission_body, R.string.chat_mic_permission_blocked
    )
}

internal fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Explains why a permission is needed before Android asks for it. */
@Stable
internal class PermissionGate(private val context: Context, val kind: ChatPermission) {
    var isAsking by mutableStateOf(false)

    /** Android no longer shows its question; only the settings can change it. */
    var isBlocked by mutableStateOf(false)
    val isGranted: Boolean get() = context.hasPermission(kind.permissions.first())

    fun ask() {
        isBlocked = false
        isAsking = true
    }
}

/** Put the returned gate's sheet on screen with [PermissionSheet]. */
@Composable
internal fun rememberPermissionGate(kind: ChatPermission): PermissionGate {
    val context = LocalContext.current
    return remember(context, kind) { PermissionGate(context, kind) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PermissionSheet(gate: PermissionGate, onGranted: () -> Unit) {
    val context = LocalContext.current
    val colors = ZolieTheme.colors
    val granted by rememberUpdatedState(onGranted)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (gate.isGranted) {
            gate.isAsking = false
            granted()
        } else {
            val activity = context.findActivity()
            val mayAskAgain = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, gate.kind.permissions.first())
            if (mayAskAgain) gate.isAsking = false else gate.isBlocked = true
        }
    }
    if (!gate.isAsking) return
    ModalBottomSheet(
        onDismissRequest = { gate.isAsking = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceDefault
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.xxl)
                .padding(bottom = ZolieSpacing.lg)
        ) {
            Box(Modifier.size(64.dp).background(colors.brandPrimaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(gate.kind.icon, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(30.dp))
            }
            Text(stringResource(gate.kind.title), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, textAlign = TextAlign.Center)
            Text(
                stringResource(if (gate.isBlocked) gate.kind.blocked else gate.kind.body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            ZolieButton(
                text = stringResource(if (gate.isBlocked) R.string.chat_permission_settings else R.string.chat_permission_continue),
                onClick = {
                    if (gate.isBlocked) {
                        gate.isAsking = false
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    } else {
                        launcher.launch(gate.kind.permissions.toTypedArray())
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            ZolieButton(
                text = stringResource(R.string.chat_permission_not_now),
                onClick = { gate.isAsking = false },
                style = ZolieButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
