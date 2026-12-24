package com.zolie.app.feature.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.DataExportDto
import com.zolie.app.core.network.dto.DataExportStatusValues
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.home.RelativeTimeFormatter
import com.zolie.app.feature.people.ConfirmDialog
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.formatDateTime
import com.zolie.app.feature.people.openWebLink
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val DataExportDto.isPreparing: Boolean
    get() = status == DataExportStatusValues.QUEUED || status == DataExportStatusValues.RUNNING

class DataExportViewModel(
    private val repository: SafetyRepository,
    private val now: () -> Long = System::currentTimeMillis
) : PeopleViewModel() {
    var state by mutableStateOf<UiState<DataExportDto>>(UiState.Loading)
        private set
    var isRequesting by mutableStateOf(false)
        private set
    private var pollJob: Job? = null

    init {
        load()
    }

    fun load() {
        state = UiState.Loading
        viewModelScope.launch {
            when (val result = repository.dataExport()) {
                is ApiResult.Success -> show(result.data)
                is ApiResult.Failure -> state = UiState.Error(result.error)
            }
        }
    }

    fun canRequest(export: DataExportDto): Boolean {
        val next = export.nextAllowedAt?.let(RelativeTimeFormatter::parseIsoMillis)
        return !export.isPreparing && (next == null || next <= now())
    }

    fun request() {
        if (isRequesting) return
        isRequesting = true
        viewModelScope.launch {
            when (val result = repository.requestDataExport()) {
                is ApiResult.Success -> show(result.data)
                is ApiResult.Failure -> showError(result.error)
            }
            isRequesting = false
        }
    }

    private fun show(export: DataExportDto) {
        state = UiState.Content(export)
        pollJob?.cancel()
        if (!export.isPreparing) return
        pollJob = viewModelScope.launch {
            while (true) {
                delay(POLL_MS)
                // A missed check is tried again on the next round.
                val latest = (repository.dataExport() as? ApiResult.Success)?.data ?: continue
                state = UiState.Content(latest)
                if (!latest.isPreparing) return@launch
            }
        }
    }

    private companion object {
        const val POLL_MS = 10_000L
    }
}

@Composable
fun DataExportScreen(container: AppContainer, onBack: () -> Unit) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val host = LocalPeopleHost.current
    val viewModel = viewModel { DataExportViewModel(container.safetyRepository()) }
    MessageEffect(viewModel)
    PeopleScaffold(title = stringResource(R.string.people_export_title), onBack = onBack) {
        ZolieStateContent(viewModel.state, onRetry = viewModel::load, loading = { UserRowsSkeleton(count = 2) }) { export ->
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
            ) {
                Text(
                    stringResource(R.string.people_export_body), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary
                )
                val url = export.downloadUrl
                val ready = export.status == DataExportStatusValues.READY && url != null
                val status = when {
                    export.isPreparing -> stringResource(R.string.people_export_preparing)
                    ready -> stringResource(R.string.people_export_ready, formatDateTime(export.expiresAt))
                    export.status == DataExportStatusValues.FAILED -> stringResource(R.string.people_export_failed)
                    export.status == DataExportStatusValues.EXPIRED -> stringResource(R.string.people_export_expired)
                    else -> null
                }
                if (status != null) {
                    Text(
                        status, style = MaterialTheme.typography.titleSmall,
                        color = if (export.status == DataExportStatusValues.FAILED) colors.statusError else colors.textPrimary
                    )
                }
                if (export.isPreparing) {
                    LinearProgressIndicator(color = colors.brandPrimary, modifier = Modifier.fillMaxWidth())
                }
                if (ready && url != null) {
                    val size = export.sizeBytes?.let { " (${Formatter.formatShortFileSize(context, it)})" }.orEmpty()
                    val noApp = stringResource(R.string.people_link_no_app)
                    ZolieButton(
                        stringResource(R.string.people_export_download) + size,
                        onClick = { if (!context.openWebLink(url)) host.showMessage(noApp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!export.isPreparing) {
                    ZolieButton(
                        stringResource(R.string.people_export_request),
                        onClick = viewModel::request,
                        enabled = viewModel.canRequest(export),
                        loading = viewModel.isRequesting,
                        style = if (ready) ZolieButtonStyle.Tonal else ZolieButtonStyle.Primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!viewModel.canRequest(export)) {
                        Text(
                            stringResource(R.string.people_export_next, formatDateTime(export.nextAllowedAt)),
                            style = MaterialTheme.typography.bodySmall, color = colors.textTertiary
                        )
                    }
                }
            }
        }
    }
}

// Deactivate

class DeactivateViewModel(private val repository: SafetyRepository) : PeopleViewModel() {
    var isWorking by mutableStateOf(false)
        private set

    fun deactivate(onDone: () -> Unit) {
        if (isWorking) return
        isWorking = true
        viewModelScope.launch {
            when (val result = repository.deactivate()) {
                is ApiResult.Success -> onDone()
                is ApiResult.Failure -> {
                    showError(result.error)
                    isWorking = false
                }
            }
        }
    }
}

@Composable
fun DeactivateScreen(container: AppContainer, onBack: () -> Unit, onDeactivated: () -> Unit) {
    val colors = ZolieTheme.colors
    val viewModel = viewModel { DeactivateViewModel(container.safetyRepository()) }
    MessageEffect(viewModel)
    var confirm by rememberSaveable { mutableStateOf(false) }
    PeopleScaffold(title = stringResource(R.string.people_deactivate), onBack = onBack) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
        ) {
            Text(
                stringResource(R.string.people_deactivate_heading), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary
            )
            Text(
                stringResource(R.string.people_deactivate_body), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary
            )
            ZolieButton(
                stringResource(R.string.people_deactivate),
                onClick = { confirm = true },
                loading = viewModel.isWorking,
                style = ZolieButtonStyle.Destructive,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(R.string.people_deactivate_confirm),
            body = stringResource(R.string.people_deactivate_confirm_body),
            confirmLabel = stringResource(R.string.people_deactivate_action),
            onConfirm = { viewModel.deactivate(onDeactivated) },
            onDismiss = { confirm = false }
        )
    }
}
