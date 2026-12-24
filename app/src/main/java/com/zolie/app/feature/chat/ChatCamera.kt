package com.zolie.app.feature.chat

import com.zolie.app.core.ui.HoldInAppBanners
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.util.Log
import android.view.OrientationEventListener
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.feed.rememberSimplePlayer
import com.zolie.app.feature.media.PickedVideo
import com.zolie.app.feature.media.VIDEO_MAX_BYTES
import com.zolie.app.feature.media.VideoProblem
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.problemFor
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay

/** A photo or video just taken, or picked from the gallery. */
internal data class Capture(val uri: String, val isVideo: Boolean) {
    companion object {
        fun picked(context: Context, uri: Uri) =
            Capture(uri.toString(), isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true)
    }
}

/** The camera inside a chat. With [initial], a file from the gallery, it opens on the preview straight away. */
@Composable
internal fun ChatCamera(
    initial: Capture?,
    inspect: suspend (String) -> PickedVideo?,
    forget: (String) -> Unit,
    onSendPhoto: (String) -> Unit,
    onSendVideo: (String, PickedVideo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var capture by remember { mutableStateOf(initial) }
    HoldInAppBanners()

    // Turning the phone would restart the screen and lose the recording. The pictures still turn with the phone.
    DisposableEffect(context) {
        val activity = context.findActivity()
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose { if (before != null) activity.requestedOrientation = before }
    }

    fun back() {
        val current = capture
        when {
            current == null -> onDismiss()
            current == initial -> onDismiss()
            else -> {
                forget(current.uri)
                capture = null
            }
        }
    }

    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val current = capture
            if (current == null) {
                CameraView(onCaptured = { capture = it }, onClose = onDismiss, forget = forget)
            } else {
                CapturePreview(
                    capture = current,
                    fromGallery = current == initial,
                    inspect = inspect,
                    onBack = ::back,
                    onSend = { video ->
                        if (current.isVideo) video?.let { onSendVideo(current.uri, it) } else onSendPhoto(current.uri)
                        onDismiss()
                    }
                )
            }
        }
    }
}

private enum class CameraNotice(val text: Int) {
    HOLD_LONGER(R.string.chat_camera_hold_longer),
    FAILED(R.string.chat_camera_capture_failed)
}

@Composable
private fun CameraView(onCaptured: (Capture) -> Unit, onClose: () -> Unit, forget: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val session = remember(owner) { CameraSession(context, owner, onCaptured, forget) }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var hasSound by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }
    val microphone = rememberPermissionGate(ChatPermission.MICROPHONE)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onCaptured(Capture.picked(context, uri))
    }

    LaunchedEffect(session, session.isFront) { session.bind(previewView) }
    LifecycleResumeEffect(session) {
        hasSound = context.hasPermission(Manifest.permission.RECORD_AUDIO)
        onPauseOrDispose { session.stopRecording() }
    }
    DisposableEffect(session) {
        val turned = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) = session.turn(degrees)
        }
        turned.enable()
        onDispose {
            turned.disable()
            session.close()
        }
    }
    LaunchedEffect(session.notice) {
        if (session.notice != null) {
            delay(NOTICE_MS)
            session.notice = null
        }
    }
    LaunchedEffect(session.isRecording) { if (session.isRecording) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    BackHandler(enabled = session.isRecording) { session.discardRecording() }
    KeepScreenOn(true)
    PermissionSheet(microphone) { hasSound = true }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (session.hasFailed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg),
                modifier = Modifier.align(Alignment.Center).padding(ZolieSpacing.xxl)
            ) {
                Text(stringResource(R.string.chat_camera_unavailable), style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(ZolieSpacing.sm)
        ) {
            if (session.isRecording) {
                Box(Modifier.size(48.dp))
                Text(
                    ChatMediaRules.clock(session.elapsedMs),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.background(ZolieTheme.colors.statusError, CircleShape).padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)
                )
                Box(Modifier.size(48.dp))
            } else {
                CameraButton(Icons.Rounded.Close, R.string.chat_action_close, onClick = onClose)
                if (session.hasFlash) {
                    CameraButton(
                        if (session.isFlashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        if (session.isFlashOn) R.string.chat_camera_flash_off else R.string.chat_camera_flash_on,
                        onClick = session::toggleFlash
                    )
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = ZolieSpacing.xl)
        ) {
            if (!hasSound) {
                Surface(onClick = microphone::ask, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), contentColor = Color.White) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                        modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = 14.dp)
                    ) {
                        Icon(Icons.Rounded.MicOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.chat_camera_no_sound), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text(
                stringResource(session.notice?.text ?: R.string.chat_camera_hint),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .graphicsLayer { alpha = if (session.isRecording && session.notice == null) 0f else 1f }
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)
            )
            Row(horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (session.isRecording) {
                    Box(Modifier.size(48.dp))
                } else {
                    CameraButton(Icons.Rounded.PhotoLibrary, R.string.chat_camera_gallery) {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }
                }
                Shutter(session, withSound = { hasSound })
                if (session.isRecording || !session.canFlip) {
                    Box(Modifier.size(48.dp))
                } else {
                    CameraButton(Icons.Rounded.Cameraswitch, R.string.chat_camera_flip, onClick = session::flip)
                }
            }
        }
    }
}

@Composable
private fun CameraButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.35f), CircleShape)) {
        Icon(icon, contentDescription = stringResource(label), tint = Color.White)
    }
}

/** Follows the finger of [down] until it is lifted. [onMove] gets how far up it went, in dp. */
private suspend fun AwaitPointerEventScope.untilUp(down: PointerInputChange, onMove: (Float) -> Unit = {}) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return
        if (!change.pressed) return
        change.consume()
        onMove((down.position.y - change.position.y).toDp().value)
    }
}

/** Tap for a photo, hold for a video. While holding, sliding up zooms in. */
@Composable
private fun Shutter(session: CameraSession, withSound: () -> Boolean) {
    val photo = stringResource(R.string.chat_camera_take_photo)
    val video = stringResource(R.string.chat_camera_record_video)
    val stop = stringResource(R.string.chat_camera_stop_video)
    val recordingColor = ZolieTheme.colors.statusError
    val inner by animateFloatAsState(if (session.isRecording) 0.55f else 0.82f, label = "shutter")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(84.dp)
            .semantics {
                role = Role.Button
                contentDescription = if (session.isRecording) stop else photo
                onClick {
                    if (session.isRecording) session.stopRecording() else session.takePhoto()
                    true
                }
                if (!session.isRecording) {
                    customActions = listOf(CustomAccessibilityAction(video) {
                        session.startRecording(withSound())
                        true
                    })
                }
            }
            .pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    if (session.isRecording) {
                        // Started through a screen reader: a touch ends it.
                        session.stopRecording()
                        return@awaitEachGesture
                    }
                    var tapped = false
                    withTimeoutOrNull(HOLD_MS) {
                        untilUp(down)
                        tapped = true
                    }
                    if (tapped) {
                        session.takePhoto()
                    } else {
                        session.startRecording(withSound())
                        try {
                            untilUp(down) { up -> session.zoom((up - ZOOM_START_DP) / ZOOM_DP) }
                        } finally {
                            session.stopRecording()
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            drawCircle(Color.White.copy(alpha = if (session.isRecording) 0.35f else 1f), radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
            drawCircle(if (session.isRecording) recordingColor else Color.White, radius = size.minDimension / 2 * inner)
            if (session.isRecording) {
                drawArc(
                    color = recordingColor,
                    startAngle = -90f,
                    sweepAngle = 360f * (session.elapsedMs / ChatMediaRules.VIDEO_RECORD_MS.toFloat()).coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        if (session.isTakingPhoto) CircularProgressIndicator(color = ZolieTheme.colors.brandPrimary)
    }
}

@Composable
private fun CapturePreview(
    capture: Capture,
    fromGallery: Boolean,
    inspect: suspend (String) -> PickedVideo?,
    onBack: () -> Unit,
    onSend: (PickedVideo?) -> Unit
) {
    var video by remember(capture) { mutableStateOf<PickedVideo?>(null) }
    var problem by remember(capture) { mutableStateOf<VideoProblem?>(null) }
    if (capture.isVideo) {
        LaunchedEffect(capture) {
            val found = inspect(capture.uri)
            problem = if (found == null) VideoProblem.UNREADABLE else found.problemFor(VideoPurpose.CHAT)
            video = found
        }
    }
    val ready = !capture.isVideo || (video != null && problem == null)
    Box(Modifier.fillMaxSize()) {
        if (capture.isVideo) {
            val player = rememberSimplePlayer(capture.uri)
            LaunchedEffect(player, player.completions) { player.play() }
            KeepScreenOn(player.isPlaying)
            VideoSoundFocus(player.isPlaying && !player.isMuted)
            VideoFrame(player, posterUrl = null, modifier = Modifier.fillMaxSize())
            MuteButton(
                player,
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(ZolieSpacing.sm)
                    .background(Color.Black.copy(alpha = 0.35f), CircleShape)
            )
        } else {
            AsyncImage(
                model = capture.uri,
                contentDescription = stringResource(R.string.chat_preview_photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(Modifier.statusBarsPadding().padding(ZolieSpacing.sm)) { CameraButton(Icons.Rounded.Close, R.string.chat_action_close, onClick = onBack) }
        Column(
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(ZolieSpacing.lg)
        ) {
            problem?.let {
                Text(
                    stringResource(it.messageResId),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
                        .padding(ZolieSpacing.md)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                ZolieButton(
                    text = stringResource(if (fromGallery) R.string.chat_action_cancel else R.string.chat_camera_retake),
                    onClick = onBack,
                    style = ZolieButtonStyle.Tonal,
                    modifier = Modifier.weight(1f)
                )
                ZolieButton(
                    text = stringResource(R.string.chat_send),
                    onClick = { onSend(video) },
                    enabled = ready,
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** The camera itself: preview, photos and videos up to the chat's limits. */
@Stable
private class CameraSession(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val onCaptured: (Capture) -> Unit,
    private val forget: (String) -> Unit
) {
    var isFront by mutableStateOf(false)
        private set
    var hasFlash by mutableStateOf(false)
        private set

    /** Some phones and tablets have only one camera. */
    var canFlip by mutableStateOf(false)
        private set
    var isFlashOn by mutableStateOf(false)
        private set
    var hasFailed by mutableStateOf(false)
        private set
    var isRecording by mutableStateOf(false)
        private set
    var isTakingPhoto by mutableStateOf(false)
        private set
    var elapsedMs by mutableLongStateOf(0L)
        private set
    var notice by mutableStateOf<CameraNotice?>(null)

    private val main = ContextCompat.getMainExecutor(context)
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var isClosed = false
    private var discard = false
    private var recording: Recording? = null
    private val preview = Preview.Builder().build()
    private val photos = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    private val videos = VideoCapture.Builder(
        Recorder.Builder()
            .setQualitySelector(
                QualitySelector.fromOrderedList(listOf(Quality.HD, Quality.SD), FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))
            )
            .setTargetVideoEncodingBitRate(ChatMediaRules.VIDEO_BIT_RATE)
            .build()
    ).setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).build()

    suspend fun bind(view: PreviewView) {
        try {
            val cameras = ProcessCameraProvider.awaitInstance(context).also { provider = it }
            if (isClosed) return
            canFlip = cameras.hasCamera(selector(true)) && cameras.hasCamera(selector(false))
            if (!cameras.hasCamera(selector(isFront))) isFront = !isFront
            val wanted = selector(isFront)
            cameras.unbindAll()
            preview.surfaceProvider = view.surfaceProvider
            val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(photos).addUseCase(videos).build()
            camera = cameras.bindToLifecycle(owner, wanted, group)
            hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
            hasFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "The camera can't be used", e)
            hasFailed = true
        }
    }

    fun flip() {
        if (!isRecording && !isTakingPhoto) isFront = !isFront
    }

    fun toggleFlash() {
        isFlashOn = !isFlashOn
        photos.flashMode = if (isFlashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    fun zoom(amount: Float) {
        camera?.cameraControl?.setLinearZoom(amount.coerceIn(0f, 1f))
    }

    /** The screen stays upright, so a phone held sideways is told to the camera here. */
    fun turn(degrees: Int) {
        if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN || isRecording) return
        val rotation = when (degrees) {
            in 45 until 135 -> Surface.ROTATION_270
            in 135 until 225 -> Surface.ROTATION_180
            in 225 until 315 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        photos.targetRotation = rotation
        videos.targetRotation = rotation
    }

    fun takePhoto() {
        if (camera == null || isTakingPhoto || isRecording) return
        isTakingPhoto = true
        val file = ChatFiles.create(context, "jpg")
        val uri = Uri.fromFile(file).toString()
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = isFront }
        val options = ImageCapture.OutputFileOptions.Builder(file).setMetadata(metadata).build()
        photos.takePicture(options, main, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                isTakingPhoto = false
                if (isClosed) forget(uri) else onCaptured(Capture(uri, isVideo = false))
            }

            override fun onError(exception: ImageCaptureException) {
                Log.w(TAG, "No photo", exception)
                isTakingPhoto = false
                forget(uri)
                notice = CameraNotice.FAILED
            }
        })
    }

    @SuppressLint("MissingPermission") // [withSound] is only true with the permission.
    fun startRecording(withSound: Boolean) {
        val current = camera
        if (current == null || isRecording || recording != null || isTakingPhoto) return
        val file = ChatFiles.create(context, "mp4")
        val uri = Uri.fromFile(file).toString()
        val options = FileOutputOptions.Builder(file)
            .setDurationLimitMillis(ChatMediaRules.VIDEO_RECORD_MS)
            .setFileSizeLimit(VIDEO_MAX_BYTES - SIZE_MARGIN)
            .build()
        discard = false
        elapsedMs = 0
        notice = null
        isRecording = true
        if (isFlashOn && hasFlash) current.cameraControl.enableTorch(true)
        try {
            recording = videos.output.prepareRecording(context, options)
                .apply { if (withSound) withAudioEnabled() }
                .start(main) { event ->
                    when (event) {
                        is VideoRecordEvent.Status -> elapsedMs = event.recordingStats.recordedDurationNanos / 1_000_000
                        is VideoRecordEvent.Finalize -> finished(event, uri, hasContent = file.length() > 0)
                        else -> Unit
                    }
                }
        } catch (e: RuntimeException) {
            Log.w(TAG, "No video", e)
            isRecording = false
            current.cameraControl.enableTorch(false)
            forget(uri)
            notice = CameraNotice.FAILED
        }
    }

    fun stopRecording() {
        recording?.stop()
    }

    fun discardRecording() {
        discard = true
        stopRecording()
    }

    fun close() {
        isClosed = true
        discardRecording()
        provider?.unbind(preview, photos, videos)
    }

    private fun finished(event: VideoRecordEvent.Finalize, uri: String, hasContent: Boolean) {
        recording = null
        isRecording = false
        camera?.cameraControl?.enableTorch(false)
        camera?.cameraControl?.setLinearZoom(0f)
        val usable = hasContent && event.error in USABLE
        when {
            usable && !discard && !isClosed -> onCaptured(Capture(uri, isVideo = true))
            else -> {
                forget(uri)
                if (!discard && !isClosed) {
                    Log.w(TAG, "No video: ${event.error}", event.cause)
                    notice = if (event.error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA) CameraNotice.HOLD_LONGER else CameraNotice.FAILED
                }
            }
        }
    }

    private fun selector(front: Boolean) = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA

    private companion object {
        const val TAG = "ChatCamera"
        const val SIZE_MARGIN = 1024L * 1024

        /** Reaching a limit, or the app going to the background, still leaves a complete video. */
        val USABLE = setOf(
            VideoRecordEvent.Finalize.ERROR_NONE,
            VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
            VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
            VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
        )
    }
}

private const val HOLD_MS = 300L
private const val NOTICE_MS = 2_500L
private const val ZOOM_START_DP = 40f
private const val ZOOM_DP = 240f
