package com.zolie.app.feature.events

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.EventVisibilityValues
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.feed.ConfirmDialog
import com.zolie.app.feature.feed.ErrorNote
import com.zolie.app.feature.feed.FeedChip
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedTopBar
import com.zolie.app.feature.feed.FieldLabel
import com.zolie.app.feature.feed.ImageUploader
import com.zolie.app.feature.feed.SkeletonBox
import com.zolie.app.feature.feed.SwitchRow
import com.zolie.app.feature.feed.feedLocale
import com.zolie.app.feature.feed.feedMessage
import com.zolie.app.feature.feed.localName
import com.zolie.app.feature.feed.skeletonPulse
import com.zolie.app.feature.home.PlaceRow
import com.zolie.app.feature.places.PlacePickerSheet
import java.util.Calendar

private const val HOUR_MS = 3_600_000L

@Composable
fun EventFormScreen(eventId: String?, env: FeedEnv, onClose: () -> Unit, onSaved: (EventDto) -> Unit) {
    val context = LocalContext.current
    val container = env.container
    val vm = viewModel(key = "event_form") {
        EventFormViewModel(
            eventId,
            env.events,
            ImageUploader(context.applicationContext.contentResolver, container.mediaApi, container.uploadClient, container.json)
        )
    }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var touched by rememberSaveable { mutableStateOf(false) }
    fun close() {
        if (vm.isSaving) return
        if (touched) confirmDiscard = true else onClose()
    }
    BackHandler(onBack = ::close)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        FeedTopBar(stringResource(if (vm.isEditing) R.string.feed_event_edit else R.string.feed_event_create), ::close, closeIcon = true) {
            ZolieButton(
                text = stringResource(R.string.action_save),
                onClick = { vm.save(onSaved) },
                size = ZolieButtonSize.Small,
                loading = vm.isSaving,
                modifier = Modifier.padding(end = ZolieSpacing.sm)
            )
        }
        ZolieStateContent(
            state = vm.state,
            onRetry = vm::load,
            modifier = Modifier.weight(1f),
            loading = {
                Column(Modifier.padding(ZolieSpacing.lg).skeletonPulse(), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)) {
                    repeat(5) { SkeletonBox(Modifier.fillMaxWidth().height(56.dp), ZolieRadius.lg) }
                }
            }
        ) {
            EventFields(vm, env) { change ->
                touched = true
                vm.edit(change)
            }
        }
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.feed_discard_title),
            body = stringResource(R.string.feed_discard_body),
            confirmLabel = stringResource(R.string.feed_discard),
            onConfirm = onClose,
            onDismiss = { confirmDiscard = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventFields(vm: EventFormViewModel, env: FeedEnv, edit: ((EventDraft) -> EventDraft) -> Unit) {
    val d = vm.draft
    val enabled = !vm.isSaving
    var pickPlace by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
    ) {
        CoverPicker(vm, enabled) { uri ->
            edit { it }
            vm.pickCover(uri)
        }
        ZolieTextField(
            value = d.title,
            onValueChange = { value -> edit { it.copy(title = value.take(120)) } },
            label = stringResource(R.string.feed_event_name),
            enabled = enabled
        )
        Column {
            FieldLabel(stringResource(R.string.feed_event_category))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                EVENT_CATEGORIES.forEach { category ->
                    FeedChip(
                        "${categoryEmoji(category)} ${stringResource(categoryLabel(category))}",
                        d.category == category,
                        { edit { it.copy(category = category) } },
                        enabled = enabled
                    )
                }
            }
        }
        DateTimeField(stringResource(R.string.feed_event_starts), d.startsAt, null, enabled, clearable = false) { value ->
            edit { it.copy(startsAt = value) }
        }
        DateTimeField(
            stringResource(R.string.feed_event_ends),
            d.endsAt,
            d.startsAt?.plus(2 * HOUR_MS),
            enabled,
            clearable = !vm.isEditing
        ) { value -> edit { it.copy(endsAt = value) } }
        PlaceRow(d.place?.localName(), enabled, onPick = { pickPlace = true }, onClear = if (vm.placeLocked) null else ({ edit { it.copy(place = null) } }))
        ZolieTextField(
            value = d.venueName,
            onValueChange = { value -> edit { it.copy(venueName = value.take(120)) } },
            label = stringResource(R.string.feed_event_venue),
            enabled = enabled
        )
        ZolieTextField(
            value = d.description,
            onValueChange = { value -> edit { it.copy(description = value.take(2000)) } },
            label = stringResource(R.string.feed_event_about),
            singleLine = false,
            maxLines = 8,
            enabled = enabled
        )
        SwitchRow(stringResource(R.string.feed_event_free), d.isFree, { value -> edit { it.copy(isFree = value) } }, enabled = enabled)
        if (!d.isFree) {
            ZolieTextField(
                value = d.priceNote,
                onValueChange = { value -> edit { it.copy(priceNote = value.take(80)) } },
                label = stringResource(R.string.feed_event_price),
                enabled = enabled
            )
        }
        Column {
            FieldLabel(stringResource(R.string.feed_audience))
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                FeedChip(
                    stringResource(R.string.feed_visibility_public),
                    d.visibility == EventVisibilityValues.PUBLIC,
                    { edit { it.copy(visibility = EventVisibilityValues.PUBLIC) } },
                    enabled = enabled
                )
                FeedChip(
                    stringResource(R.string.feed_visibility_followers),
                    d.visibility == EventVisibilityValues.FOLLOWERS,
                    { edit { it.copy(visibility = EventVisibilityValues.FOLLOWERS) } },
                    enabled = enabled
                )
            }
        }
        SwitchRow(stringResource(R.string.feed_event_show_guests), d.showGuestList, { value -> edit { it.copy(showGuestList = value) } }, enabled = enabled)
        val message = vm.problem?.let { stringResource(it) } ?: vm.error?.feedMessage(LocalContext.current)
        if (message != null) ErrorNote(message)
    }
    if (pickPlace) {
        PlacePickerSheet(env.places, env.snackbar, onPick = { place -> pickPlace = false; edit { it.copy(place = place) } }) { pickPlace = false }
    }
}

@Composable
private fun CoverPicker(vm: EventFormViewModel, enabled: Boolean, onPick: (String) -> Unit) {
    val colors = ZolieTheme.colors
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> if (uri != null) onPick(uri.toString()) }
    val cover = vm.draft.coverUrl
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.surfaceContainer)
            .clickable(enabled = enabled, role = Role.Button) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        contentAlignment = Alignment.Center
    ) {
        if (cover != null) {
            AsyncImage(cover, stringResource(R.string.feed_event_cover), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(ZolieIcons.Image, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(28.dp))
                Text(stringResource(R.string.feed_event_cover), style = MaterialTheme.typography.labelLarge, color = colors.brandPrimary)
            }
        }
        vm.coverProgress?.let { progress ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { progress }, color = Color.White, trackColor = Color.White.copy(alpha = 0.3f))
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}

private enum class PickerStep { DATE, TIME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeField(
    label: String,
    value: Long?,
    suggestion: Long?,
    enabled: Boolean,
    clearable: Boolean,
    onChange: (Long?) -> Unit
) {
    val colors = ZolieTheme.colors
    var step by remember { mutableStateOf<PickerStep?>(null) }
    var day by remember { mutableStateOf<Long?>(null) }
    val base = value ?: suggestion ?: (System.currentTimeMillis() / HOUR_MS + 1) * HOUR_MS
    Column {
        FieldLabel(label)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ZolieRadius.lg))
                .background(colors.surfaceContainer)
                .clickable(enabled = enabled, role = Role.Button) { step = PickerStep.DATE }
                .heightIn(min = 52.dp)
                .padding(start = ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(ZolieIcons.CalendarMonth, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(20.dp))
            Text(
                text = value?.let { formatPhnomPenh(it, "EEE d MMM yyyy · HH:mm", feedLocale()) } ?: stringResource(R.string.feed_event_pick_time),
                style = MaterialTheme.typography.bodyMedium,
                color = if (value == null) colors.textSecondary else colors.textPrimary,
                modifier = Modifier.weight(1f).padding(horizontal = ZolieSpacing.sm)
            )
            if (clearable && value != null) {
                IconButton(onClick = { onChange(null) }, enabled = enabled) {
                    Icon(ZolieIcons.Close, stringResource(R.string.feed_remove), tint = colors.iconInactive)
                }
            }
        }
    }
    when (step) {
        null -> Unit
        PickerStep.DATE -> {
            val state = rememberDatePickerState(initialSelectedDateMillis = pickerDayMillis(base))
            DatePickerDialog(
                onDismissRequest = { step = null },
                confirmButton = {
                    TextButton(
                        enabled = state.selectedDateMillis != null,
                        onClick = { day = state.selectedDateMillis; step = PickerStep.TIME }
                    ) { Text(stringResource(R.string.action_continue)) }
                },
                dismissButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.action_cancel)) } }
            ) { DatePicker(state) }
        }
        PickerStep.TIME -> {
            val start = remember(base) { Calendar.getInstance(PHNOM_PENH).apply { timeInMillis = base } }
            val state = rememberTimePickerState(start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), is24Hour = true)
            ZolieAlertDialog(
                onDismissRequest = { step = null },
                containerColor = colors.surfaceDefault,
                title = { Text(stringResource(R.string.feed_event_timezone), style = MaterialTheme.typography.titleSmall) },
                text = { TimePicker(state) },
                confirmButton = {
                    TextButton(onClick = {
                        day?.let { onChange(phnomPenhMillis(it, state.hour, state.minute)) }
                        step = null
                    }) { Text(stringResource(R.string.action_done)) }
                },
                dismissButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.action_cancel)) } }
            )
        }
    }
}
