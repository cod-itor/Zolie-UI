package com.zolie.app.feature.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.Purple200
import com.zolie.app.core.designsystem.theme.Purple900
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    me: MeDto,
    profileRepository: ProfileRepository,
    sessionManager: SessionManager,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isKhmer = LocaleController.current() == AppLocale.KHMER

    var displayName by rememberSaveable { mutableStateOf(me.displayName) }
    var khmerName by rememberSaveable { mutableStateOf(me.khmerName.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(me.username) }
    var bio by rememberSaveable { mutableStateOf(me.bio.orEmpty()) }
    var websiteUrl by rememberSaveable { mutableStateOf(me.websiteUrl.orEmpty()) }
    var city by rememberSaveable { mutableStateOf(me.city.orEmpty()) }
    var isPrivate by rememberSaveable { mutableStateOf(me.settings.isPrivate) }
    var selectedPlaceIds by rememberSaveable { mutableStateOf(me.favoritePlaces.map { it.id }) }
    var availablePlaces by remember { mutableStateOf<List<PlaceDto>>(emptyList()) }
    var placesLoadFailed by remember { mutableStateOf(false) }
    var placesReloadKey by remember { mutableIntStateOf(0) }

    var pickedAvatarUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedCoverUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var uploadedAvatarMediaId by rememberSaveable { mutableStateOf<String?>(null) }
    var uploadedCoverMediaId by rememberSaveable { mutableStateOf<String?>(null) }

    var isSaving by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val savedToast = stringResource(R.string.edit_profile_saved)
    val pickedAvatarUri = pickedAvatarUriString?.let(Uri::parse)
    val pickedCoverUri = pickedCoverUriString?.let(Uri::parse)

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedAvatarUriString = uri.toString()
            uploadedAvatarMediaId = null
            errorMessage = null
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedCoverUriString = uri.toString()
            uploadedCoverMediaId = null
            errorMessage = null
        }
    }

    LaunchedEffect(placesReloadKey) {
        placesLoadFailed = false
        when (val result = profileRepository.listPopularPlaces()) {
            is ApiResult.Success -> availablePlaces = result.data
            is ApiResult.Failure -> placesLoadFailed = true
        }
    }

    fun save() {
        if (isSaving) return
        val normalizedUsername = AuthValidator.normalizeUsername(username)
        if (!AuthValidator.isValidDisplayName(displayName)) {
            errorMessage = context.getString(R.string.error_edit_profile_name)
            return
        }
        if (!AuthValidator.isValidUsername(normalizedUsername)) {
            errorMessage = context.getString(R.string.error_edit_profile_username)
            return
        }
        if (!AuthValidator.isValidWebsiteUrl(websiteUrl)) {
            errorMessage = context.getString(R.string.error_edit_profile_website)
            return
        }

        errorMessage = null
        scope.launch {
            isSaving = true

            if (pickedAvatarUri != null && uploadedAvatarMediaId == null) {
                when (val upload = profileRepository.uploadProfileImage(
                    context.contentResolver, pickedAvatarUri, "avatar"
                )) {
                    is ApiResult.Success -> uploadedAvatarMediaId = upload.data.id
                    is ApiResult.Failure -> {
                        errorMessage = upload.error.resolveMessage(context)
                        isSaving = false
                        return@launch
                    }
                }
            }

            if (pickedCoverUri != null && uploadedCoverMediaId == null) {
                when (val upload = profileRepository.uploadProfileImage(
                    context.contentResolver, pickedCoverUri, "cover"
                )) {
                    is ApiResult.Success -> uploadedCoverMediaId = upload.data.id
                    is ApiResult.Failure -> {
                        errorMessage = upload.error.resolveMessage(context)
                        isSaving = false
                        return@launch
                    }
                }
            }

            val request = UpdateProfileRequestDto(
                username = normalizedUsername.takeIf { it != me.username },
                displayName = displayName.trim(),
                khmerName = khmerName.trim(),
                bio = bio.trim(),
                websiteUrl = websiteUrl.trim(),
                city = city.trim(),
                avatarMediaId = uploadedAvatarMediaId,
                coverMediaId = uploadedCoverMediaId,
                favoritePlaceIds = selectedPlaceIds.takeIf { availablePlaces.isNotEmpty() }
            )

            when (val updated = profileRepository.updateProfile(request)) {
                is ApiResult.Success -> {
                    pickedAvatarUriString = null
                    pickedCoverUriString = null
                    uploadedAvatarMediaId = null
                    uploadedCoverMediaId = null
                    var latestMe = updated.data
                    if (isPrivate != me.settings.isPrivate) {
                        when (val settingsRes = profileRepository.updateSettings(UpdateSettingsRequestDto(isPrivate = isPrivate))) {
                            is ApiResult.Success -> latestMe = latestMe.copy(settings = settingsRes.data)
                            is ApiResult.Failure -> errorMessage = settingsRes.error.resolveMessage(context)
                        }
                    }
                    sessionManager.updateCachedMe(latestMe)
                    if (errorMessage == null) {
                        onSaved(savedToast)
                    }
                }
                is ApiResult.Failure -> {
                    errorMessage = updated.error.resolveMessage(context)
                }
            }
            isSaving = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, enabled = !isSaving) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = colors.iconDefault
                )
            }
            Text(
                text = stringResource(R.string.edit_profile_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = ZolieSpacing.lg)
                        .size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.brandPrimary
                )
            } else {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandPrimary,
                    modifier = Modifier
                        .clickable { save() }
                        .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                )
            }
        }

        AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.statusError,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = ZolieSpacing.xxxl)
        ) {
            // Cover + Avatar Pickers
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                        .background(if (colors.isDark) Purple900 else Purple200)
                        .clickable(enabled = !isSaving) {
                            coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                ) {
                    val coverModel: Any? = pickedCoverUri ?: me.coverUrl
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(ZolieSpacing.md)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.edit_profile_change_cover),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                // Avatar Picker Overlay
                Box(
                    modifier = Modifier
                        .padding(start = ZolieSpacing.lg, top = 80.dp)
                        .size(92.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceBackground)
                        .padding(4.dp)
                        .clickable(enabled = !isSaving) {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                ) {
                    if (pickedAvatarUri != null) {
                        AsyncImage(
                            model = pickedAvatarUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        UserAvatarCircle(
                            avatarUrl = me.avatarUrl,
                            displayName = displayName,
                            size = 84.dp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.brandPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = stringResource(R.string.edit_profile_change_avatar),
                            tint = colors.brandOnPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
            ) {
                ZolieTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it.take(50)
                        errorMessage = null
                    },
                    label = stringResource(R.string.edit_profile_name),
                    enabled = !isSaving
                )

                ZolieTextField(
                    value = khmerName,
                    onValueChange = {
                        khmerName = it.take(50)
                        errorMessage = null
                    },
                    label = stringResource(R.string.edit_profile_khmer_name),
                    placeholder = stringResource(R.string.edit_profile_khmer_name_hint),
                    enabled = !isSaving
                )

                ZolieTextField(
                    value = username,
                    onValueChange = {
                        username = it.replace(" ", "").take(30)
                        errorMessage = null
                    },
                    label = stringResource(R.string.signup_username),
                    enabled = !isSaving,
                    leadingIcon = {
                        Text(
                            text = "@",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textSecondary
                        )
                    }
                )

                ZolieTextField(
                    value = bio,
                    onValueChange = {
                        bio = it.take(300)
                        errorMessage = null
                    },
                    label = stringResource(R.string.edit_profile_bio),
                    placeholder = stringResource(R.string.edit_profile_bio_hint),
                    helperText = "${bio.length} / 300",
                    singleLine = false,
                    maxLines = 4,
                    enabled = !isSaving
                )

                ZolieTextField(
                    value = websiteUrl,
                    onValueChange = {
                        websiteUrl = it.take(200)
                        errorMessage = null
                    },
                    label = stringResource(R.string.edit_profile_link),
                    placeholder = stringResource(R.string.edit_profile_link_hint),
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    }
                )

                ZolieTextField(
                    value = city,
                    onValueChange = {
                        city = it.take(80)
                        errorMessage = null
                    },
                    label = stringResource(R.string.edit_profile_city),
                    placeholder = stringResource(R.string.edit_profile_city_hint),
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    }
                )

                // Places I Love Selector
                if (availablePlaces.isNotEmpty()) {
                    Column {
                        Text(
                            text = stringResource(R.string.profile_places_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.edit_profile_places_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                        ) {
                            availablePlaces.forEach { place ->
                                val selected = place.id in selectedPlaceIds
                                PlaceChip(
                                    label = if (isKhmer) place.nameKm else place.nameEn,
                                    selected = selected,
                                    enabled = !isSaving,
                                    onClick = {
                                        selectedPlaceIds = when {
                                            selected -> selectedPlaceIds - place.id
                                            selectedPlaceIds.size < 6 -> selectedPlaceIds + place.id
                                            else -> selectedPlaceIds
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else if (placesLoadFailed) {
                    Text(
                        text = stringResource(R.string.edit_profile_places_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(ZolieRadius.sm))
                            .clickable(enabled = !isSaving) { placesReloadKey += 1 }
                            .padding(vertical = ZolieSpacing.xs)
                    )
                }

                // Private Account Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background(colors.surfaceContainer)
                        .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.iconDefault
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.edit_profile_private),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.edit_profile_private_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        enabled = !isSaving
                    )
                }

                // Locked Birthday Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background(colors.surfaceContainer.copy(alpha = 0.7f))
                        .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = colors.textTertiary
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.md))
                    Column {
                        Text(
                            text = stringResource(R.string.signup_birthday),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textSecondary
                        )
                        Text(
                            text = stringResource(R.string.edit_profile_birthday_locked),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "placeChipScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else colors.surfaceContainer,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "placeChipBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.brandOnPrimary else colors.textPrimary,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "placeChipText"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else colors.borderSubtle,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "placeChipBorder"
    )

    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = textColor,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}