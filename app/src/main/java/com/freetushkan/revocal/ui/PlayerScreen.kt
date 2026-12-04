package com.freetushkan.revocal.ui

import com.freetushkan.revocal.R

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.freetushkan.revocal.audio.AiProcessingStats
import com.freetushkan.revocal.audio.AiSeparationPreview
import com.freetushkan.revocal.audio.AiSeparationSettings
import com.freetushkan.revocal.audio.AiSeparationVariant
import com.freetushkan.revocal.audio.AiVocalRemover
import com.freetushkan.revocal.audio.AudioExporter
import com.freetushkan.revocal.audio.PlayerController
import com.freetushkan.revocal.data.AppLanguage
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Offers three paths: untouched audio, lightweight live center cancellation, and
 * offline UVR neural source separation. The original source is never modified.
 */
@UnstableApi
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    language: AppLanguage,
    title: String,
    uri: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val controller = remember { PlayerController(context) }

    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var loopStartMs by remember { mutableIntStateOf(0) }
    var loopEndMs by remember { mutableIntStateOf(0) }
    var pitchHalves by remember { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableStateOf(PlaybackMode.LIVE) }
    var reductionIntensity by remember { mutableFloatStateOf(1f) }
    var aiProcessing by remember { mutableStateOf(false) }
    var aiCancelRequested by remember { mutableStateOf(false) }
    var aiProcessingStartedAtMs by remember { mutableLongStateOf(0L) }
    var aiPreviewMusicFile by remember { mutableStateOf<File?>(null) }
    var aiPreviewVocalsFile by remember { mutableStateOf<File?>(null) }
    var aiPreviewDurationMs by remember { mutableIntStateOf(0) }
    var aiPreviewActive by remember { mutableStateOf(false) }
    var aiPreviewWantsPlayback by remember { mutableStateOf(false) }
    var aiJob by remember { mutableStateOf<Job?>(null) }
    var aiReturnMode by remember { mutableStateOf(PlaybackMode.LIVE) }
    var aiOutputSettingsKey by remember { mutableStateOf<String?>(null) }
    var aiOutputSettings by remember { mutableStateOf<AiSeparationSettings?>(null) }
    var aiProcessingSettings by remember { mutableStateOf<AiSeparationSettings?>(null) }
    var aiProfileSelectedDuringProcessing by remember { mutableStateOf(false) }
    var restoreSavedAiProfileOnEntry by remember { mutableStateOf(false) }
    var aiAdvancedSettingsExpanded by remember { mutableStateOf(false) }
    var aiSessionProcessingStats by remember { mutableStateOf<AiProcessingStats?>(null) }
    var aiOverlapSeconds by remember {
        mutableFloatStateOf(AiVocalRemover.DEFAULT_OVERLAP_SECONDS)
    }
    var aiWindowSeconds by remember {
        mutableIntStateOf(AiVocalRemover.DEFAULT_WINDOW_SECONDS)
    }
    var aiCachedVariants by remember { mutableStateOf<List<AiSeparationVariant>>(emptyList()) }
    var aiProgress by remember { mutableFloatStateOf(0f) }
    var aiEtaSeconds by remember { mutableLongStateOf(-1L) }
    var aiThreadCount by remember { mutableIntStateOf(0) }
    var aiEtaDeadlineMs by remember { mutableLongStateOf(0L) }
    var aiLastProgressAtMs by remember { mutableLongStateOf(0L) }
    var aiLastProgress by remember { mutableFloatStateOf(0f) }
    var aiSmoothedProgressRate by remember { mutableFloatStateOf(0f) }
    var aiLastDownloadAtMs by remember { mutableLongStateOf(0L) }
    var aiLastDownloadedBytes by remember { mutableLongStateOf(0L) }
    var aiSmoothedDownloadRate by remember { mutableFloatStateOf(0f) }
    var aiDownloadingModel by remember { mutableStateOf(false) }
    var aiDownloadedBytes by remember { mutableLongStateOf(0L) }
    var aiDownloadTotal by remember { mutableLongStateOf(AiVocalRemover.MODEL_SIZE_BYTES) }
    var aiWaitingForNetwork by remember { mutableStateOf(false) }
    var showAiDownloadConfirmation by remember { mutableStateOf(false) }
    var showDeleteAiConfirmation by remember { mutableStateOf(false) }
    var aiOutputFile by remember { mutableStateOf<File?>(null) }
    var aiVocalOutputFile by remember { mutableStateOf<File?>(null) }
    var musicIntensity by remember { mutableFloatStateOf(1f) }
    var vocalsIntensity by remember { mutableFloatStateOf(0f) }
    var aiMessage by remember { mutableStateOf<String?>(null) }
    var exportInProgress by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }

    val aiProfilePreferences = remember(context) {
        context.getSharedPreferences("ai_profile_selection", Context.MODE_PRIVATE)
    }

    fun rememberAiProfileSelection(settings: AiSeparationSettings) {
        aiProfilePreferences.edit()
            .putString("last-profile:$uri", AiVocalRemover.settingsKey(settings))
            .apply()
    }

    val suggestedOutputName = remember(title) {
        AudioExporter.suggestedFileName(title)
    }
    val suggestedAiMixName = remember(title) {
        title.substringBeforeLast('.', title) + "_AI_mix.m4a"
    }

    fun currentAiSettings(): AiSeparationSettings =
        AiVocalRemover.normalizeSettings(
            AiSeparationSettings(
                overlapSeconds = aiOverlapSeconds,
                windowSeconds = aiWindowSeconds,
            ),
        )

    fun resetAiEstimate() {
        aiEtaSeconds = -1L
        aiEtaDeadlineMs = 0L
        aiLastProgressAtMs = 0L
        aiLastProgress = 0f
        aiSmoothedProgressRate = 0f
        aiLastDownloadAtMs = 0L
        aiLastDownloadedBytes = 0L
        aiSmoothedDownloadRate = 0f
    }

    fun updateAiProgressEstimate(progress: Float) {
        val safeProgress = progress.coerceIn(0f, 1f)
        val now = SystemClock.elapsedRealtime()
        val elapsedMs = now - aiLastProgressAtMs
        val delta = safeProgress - aiLastProgress
        if (aiLastProgressAtMs > 0L && elapsedMs >= 250L && delta > 0.0005f) {
            val instantRate = delta * 1_000f / elapsedMs.toFloat()
            aiSmoothedProgressRate = if (aiSmoothedProgressRate <= 0f) {
                instantRate
            } else {
                aiSmoothedProgressRate * 0.78f + instantRate * 0.22f
            }
            if (aiSmoothedProgressRate > 0f) {
                val remaining = (1f - safeProgress) / aiSmoothedProgressRate
                aiEtaDeadlineMs = now + (remaining * 1_000f).toLong()
            }
        }
        aiLastProgress = maxOf(aiLastProgress, safeProgress)
        aiLastProgressAtMs = now
    }

    fun updateAiDownloadEstimate(downloaded: Long, total: Long, waiting: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (waiting) {
            aiEtaSeconds = -1L
            aiEtaDeadlineMs = 0L
            aiLastDownloadAtMs = now
            aiLastDownloadedBytes = downloaded
            return
        }
        val elapsedMs = now - aiLastDownloadAtMs
        val deltaBytes = downloaded - aiLastDownloadedBytes
        if (aiLastDownloadAtMs > 0L && elapsedMs >= 250L && deltaBytes > 0L) {
            val instantRate = deltaBytes * 1_000f / elapsedMs.toFloat()
            aiSmoothedDownloadRate = if (aiSmoothedDownloadRate <= 0f) {
                instantRate
            } else {
                aiSmoothedDownloadRate * 0.78f + instantRate * 0.22f
            }
            if (aiSmoothedDownloadRate > 0f) {
                val remaining = (total - downloaded).coerceAtLeast(0L) / aiSmoothedDownloadRate
                aiEtaDeadlineMs = now + (remaining * 1_000f).toLong()
            }
        }
        aiLastDownloadAtMs = now
        aiLastDownloadedBytes = downloaded
    }

    suspend fun createCurrentExportFile(outputDirectory: File): File {
        outputDirectory.mkdirs()
        if (selectedMode == PlaybackMode.AI) {
            val musicFile = aiOutputFile?.takeIf { it.isFile }
                ?: throw IllegalStateException("Run AI separation before exporting the mixed track.")
            val vocalsFile = aiVocalOutputFile?.takeIf { it.isFile }
                ?: throw IllegalStateException("The saved AI vocal stem is unavailable.")
            return AudioExporter.exportAiMixToFile(
                context = context,
                musicUri = Uri.fromFile(musicFile),
                vocalsUri = Uri.fromFile(vocalsFile),
                musicGain = musicIntensity,
                vocalsGain = vocalsIntensity,
                pitchHalves = pitchHalves,
                outputDirectory = outputDirectory,
            )
        }

        val encoded = AudioExporter.exportToFile(
            context = context,
            sourceUri = Uri.parse(uri),
            inputName = title,
            intensity = if (selectedMode == PlaybackMode.LIVE) reductionIntensity else 0f,
            pitchHalves = pitchHalves,
            bitrateSourceUri = Uri.parse(uri),
        )
        if (encoded.parentFile?.canonicalFile == outputDirectory.canonicalFile) return encoded
        val copied = File.createTempFile(
            "ReVocal_Processed_",
            "." + encoded.extension,
            outputDirectory,
        )
        try {
            withContext(Dispatchers.IO) {
                encoded.copyTo(copied, overwrite = true)
            }
        } catch (error: Exception) {
            copied.delete()
            throw error
        } finally {
            encoded.delete()
        }
        return copied
    }

    fun shareCurrentAudio() {
        if (exportInProgress || aiProcessing) return
        scope.launch {
            exportInProgress = true
            exportMessage = null
            try {
                val shareDirectory = File(context.cacheDir, "ai-share").apply { mkdirs() }
                shareDirectory.listFiles()?.forEach { oldFile ->
                    if (System.currentTimeMillis() - oldFile.lastModified() > SHARE_FILE_MAX_AGE_MS) {
                        oldFile.delete()
                    }
                }
                val sharedFile = createCurrentExportFile(shareDirectory)
                val shareUri = FileProvider.getUriForFile(
                    context,
                    context.packageName + ".fileprovider",
                    sharedFile,
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/*"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    clipData = ClipData.newUri(
                        context.contentResolver,
                        if (selectedMode == PlaybackMode.AI) "Mixed AI track" else "Processed audio",
                        shareUri,
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(
                    sendIntent,
                    context.getString(if (selectedMode == PlaybackMode.AI) R.string.share_mixed_ai_track else R.string.share_processed_audio),
                )
                context.startActivity(chooser)
                exportMessage = context.getString(R.string.audio_ready_to_share)
            } catch (error: Exception) {
                val details = error.localizedMessage ?: error.javaClass.simpleName
                exportMessage = context.getString(R.string.share_audio_error, details)
            } finally {
                // Keep the shared file available until the receiving app opens it.
                exportInProgress = false
            }
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/*")
    ) { destinationUri ->
        if (destinationUri != null) {
            scope.launch {
                exportInProgress = true
                exportMessage = null
                var tempFile: File? = null
                try {
                    tempFile = createCurrentExportFile(context.cacheDir)
                    val fileToCopy = tempFile
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(
                            destinationUri,
                            "wt",
                        ) ?: throw IllegalStateException("Could not open the destination file.")
                        output.use { stream ->
                            fileToCopy.inputStream().use { input ->
                                input.copyTo(stream)
                            }
                        }
                    }
                    exportMessage = context.getString(R.string.processed_copy_saved_as, tempFile.extension)
                } catch (error: Exception) {
                    val details = error.localizedMessage ?: error.javaClass.simpleName
                    exportMessage = context.getString(R.string.export_failed, details)
                } finally {
                    tempFile?.delete()
                    exportInProgress = false
                }
            }
        }
    }

    fun syncPlaybackTimeline() {
        val previousDuration = durationMs
        val previousStart = loopStartMs
        val previousEnd = loopEndMs.takeIf { it > 0 } ?: previousDuration
        val nextDuration = controller.durationMs.coerceAtLeast(0)
        durationMs = nextDuration
        if (nextDuration > 0) {
            val minimumSpan = minOf(MIN_PLAYBACK_LOOP_MS, nextDuration)
            val startIsPinned = previousStart <= 0
            val endIsPinned = previousDuration <= 0 || previousEnd >= previousDuration
            val requestedStart = if (startIsPinned) 0 else previousStart.coerceIn(0, nextDuration)
            val requestedEnd = if (endIsPinned) nextDuration else previousEnd.coerceIn(0, nextDuration)
            var nextStart = requestedStart.coerceIn(0, (nextDuration - minimumSpan).coerceAtLeast(0))
            var nextEnd = requestedEnd.coerceIn(nextStart + minimumSpan, nextDuration)
            if (nextEnd - nextStart < minimumSpan) {
                if (startIsPinned) nextEnd = (nextStart + minimumSpan).coerceAtMost(nextDuration)
                else nextStart = (nextEnd - minimumSpan).coerceAtLeast(0)
            }
            loopStartMs = nextStart
            loopEndMs = nextEnd
            controller.setPlaybackLoopRange(nextStart, nextEnd)
        }
        val visibleEnd = loopEndMs.takeIf { it > 0 } ?: nextDuration
        positionMs = controller.positionMs.coerceIn(
            loopStartMs.coerceAtMost(visibleEnd),
            visibleEnd.coerceAtLeast(loopStartMs),
        )
        isPlaying = controller.isPlaying
    }

    LaunchedEffect(uri) {
        loopStartMs = 0
        loopEndMs = 0
        durationMs = 0
        positionMs = 0
        controller.resetPlaybackLoopRange()
        controller.open(uri) {
            syncPlaybackTimeline()
        }
    }

    LaunchedEffect(Unit) {
        var lastUiRefreshMs = 0L
        while (true) {
            controller.enforcePlaybackLoop()
            val now = SystemClock.elapsedRealtime()
            if (now - lastUiRefreshMs >= 200L) {
                if (!isSeeking) {
                    val visibleEnd = loopEndMs.takeIf { it > 0 } ?: durationMs
                    positionMs = controller.positionMs.coerceIn(
                        loopStartMs.coerceAtMost(visibleEnd),
                        visibleEnd.coerceAtLeast(loopStartMs),
                    )
                }
                isPlaying = controller.isPlaying
                lastUiRefreshMs = now
            }
            delay(PLAYBACK_LOOP_CHECK_INTERVAL_MS)
        }
    }

    LaunchedEffect(view, isPlaying, aiProcessing) {
        view.keepScreenOn = isPlaying || aiProcessing
    }

    DisposableEffect(view) {
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(aiProcessing) {
        while (aiProcessing) {
            val deadline = aiEtaDeadlineMs
            aiEtaSeconds = if (deadline > 0L) {
                ((deadline - SystemClock.elapsedRealtime()) / 1_000L).coerceAtLeast(0L)
            } else {
                -1L
            }
            delay(1_000L)
        }
        aiEtaSeconds = -1L
    }

    DisposableEffect(Unit) {
        onDispose {
            if (aiProcessing) {
                if (aiDownloadingModel) AiVocalRemover.cancelModelDownload(context)
                aiJob?.cancel()
            }
            controller.release()
        }
    }

    fun openSourceMode(mode: PlaybackMode) {
        if (mode != PlaybackMode.AI) aiSessionProcessingStats = null
        val startPosition = controller.positionMs
        val resumePlayback = controller.playWhenReady
        selectedMode = mode
        controller.setVocalReduction(
            if (mode == PlaybackMode.LIVE) reductionIntensity else 0f,
        )
        controller.open(
            uri = uri,
            startPositionMs = startPosition,
            playWhenReady = resumePlayback,
        ) {
            syncPlaybackTimeline()
        }
    }

    fun openAiStems(
        musicFile: File,
        vocalsFile: File,
        startPositionMs: Int,
        resumePlayback: Boolean,
    ) {
        controller.setStemVolumes(musicIntensity, vocalsIntensity)
        controller.openStems(
            musicUri = Uri.fromFile(musicFile).toString(),
            vocalsUri = Uri.fromFile(vocalsFile).toString(),
            startPositionMs = startPositionMs,
            playWhenReady = resumePlayback,
            onError = { error ->
                val details = error.localizedMessage ?: error.javaClass.simpleName
                aiMessage = context.getString(R.string.playback_stems_failed, details)
            },
        ) {
            syncPlaybackTimeline()
        }
    }

    fun restoreSourcePlayback(startPositionMs: Int, resumePlayback: Boolean) {
        selectedMode = aiReturnMode
        controller.setVocalReduction(
            if (aiReturnMode == PlaybackMode.LIVE) reductionIntensity else 0f,
        )
        controller.open(
            uri = uri,
            startPositionMs = startPositionMs,
            playWhenReady = resumePlayback,
        ) {
            syncPlaybackTimeline()
        }
    }

    fun startAiSeparation(skipDownloadConfirmation: Boolean = false) {
        if (aiProcessing) return

        val requestedSettings = currentAiSettings()
        val requestedSettingsKey = AiVocalRemover.settingsKey(requestedSettings)
        val cachedFiles = AiVocalRemover.findCachedOutputs(
            context,
            Uri.parse(uri),
            requestedSettings,
        )
        if (cachedFiles != null) {
            aiOutputFile = cachedFiles.music
            aiVocalOutputFile = cachedFiles.vocals
            aiOutputSettingsKey = requestedSettingsKey
            aiOutputSettings = requestedSettings
            rememberAiProfileSelection(requestedSettings)
            selectedMode = PlaybackMode.AI
            controller.setVocalReduction(0f)
            openAiStems(
                musicFile = cachedFiles.music,
                vocalsFile = cachedFiles.vocals,
                startPositionMs = controller.positionMs,
                resumePlayback = controller.playWhenReady,
            )
            return
        }

        if (!skipDownloadConfirmation &&
            AiVocalRemover.requiresModelDownloadConfirmation(context)
        ) {
            showAiDownloadConfirmation = true
            return
        }

        val startPosition = controller.positionMs
        val sourceDurationMs = durationMs
        val resumePlayback = controller.playWhenReady
        selectedMode = PlaybackMode.AI
        aiProcessing = true
        aiCancelRequested = false
        aiProcessingStartedAtMs = 0L
        aiSessionProcessingStats = null
        aiAdvancedSettingsExpanded = true
        aiThreadCount = 0
        aiProcessingSettings = requestedSettings
        aiProfileSelectedDuringProcessing = false
        aiOutputSettingsKey = requestedSettingsKey
        aiOutputSettings = requestedSettings
        aiOutputFile = null
        aiVocalOutputFile = null
        aiPreviewMusicFile = null
        aiPreviewVocalsFile = null
        aiPreviewDurationMs = 0
        aiPreviewActive = true
        aiPreviewWantsPlayback = resumePlayback
        aiDownloadingModel = !AiVocalRemover.isModelReady(context)
        aiDownloadedBytes = 0L
        aiDownloadTotal = AiVocalRemover.MODEL_SIZE_BYTES
        aiWaitingForNetwork = false
        aiProgress = 0f
        aiMessage = null
        resetAiEstimate()
        controller.pause()
        isPlaying = false

        aiJob = scope.launch {
            try {
                val separatedFiles = AiVocalRemover.separate(
                    context = context,
                    sourceUri = Uri.parse(uri),
                    settings = requestedSettings,
                    onProgress = { progress ->
                        val progressAtMs = SystemClock.elapsedRealtime()
                        scope.launch(Dispatchers.Main.immediate) {
                            if (aiProcessingStartedAtMs == 0L) {
                                aiProcessingStartedAtMs = progressAtMs
                            }
                            if (aiDownloadingModel) resetAiEstimate()
                            aiDownloadingModel = false
                            aiProgress = maxOf(aiProgress, progress.coerceIn(0f, 1f))
                            updateAiProgressEstimate(aiProgress)
                        }
                    },
                    onDownloadProgress = { downloaded, total, waiting ->
                        withContext(Dispatchers.Main) {
                            aiDownloadedBytes = downloaded
                            aiDownloadTotal = total.coerceAtLeast(AiVocalRemover.MODEL_SIZE_BYTES)
                            aiDownloadingModel = downloaded < total
                            aiWaitingForNetwork = waiting
                            updateAiDownloadEstimate(aiDownloadedBytes, aiDownloadTotal, waiting)
                        }
                    },
                    onThreadCountSelected = { threadCount ->
                        scope.launch(Dispatchers.Main.immediate) {
                            aiThreadCount = threadCount
                        }
                    },
                    onPreviewAvailable = { preview ->
                        withContext(Dispatchers.Main.immediate) {
                            aiPreviewMusicFile = preview.music
                            aiPreviewVocalsFile = preview.vocals
                            aiPreviewDurationMs = preview.durationMs
                            if (aiPreviewActive && aiOutputSettingsKey == requestedSettingsKey) {
                                val samePreview = aiOutputFile?.absolutePath == preview.music.absolutePath &&
                                    aiVocalOutputFile?.absolutePath == preview.vocals.absolutePath
                                val shouldResume = if (samePreview) controller.playWhenReady else aiPreviewWantsPlayback
                                aiPreviewWantsPlayback = shouldResume
                                aiOutputFile = preview.music
                                aiVocalOutputFile = preview.vocals
                                controller.setVocalReduction(0f)
                                val currentPosition = controller.positionMs.coerceAtMost(preview.durationMs)
                                openAiStems(
                                    musicFile = preview.music,
                                    vocalsFile = preview.vocals,
                                    startPositionMs = currentPosition,
                                    resumePlayback = shouldResume,
                                )
                            }
                        }
                    },
                )
                val computeElapsedMs = aiProcessingStartedAtMs.takeIf { it > 0L }
                    ?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(1L) }
                if (computeElapsedMs != null && sourceDurationMs > 0) {
                    aiSessionProcessingStats = AiProcessingStats(
                        elapsedMs = computeElapsedMs,
                        speedFactor = sourceDurationMs.toDouble() / computeElapsedMs.toDouble(),
                    )
                    withContext(Dispatchers.IO) {
                        AiVocalRemover.saveProcessingStats(
                            context = context,
                            sourceUri = Uri.parse(uri),
                            settings = requestedSettings,
                            elapsedMs = computeElapsedMs,
                            sourceDurationMs = sourceDurationMs,
                        )
                    }
                }
                if (aiPreviewActive && aiOutputSettingsKey == requestedSettingsKey) {
                    val finalPosition = controller.positionMs
                    val shouldResume = controller.playWhenReady
                    aiOutputFile = separatedFiles.music
                    aiVocalOutputFile = separatedFiles.vocals
                    aiOutputSettings = requestedSettings
                    controller.setVocalReduction(0f)
                    openAiStems(
                        musicFile = separatedFiles.music,
                        vocalsFile = separatedFiles.vocals,
                        startPositionMs = finalPosition,
                        resumePlayback = shouldResume,
                    )
                    aiPreviewActive = false
                    rememberAiProfileSelection(requestedSettings)
                }
                aiCachedVariants = withContext(Dispatchers.IO) {
                    AiVocalRemover.findCachedVariants(context, Uri.parse(uri))
                }
            } catch (error: CancellationException) {
                if (aiPreviewActive || !aiProfileSelectedDuringProcessing) {
                    aiOutputFile = null
                    aiVocalOutputFile = null
                    aiOutputSettingsKey = null
                    aiOutputSettings = null
                    restoreSourcePlayback(startPosition, resumePlayback)
                }
                aiPreviewActive = false
                aiMessage = context.getString(R.string.ai_processing_canceled)
            } catch (error: Exception) {
                if (aiPreviewActive || !aiProfileSelectedDuringProcessing) {
                    aiOutputFile = null
                    aiVocalOutputFile = null
                    aiOutputSettingsKey = null
                    aiOutputSettings = null
                    restoreSourcePlayback(startPosition, resumePlayback)
                }
                aiPreviewActive = false
                val details = error.localizedMessage ?: error.javaClass.simpleName
                aiMessage = context.getString(R.string.ai_separation_failed, details)
            } finally {
                aiProcessing = false
                aiCancelRequested = false
                aiDownloadingModel = false
                aiJob = null
                aiEtaSeconds = -1L
                aiThreadCount = 0
                aiProcessingStartedAtMs = 0L
                aiProcessingSettings = null
                aiProfileSelectedDuringProcessing = false
                aiPreviewActive = false
                aiPreviewWantsPlayback = false
                aiPreviewMusicFile = null
                aiPreviewVocalsFile = null
                aiPreviewDurationMs = 0
            }
        }
    }

    fun cancelAiSeparation() {
        if (!aiProcessing || aiCancelRequested) return
        aiCancelRequested = true
        if (aiDownloadingModel) {
            AiVocalRemover.cancelModelDownload(context)
        }
        aiJob?.cancel(CancellationException("Canceled by user."))
    }

    fun selectAiMode() {
        if (aiProcessing || selectedMode == PlaybackMode.AI) return

        aiReturnMode = selectedMode
        selectedMode = PlaybackMode.AI
        controller.setVocalReduction(0f)
        aiMessage = null
        aiOutputFile = null
        aiVocalOutputFile = null
        aiOutputSettingsKey = null
        aiOutputSettings = null
        aiSessionProcessingStats = null
        aiAdvancedSettingsExpanded = false
        restoreSavedAiProfileOnEntry = true
        // Cached profiles are restored by the AI-mode effect; no processing is started automatically.
    }

    fun selectCachedAiVariant(variant: AiSeparationVariant) {
        if (exportInProgress) return
        if (aiProcessing) aiProfileSelectedDuringProcessing = true
        val shouldResume = controller.playWhenReady || (aiPreviewActive && aiPreviewWantsPlayback)
        aiPreviewActive = false
        aiPreviewWantsPlayback = shouldResume
        aiOverlapSeconds = variant.settings.overlapSeconds
        aiWindowSeconds = variant.settings.windowSeconds
        aiOutputFile = variant.files.music
        aiVocalOutputFile = variant.files.vocals
        aiOutputSettingsKey = AiVocalRemover.settingsKey(variant.settings)
        aiOutputSettings = variant.settings
        rememberAiProfileSelection(variant.settings)
        selectedMode = PlaybackMode.AI
        openAiStems(
            musicFile = variant.files.music,
            vocalsFile = variant.files.vocals,
            startPositionMs = controller.positionMs,
            resumePlayback = shouldResume,
        )
    }

    fun selectProcessingAiProfile() {
        val settings = aiProcessingSettings ?: return
        if (!aiProcessing || exportInProgress) return
        aiPreviewActive = true
        aiProfileSelectedDuringProcessing = false
        aiPreviewWantsPlayback = controller.playWhenReady
        aiOverlapSeconds = settings.overlapSeconds
        aiWindowSeconds = settings.windowSeconds
        aiOutputSettings = settings
        aiOutputSettingsKey = AiVocalRemover.settingsKey(settings)
        aiOutputFile = null
        aiVocalOutputFile = null
        selectedMode = PlaybackMode.AI
        controller.setVocalReduction(0f)
        val musicFile = aiPreviewMusicFile?.takeIf { it.isFile } ?: return
        val vocalsFile = aiPreviewVocalsFile?.takeIf { it.isFile } ?: return
        aiOutputFile = musicFile
        aiVocalOutputFile = vocalsFile
        openAiStems(
            musicFile = musicFile,
            vocalsFile = vocalsFile,
            startPositionMs = controller.positionMs.coerceAtMost(aiPreviewDurationMs),
            resumePlayback = aiPreviewWantsPlayback,
        )
    }

    LaunchedEffect(uri, selectedMode, aiProcessing) {
        if (selectedMode == PlaybackMode.AI) {
            val cachedVariants = withContext(Dispatchers.IO) {
                AiVocalRemover.findCachedVariants(context, Uri.parse(uri))
            }
            aiCachedVariants = cachedVariants

            if (restoreSavedAiProfileOnEntry && !aiProcessing) {
                restoreSavedAiProfileOnEntry = false
                val rememberedKey = aiProfilePreferences.getString("last-profile:$uri", null)
                val restoredVariant = cachedVariants.firstOrNull {
                    AiVocalRemover.settingsKey(it.settings) == rememberedKey
                } ?: cachedVariants.maxByOrNull { it.files.music.lastModified() }

                if (restoredVariant != null) {
                    selectCachedAiVariant(restoredVariant)
                } else {
                    aiOutputFile = null
                    aiVocalOutputFile = null
                    aiOutputSettingsKey = null
                    aiOutputSettings = null
                }
            }
        }
    }

    if (showAiDownloadConfirmation) {
        AlertDialog(
            onDismissRequest = { showAiDownloadConfirmation = false },
            title = {
                Text(context.getString(R.string.download_ai_model_title))
            },
            text = {
                Text(
                    context.getString(R.string.download_ai_model_message),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAiDownloadConfirmation = false
                        startAiSeparation(skipDownloadConfirmation = true)
                    },
                ) {
                    Text(context.getString(R.string.download_and_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiDownloadConfirmation = false }) {
                    Text(context.getString(R.string.not_now))
                }
            },
        )
    }

    if (showDeleteAiConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteAiConfirmation = false },
            title = {
                Text(context.getString(R.string.delete_profile_title))
            },
            text = {
                Text(
                    context.getString(R.string.delete_profile_message),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAiConfirmation = false
                        val activeSettings = aiOutputSettings ?: currentAiSettings()
                        val activeKey = AiVocalRemover.settingsKey(activeSettings)
                        val deleted = AiVocalRemover.deleteCachedVariant(context, Uri.parse(uri), activeSettings)
                        if (deleted) {
                            aiCachedVariants = aiCachedVariants.filterNot {
                                AiVocalRemover.settingsKey(it.settings) == activeKey
                            }
                            aiOutputFile = null
                            aiVocalOutputFile = null
                            aiOutputSettingsKey = null
                            aiOutputSettings = null
                            aiMessage = context.getString(R.string.profile_deleted)
                            val nextProfile = aiCachedVariants.firstOrNull()
                            if (nextProfile != null) {
                                selectCachedAiVariant(nextProfile)
                            } else {
                                aiProfilePreferences.edit().remove("last-profile:$uri").apply()
                                openSourceMode(PlaybackMode.LIVE)
                            }
                        } else {
                            aiMessage = context.getString(R.string.profile_delete_failed)
                        }
                    },
                ) {
                    Text(context.getString(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAiConfirmation = false }) {
                    Text(context.getString(R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = context.getString(R.string.back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        val canControlPlayback = !exportInProgress && (
            !aiProcessing || (aiOutputFile?.isFile == true && aiVocalOutputFile?.isFile == true)
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "pitch-control") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = context.getString(R.string.pitch_shift),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PitchButton(
                                label = "−",
                                onClick = {
                                    pitchHalves = (pitchHalves - 1).coerceAtLeast(-24)
                                    controller.setPitchHalves(pitchHalves)
                                },
                            )
                            Box(
                                modifier = Modifier.width(112.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = formatPitch(pitchHalves),
                                    style = MaterialTheme.typography.displayMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            }
                            PitchButton(
                                label = "+",
                                onClick = {
                                    pitchHalves = (pitchHalves + 1).coerceAtMost(24)
                                    controller.setPitchHalves(pitchHalves)
                                },
                            )
                        }
                        if (pitchHalves != 0) {
                            TextButton(
                                onClick = {
                                    pitchHalves = 0
                                    controller.setPitchHalves(0)
                                },
                            ) {
                                Text(context.getString(R.string.reset))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            stickyHeader(key = "player-and-mode-tabs") {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Slider(
                            value = positionMs.coerceIn(
                                loopStartMs,
                                loopEndMs.coerceAtLeast(loopStartMs + 1),
                            ).toFloat(),
                            enabled = canControlPlayback && durationMs > 0,
                            onValueChange = {
                                isSeeking = true
                                positionMs = it.toInt()
                            },
                            onValueChangeFinished = {
                                controller.seekTo(positionMs)
                                positionMs = controller.positionMs
                                isSeeking = false
                            },
                            valueRange = loopStartMs.toFloat()..loopEndMs.coerceAtLeast(loopStartMs + 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatTime(positionMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formatTime(durationMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (durationMs > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = context.getString(
                                        R.string.playback_range_from,
                                        formatTime(loopStartMs),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = context.getString(
                                        R.string.playback_range_to,
                                        formatTime(loopEndMs),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            RangeSlider(
                                value = loopStartMs.toFloat()..loopEndMs.toFloat(),
                                enabled = canControlPlayback,
                                onValueChange = { proposedRange ->
                                    val minimumSpan = minOf(MIN_PLAYBACK_LOOP_MS, durationMs)
                                    var nextStart = proposedRange.start.roundToInt()
                                    var nextEnd = proposedRange.endInclusive.roundToInt()
                                    if (nextEnd - nextStart < minimumSpan) {
                                        val startMoved = abs(nextStart - loopStartMs) > abs(nextEnd - loopEndMs)
                                        if (startMoved) {
                                            nextStart = (nextEnd - minimumSpan).coerceAtLeast(0)
                                        } else {
                                            nextEnd = (nextStart + minimumSpan).coerceAtMost(durationMs)
                                        }
                                    }
                                    loopStartMs = nextStart.coerceIn(0, durationMs - minimumSpan)
                                    loopEndMs = nextEnd.coerceIn(
                                        loopStartMs + minimumSpan,
                                        durationMs,
                                    )
                                },
                                onValueChangeFinished = {
                                    controller.setPlaybackLoopRange(loopStartMs, loopEndMs)
                                    positionMs = controller.positionMs
                                },
                                valueRange = 0f..durationMs.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.secondary,
                                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(32.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { controller.skip(-5_000) },
                                enabled = canControlPlayback,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Replay5,
                                    contentDescription = context.getString(R.string.back_5_seconds),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(34.dp),
                                )
                            }

                            Surface(
                                onClick = {
                                    controller.togglePlayPause()
                                    isPlaying = controller.playWhenReady
                                    if (aiPreviewActive) {
                                        aiPreviewWantsPlayback = controller.playWhenReady
                                    }
                                },
                                enabled = canControlPlayback,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(78.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) {
                                            Icons.Default.Pause
                                        } else {
                                            Icons.Default.PlayArrow
                                        },
                                        contentDescription = if (isPlaying) {
                                            context.getString(R.string.pause)
                                        } else {
                                            context.getString(R.string.play)
                                        },
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(42.dp),
                                    )
                                }
                            }

                            IconButton(
                                onClick = { controller.skip(5_000) },
                                enabled = canControlPlayback,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forward5,
                                    contentDescription = context.getString(R.string.forward_5_seconds),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedMode == PlaybackMode.ORIGINAL,
                                enabled = !aiProcessing && !exportInProgress,
                                onClick = { openSourceMode(PlaybackMode.ORIGINAL) },
                                label = { Text(context.getString(R.string.original)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                            FilterChip(
                                selected = selectedMode == PlaybackMode.LIVE,
                                enabled = !aiProcessing && !exportInProgress,
                                onClick = { openSourceMode(PlaybackMode.LIVE) },
                                label = { Text(context.getString(R.string.suppression)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                            FilterChip(
                                selected = selectedMode == PlaybackMode.AI,
                                enabled = !aiProcessing && !exportInProgress,
                                onClick = { selectAiMode() },
                                label = { Text(context.getString(R.string.ai_split)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                }
            }

            item(key = "mode-content") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (selectedMode == PlaybackMode.AI) {
                        val selectedAiSettings = currentAiSettings()
                        val selectedAiSettingsKey = AiVocalRemover.settingsKey(selectedAiSettings)
                        val hasSelectedAiResult = aiOutputFile?.isFile == true &&
                            aiVocalOutputFile?.isFile == true
                        val hasCurrentSettingsResult = hasSelectedAiResult &&
                            aiOutputSettingsKey == selectedAiSettingsKey
                        val hasCachedVariantForCurrentSettings = aiCachedVariants.any {
                            AiVocalRemover.settingsKey(it.settings) == selectedAiSettingsKey
                        }



                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                if (aiProcessing) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = if (aiDownloadingModel) {
                                            context.getString(R.string.downloading_ai_model)
                                        } else {
                                            context.getString(R.string.ai_separating_audio)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    if (aiDownloadingModel) {
                                        val downloadFraction = (
                                            aiDownloadedBytes.toFloat() /
                                                aiDownloadTotal.coerceAtLeast(1L).toFloat()
                                            ).coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { downloadFraction },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            text = if (aiWaitingForNetwork) {
                                                context.getString(R.string.waiting_for_network)
                                            } else {
                                                context.getString(R.string.download_progress, formatMegabytes(aiDownloadedBytes, language.locale()), formatMegabytes(aiDownloadTotal, language.locale()))
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { aiProgress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            text = "${(aiProgress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (aiEtaSeconds >= 0L) {
                                        Text(
                                            text = if (aiThreadCount > 0) {
                                                context.getString(
                                                    R.string.estimated_remaining_with_threads,
                                                    formatEta(aiEtaSeconds, context.getString(R.string.seconds_short)),
                                                    aiThreadCount,
                                                )
                                            } else {
                                                context.getString(
                                                    R.string.estimated_remaining,
                                                    formatEta(aiEtaSeconds, context.getString(R.string.seconds_short)),
                                                )
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    val completedStats = aiSessionProcessingStats
                                    if (completedStats != null) {
                                        Text(
                                            text = context.getString(
                                                R.string.processed_in,
                                                formatEta(
                                                    completedStats.elapsedMs / 1_000L,
                                                    context.getString(R.string.seconds_short),
                                                ),
                                                formatRate(completedStats.speedFactor, language.locale()),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    } else if (!hasSelectedAiResult) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = context.getString(R.string.nothing_starts_automatically),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                if (aiProcessing || !hasCurrentSettingsResult) {
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            if (aiProcessing) cancelAiSeparation()
                                            else startAiSeparation()
                                        },
                                        enabled = !aiCancelRequested && (aiProcessing || !exportInProgress),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        if (aiProcessing && aiCancelRequested) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(context.getString(R.string.canceling))
                                        } else {
                                            val actionLabel = when {
                                                aiProcessing -> R.string.cancel_ai
                                                hasCachedVariantForCurrentSettings -> R.string.load_saved_result
                                                else -> R.string.start_ai_processing
                                            }
                                            Text(context.getString(actionLabel))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    aiMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (message == context.getString(R.string.profile_deleted)) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                    }



                    if (selectedMode == PlaybackMode.LIVE) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = context.getString(R.string.live_vocal_reduction),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = (reductionIntensity * 100).toInt().toString() + "%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = reductionIntensity,
                                    onValueChange = { value ->
                                        reductionIntensity = value
                                        if (selectedMode == PlaybackMode.LIVE) controller.setVocalReduction(value)
                                    },
                                    enabled = selectedMode == PlaybackMode.LIVE && !aiProcessing && !exportInProgress,
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                                Text(
                                    text = context.getString(R.string.fast_stereo_cancellation_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                    }

                    val hasCachedAiStems = aiOutputFile?.isFile == true &&
                        aiVocalOutputFile?.isFile == true
                    val hasPreviewAiStems = aiProcessing &&
                        aiPreviewMusicFile?.isFile == true &&
                        aiPreviewVocalsFile?.isFile == true
                    if (selectedMode == PlaybackMode.AI && (hasCachedAiStems || hasPreviewAiStems)) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = context.getString(R.string.ai_stem_levels),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = context.getString(R.string.music),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${(musicIntensity * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = musicIntensity,
                                    onValueChange = { value ->
                                        musicIntensity = value
                                        controller.setStemVolumes(musicIntensity, vocalsIntensity)
                                    },
                                    enabled = !exportInProgress,
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = context.getString(R.string.vocals),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${(vocalsIntensity * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = vocalsIntensity,
                                    onValueChange = { value ->
                                        vocalsIntensity = value
                                        controller.setStemVolumes(musicIntensity, vocalsIntensity)
                                    },
                                    enabled = !exportInProgress,
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                                Text(
                                    text = context.getString(R.string.stems_aligned_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    val canExportCurrentMode = selectedMode != PlaybackMode.AI ||
                        (aiOutputSettingsKey != null && aiOutputFile?.isFile == true &&
                            aiVocalOutputFile?.isFile == true)

                    if (canExportCurrentMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    createDocumentLauncher.launch(
                                        if (selectedMode == PlaybackMode.AI) suggestedAiMixName else suggestedOutputName,
                                    )
                                },
                                enabled = !exportInProgress && !aiProcessing && canExportCurrentMode,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    context.getString(R.string.save),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }

                            OutlinedButton(
                                onClick = { shareCurrentAudio() },
                                enabled = !exportInProgress && !aiProcessing && canExportCurrentMode,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    context.getString(R.string.share),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (exportInProgress) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = context.getString(R.string.exporting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    exportMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (message.startsWith("Export failed") ||
                                message.startsWith("Не удалось")
                            ) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }


                    Spacer(Modifier.height(12.dp))
                    if (selectedMode == PlaybackMode.AI) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = { aiAdvancedSettingsExpanded = !aiAdvancedSettingsExpanded },
                                enabled = !exportInProgress,
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    context.getString(
                                        if (aiAdvancedSettingsExpanded) R.string.hide_advanced_settings
                                        else R.string.advanced_settings,
                                    ),
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    if (aiAdvancedSettingsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (aiAdvancedSettingsExpanded) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = context.getString(R.string.window_overlap),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = context.getString(
                                                R.string.seconds_value,
                                                formatSeconds(aiOverlapSeconds, language.locale()),
                                            ),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Slider(
                                        value = aiOverlapSeconds,
                                        onValueChange = { aiOverlapSeconds = (it * 4f).roundToInt() / 4f },
                                        enabled = !aiProcessing && !exportInProgress,
                                        valueRange = AiVocalRemover.MIN_OVERLAP_SECONDS..AiVocalRemover.MAX_OVERLAP_SECONDS,
                                        steps = 18,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(context.getString(R.string.faster), style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(context.getString(R.string.more_overlap), style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(context.getString(R.string.processing_window), style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${aiWindowSeconds} s", style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = aiWindowSeconds.toFloat(),
                                        onValueChange = { aiWindowSeconds = (it / 5f).roundToInt() * 5 },
                                        enabled = !aiProcessing && !exportInProgress,
                                        valueRange = AiVocalRemover.MIN_WINDOW_SECONDS.toFloat()..AiVocalRemover.MAX_WINDOW_SECONDS.toFloat(),
                                        steps = ((AiVocalRemover.MAX_WINDOW_SECONDS - AiVocalRemover.MIN_WINDOW_SECONDS) / 5 - 1).coerceAtLeast(0),
                                    )
                                    Text(context.getString(
                                        R.string.overlap_explanation,
                                        AiVocalRemover.MIN_WINDOW_SECONDS,
                                        AiVocalRemover.MAX_WINDOW_SECONDS,
                                    ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        
                                    if (aiCachedVariants.isNotEmpty() || aiProcessing) {
                                        Spacer(Modifier.height(16.dp))
                                        Text(
                                            text = context.getString(R.string.saved_profiles_count, aiCachedVariants.size),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = context.getString(R.string.profile_picker_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(bottom = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (aiProcessing && aiProcessingSettings != null) {
                                                val processingSettings = aiProcessingSettings!!
                                                val processingKey = AiVocalRemover.settingsKey(processingSettings)
                                                FilterChip(
                                                    selected = aiPreviewActive && aiOutputSettingsKey == processingKey,
                                                    enabled = !exportInProgress,
                                                    onClick = { selectProcessingAiProfile() },
                                                    label = {
                                                        Text(
                                                            context.getString(
                                                                R.string.processing_profile,
                                                                formatSeconds(processingSettings.overlapSeconds, language.locale()),
                                                                processingSettings.windowSeconds,
                                                            ),
                                                            maxLines = 1,
                                                        )
                                                    },
                                                )
                                            }
                                            aiCachedVariants.forEach { variant ->
                                                val variantKey = AiVocalRemover.settingsKey(variant.settings)
                                                FilterChip(
                                                    selected = aiOutputSettingsKey == variantKey,
                                                    enabled = !exportInProgress,
                                                    onClick = { selectCachedAiVariant(variant) },
                                                    label = {
                                                        Text(
                                                            "${formatSeconds(variant.settings.overlapSeconds, language.locale())} s · ${variant.settings.windowSeconds} s",
                                                            maxLines = 1,
                                                        )
                                                    },
                                                )
                                            }
                                        }

                                        val selectedVariant = aiCachedVariants.firstOrNull {
                                            AiVocalRemover.settingsKey(it.settings) == aiOutputSettingsKey
                                        }
                                        selectedVariant?.processingStats?.let { stats ->
                                            Text(
                                                text = context.getString(
                                                    R.string.processed_in,
                                                    formatEta(
                                                        stats.elapsedMs / 1_000L,
                                                        context.getString(R.string.seconds_short),
                                                    ),
                                                    formatRate(stats.speedFactor, language.locale()),
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                            )
                                        }

                                        if (selectedVariant != null && !aiProcessing &&
                                            aiOutputFile?.isFile == true && aiVocalOutputFile?.isFile == true
                                        ) {
                                            TextButton(
                                                onClick = { showDeleteAiConfirmation = true },
                                                enabled = !exportInProgress,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = null)
                                                Spacer(Modifier.width(8.dp))
                                                Text(context.getString(R.string.delete_selected_profile))
                                            }
                                        }
                                    }
}
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

private enum class PlaybackMode {
    ORIGINAL,
    LIVE,
    AI,
}

@Composable
private fun PitchButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        modifier = Modifier.size(64.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun formatPitch(halves: Int): String {
    if (halves == 0) return "0"
    val sign = if (halves > 0) "+" else "−"
    val absHalves = abs(halves)
    val value = if (absHalves % 2 == 0) {
        (absHalves / 2).toString()
    } else if (absHalves == 1) {
        "½"
    } else {
        (absHalves / 2).toString() + "½"
    }
    return sign + value
}

private fun formatTime(ms: Int): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatMegabytes(bytes: Long, locale: Locale): String =
    String.format(locale, "%.1f", bytes.coerceAtLeast(0L) / (1024f * 1024f))

private const val MIN_PLAYBACK_LOOP_MS = 500
private const val PLAYBACK_LOOP_CHECK_INTERVAL_MS = 25L
private const val SHARE_FILE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1_000L

private fun formatRate(value: Double, locale: Locale): String =
    String.format(locale, "%.2f", value)

private fun formatSeconds(value: Float, locale: Locale): String =
    String.format(locale, "%.2f", value)

private fun formatEta(seconds: Long, secondsSuffix: String): String {
    val safeSeconds = seconds.coerceAtLeast(0L)
    val hours = safeSeconds / 3_600L
    val minutes = (safeSeconds % 3_600L) / 60L
    val remainingSeconds = safeSeconds % 60L
    return when {
        hours > 0L -> "%d:%02d:%02d".format(hours, minutes, remainingSeconds)
        minutes > 0L -> "%d:%02d".format(minutes, remainingSeconds)
        else -> "$remainingSeconds $secondsSuffix"
    }
}
