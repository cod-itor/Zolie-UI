package com.zolie.app.feature.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import android.widget.Toast
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PollRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.coroutines.launch

private enum class ComposerPostType { TEXT, PHOTO, POLL }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePostScreen(
    me: MeDto,
    feedRepository: FeedRepository,
    profileRepository: ProfileRepository,
    onClose: () -> Unit,
    onPostCreated: (PostDto) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isKhmer = LocaleController.current() == AppLocale.KHMER

    var postType by rememberSaveable { mutableStateOf(ComposerPostType.TEXT) }
    var caption by rememberSaveable { mutableStateOf("") }
    var photoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pollOptions by rememberSaveable { mutableStateOf(listOf("", "")) }
    var popularPlaces by remember { mutableStateOf<List<PlaceDto>>(emptyList()) }
    var selectedPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var isPublishing by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val emptyErrorText = stringResource(R.string.composer_error_empty)
    val pollErrorText = stringResource(R.string.composer_error_poll_options)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            photoUriString = uri.toString()
            postType = ComposerPostType.PHOTO
            errorMessage = null
        }
    }

    LaunchedEffect(Unit) {
        if (popularPlaces.isEmpty()) {
            when (val res = profileRepository.listPopularPlaces()) {
                is ApiResult.Success -> popularPlaces = res.data.take(6)
                is ApiResult.Failure -> Toast.makeText(context, res.error.resolveMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun publish() {
        if (isPublishing) return
        val cleanCaption = caption.trim()
        val cleanPollOptions = pollOptions.map { it.trim() }.filter { it.isNotEmpty() }

        when (postType) {
            ComposerPostType.TEXT -> {
                if (cleanCaption.isEmpty()) {
                    errorMessage = emptyErrorText
                    return
                }
            }
            ComposerPostType.PHOTO -> {
                if (photoUriString == null) {
                    errorMessage = emptyErrorText
                    return
                }
            }
            ComposerPostType.POLL -> {
                if (cleanPollOptions.size < 2) {
                    errorMessage = pollErrorText
                    return
                }
            }
        }

        errorMessage = null
        scope.launch {
            isPublishing = true
            var uploadedMediaId: String? = null
            if (postType == ComposerPostType.PHOTO && photoUriString != null) {
                val uploadRes = profileRepository.uploadProfileImage(
                    contentResolver = context.contentResolver,
                    uri = Uri.parse(photoUriString),
                    purpose = "post"
                )
                when (uploadRes) {
                    is ApiResult.Success -> uploadedMediaId = uploadRes.data.id
                    is ApiResult.Failure -> {
                        errorMessage = uploadRes.error.resolveMessage(context)
                        isPublishing = false
                        return@launch
                    }
                }
            }

            val request = when (postType) {
                ComposerPostType.TEXT -> CreatePostRequestDto(
                    type = "text",
                    caption = cleanCaption,
                    placeId = selectedPlaceId
                )
                ComposerPostType.PHOTO -> CreatePostRequestDto(
                    type = "photo",
                    caption = cleanCaption.ifEmpty { null },
                    mediaIds = listOfNotNull(uploadedMediaId),
                    placeId = selectedPlaceId
                )
                ComposerPostType.POLL -> CreatePostRequestDto(
                    type = "poll",
                    caption = cleanCaption.ifEmpty { null },
                    poll = PollRequestDto(options = cleanPollOptions, showResultsBeforeVoting = false),
                    placeId = selectedPlaceId
                )
            }

            when (val created = feedRepository.createPost(request)) {
                is ApiResult.Success -> onPostCreated(created.data)
                is ApiResult.Failure -> errorMessage = created.error.resolveMessage(context)
            }
            isPublishing = false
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
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, enabled = !isPublishing) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                    tint = colors.iconDefault
                )
            }
            Text(
                text = stringResource(R.string.composer_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            ZolieButton(
                text = stringResource(R.string.composer_publish),
                onClick = ::publish,
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Small,
                loading = isPublishing
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.md)
        ) {
            // Author Row
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarCircle(
                    avatarUrl = me.avatarUrl,
                    displayName = me.displayName,
                    size = 40.dp
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                Column {
                    Text(
                        text = me.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "@${me.username}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            // Type Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .padding(ZolieSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)
            ) {
                ComposerTypePill(
                    icon = Icons.Outlined.TextFields,
                    label = stringResource(R.string.composer_type_text),
                    selected = postType == ComposerPostType.TEXT,
                    onClick = { postType = ComposerPostType.TEXT; errorMessage = null },
                    modifier = Modifier.weight(1f)
                )
                ComposerTypePill(
                    icon = Icons.Outlined.Image,
                    label = stringResource(R.string.composer_type_photo),
                    selected = postType == ComposerPostType.PHOTO,
                    onClick = { postType = ComposerPostType.PHOTO; errorMessage = null },
                    modifier = Modifier.weight(1f)
                )
                ComposerTypePill(
                    icon = Icons.Outlined.Poll,
                    label = stringResource(R.string.composer_type_poll),
                    selected = postType == ComposerPostType.POLL,
                    onClick = { postType = ComposerPostType.POLL; errorMessage = null },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            // Caption Input
            ZolieTextField(
                value = caption,
                onValueChange = {
                    if (it.length <= 500) {
                        caption = it
                        errorMessage = null
                    }
                },
                placeholder = stringResource(R.string.composer_caption_hint),
                singleLine = false,
                maxLines = 5,
                enabled = !isPublishing
            )

            // Photo Picker Section
            if (postType == ComposerPostType.PHOTO) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                if (photoUriString != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(ZolieRadius.lg))
                            .background(colors.surfaceContainer)
                    ) {
                        AsyncImage(
                            model = Uri.parse(photoUriString),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                }
                ZolieButton(
                    text = stringResource(
                        if (photoUriString == null) R.string.composer_pick_photo else R.string.composer_change_photo
                    ),
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = ZolieButtonStyle.Tonal,
                    size = ZolieButtonSize.Pill,
                    enabled = !isPublishing
                )
            }

            // Poll Options Section
            if (postType == ComposerPostType.POLL) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    pollOptions.forEachIndexed { index, optionText ->
                        ZolieTextField(
                            value = optionText,
                            onValueChange = { updated ->
                                if (updated.length <= 60) {
                                    pollOptions = pollOptions.toMutableList().also { it[index] = updated }
                                    errorMessage = null
                                }
                            },
                            placeholder = stringResource(R.string.composer_poll_option_hint, index + 1),
                            enabled = !isPublishing
                        )
                    }
                    if (pollOptions.size < 4) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = !isPublishing) { pollOptions = pollOptions + "" }
                                .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.composer_poll_add_option),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.brandPrimary
                            )
                        }
                    }
                }
            }

            // Optional Cambodia Place Tag
            if (popularPlaces.isNotEmpty()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.composer_place_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    popularPlaces.forEach { place ->
                        val selected = selectedPlaceId == place.id
                        val label = if (isKhmer) place.nameKm else place.nameEn
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = if (selected) colors.brandOnPrimary else colors.textPrimary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) colors.brandPrimary else colors.surfaceContainer)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.brandPrimary else colors.borderSubtle,
                                    shape = CircleShape
                                )
                                .clickable(enabled = !isPublishing) {
                                    selectedPlaceId = if (selected) null else place.id
                                }
                                .padding(horizontal = ZolieSpacing.md, vertical = 8.dp)
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.statusError
                )
            }
        }
    }
}

@Composable
private fun ComposerTypePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) colors.brandPrimary else colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.brandOnPrimary else colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.brandOnPrimary else colors.textSecondary,
            maxLines = 1
        )
    }
}