package com.zolie.app.feature.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.feed.feedMessage

/** One line per clip, post or story still on its way. */
@Composable
fun UploadBanner(jobs: List<PublishJob>, onRetry: (String) -> Unit, onDismiss: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Column(modifier.fillMaxWidth().background(colors.surfaceDefault)) {
        jobs.forEach { job -> UploadRow(job, { onRetry(job.id) }, { onDismiss(job.id) }) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UploadRow(job: PublishJob, onRetry: () -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val stage = job.stage
    val failed = stage as? PublishStage.Failed
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = ZolieSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f).padding(vertical = ZolieSpacing.xs)
                    .then(if (failed != null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            ) {
                Text(
                    stringResource(
                        when {
                            failed != null -> R.string.video_banner_failed
                            stage is PublishStage.Uploading -> R.string.video_banner_uploading
                            job.kind == PublishKind.CLIP -> R.string.people_processing
                            else -> R.string.video_banner_finishing
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (failed != null) {
                    Text(
                        failed.error.feedMessage(LocalContext.current),
                        style = MaterialTheme.typography.bodySmall, color = colors.statusError
                    )
                }
            }
            if (stage is PublishStage.Uploading) {
                Text(
                    stringResource(R.string.video_percent, percent(stage.progress)),
                    style = MaterialTheme.typography.labelLarge, color = colors.textSecondary
                )
            }
            if (failed != null && !failed.error.isVideoRefused) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry), color = colors.brandPrimary) }
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    ZolieIcons.Close,
                    contentDescription = stringResource(
                        when (stage) {
                            is PublishStage.Uploading -> R.string.video_banner_cancel
                            PublishStage.Finishing -> R.string.video_banner_hide
                            is PublishStage.Failed -> R.string.video_banner_discard
                        }
                    ),
                    tint = colors.iconInactive
                )
            }
        }
        when (stage) {
            is PublishStage.Uploading -> LinearWavyProgressIndicator(
                progress = { stage.progress }, color = colors.brandPrimary, trackColor = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            )
            PublishStage.Finishing -> LinearWavyProgressIndicator(
                color = colors.brandPrimary, trackColor = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()
            )
            is PublishStage.Failed -> Unit
        }
    }
}
