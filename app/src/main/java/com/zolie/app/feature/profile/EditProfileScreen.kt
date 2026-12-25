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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.Purple200
import com.zolie.app.core.designsystem.theme.Purple900
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController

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
    val resources = LocalResources.current
    val isKhmer = LocaleController.current() == AppLocale.KHMER
    val viewModel = viewModel { EditProfileViewModel(profileRepository, sessionManager) }

    var displayName by rememberSaveable { mutableStateOf(me.displayName) }
    var khmerName by rememberSaveable { mutableStateOf(me.khmerName.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(me.username) }
    var bio by rememberSaveable { mutableStateOf(me.bio.orEmpty()) }
    var websiteUrl by rememberSaveable { mutableStateOf(me.websiteUrl.orEmpty()) }
    var city by rememberSaveable { mutableStateOf(me.city.orEmpty()) }
    var isPrivate by rememberSaveable { mutableStateOf(me.settings.isPrivate) }
    var selectedPlaceIds by rememberSaveable { mutableStateOf(me.favoritePlaces.map { it.id }) }
    val availablePlaces = viewModel.availablePlaces
    val placesLoadFailed = viewModel.placesLoadFailed

    var pickedAvatarUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedCoverUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val isSaving = viewModel.isSaving
    val errorMessage = localError ?: viewModel.error?.resolveMessage(context)

    val savedToast = stringResource(R.string.edit_profile_saved)
    val pickedAvatarUri = pickedAvatarUriString?.let(Uri::parse)
    val pickedCoverUri = pickedCoverUriString?.let(Uri::parse)

    fun clearErrors() {
        localError = null
        viewModel.clearError()
    }

    LaunchedEffect(viewModel.saved) {
        if (viewModel.saved) onSaved(savedToast)
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedAvatarUriString = uri.toString()
            clearErrors()
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedCoverUriString = uri.toString()
            clearErrors()
        }
    }

    fun save() {
        if (isSaving) return
        val normalizedUsername = AuthValidator.normalizeUsername(username)
        if (!AuthValidator.isValidDisplayName(displayName)) {
            localError = resources.getString(R.string.error_edit_profile_name)
            return
        }
        if (!AuthValidator.isValidUsername(normalizedUsername)) {
            localError = resources.getString(R.string.error_edit_profile_username)
            return
        }
        if (!AuthValidator.isValidWebsiteUrl(websiteUrl)) {
            localError = resources.getString(R.string.error_edit_profile_website)
            return
        }
        clearErrors()
        viewModel.save(
            contentResolver = context.applicationContext.contentResolver,
            me = me,
            form = EditProfileForm(
                username = normalizedUsername,
                displayName = displayName,
                khmerName = khmerName,
                bio = bio,
                websiteUrl = websiteUrl,
                city = city,
                isPrivate = isPrivate,
                favoritePlaceIds = selectedPlaceIds,
                avatarUri = pickedAvatarUri,
                coverUri = pickedCoverUri
            )
        )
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
                    imageVector = ZolieIcons.Close,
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
                        clearErrors()
                    },
                    label = stringResource(R.string.edit_profile_name),
                    enabled = !isSaving
                )

                ZolieTextField(
                    value = khmerName,
                    onValueChange = {
                        khmerName = it.take(50)
                        clearErrors()
                    },
                    label = stringResource(R.string.edit_profile_khmer_name),
                    placeholder = stringResource(R.string.edit_profile_khmer_name_hint),
                    enabled = !isSaving
                )

                ZolieTextField(
                    value = username,
                    onValueChange = {
                        username = it.replace(" ", "").take(30)
                        clearErrors()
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
                        clearErrors()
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
                        clearErrors()
                    },
                    label = stringResource(R.string.edit_profile_link),
                    placeholder = stringResource(R.string.edit_profile_link_hint),
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = ZolieIcons.Link,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    }
                )

                ZolieTextField(
                    value = city,
                    onValueChange = {
                        city = it.take(80)
                        clearErrors()
                    },
                    label = stringResource(R.string.edit_profile_city),
                    placeholder = stringResource(R.string.edit_profile_city_hint),
                    enabled = !isSaving,
                    leadingIcon = {
                        Icon(
                            imageVector = ZolieIcons.LocationOn,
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
                            .clickable(enabled = !isSaving) { viewModel.loadPlaces() }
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
                        imageVector = ZolieIcons.Lock,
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
                    ZolieSwitch(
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
                        imageVector = ZolieIcons.CalendarMonth,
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