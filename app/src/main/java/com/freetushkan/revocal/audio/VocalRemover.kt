package com.freetushkan.revocal.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Center-channel cancellation cannot be applied to mono audio. */
class MonoSourceException(
    message: String = "Center-channel cancellation cannot be applied to mono audio.",
) : Exception(message)

/**
 * Removes centered vocals using center-channel cancellation:
 * decode the audio to PCM and subtract the right channel from the left.
 * Center-panned content (usually lead vocals) is cancelled, while
 * instruments panned to the sides are retained. The result is a WAV file
 * stored in the app's private external-files directory.
 */
object VocalRemover {

    private const val TAG = "VocalRemover"
    private const val TIMEOUT_US = 10_000L
    private const val FILE_PREFIX = "no_vocal_"
    private const val MAX_AGE_MS = 7L * 24 * 3600 * 1000 // Remove old processed audio files.

    /**
     * Processes the audio at [uri] and returns the URI of the generated WAV file.
     * [onProgress] reports best-effort progress in the range 0..1.
     */
    suspend fun removeVocals(
        context: Context,
        uri: Uri,
        onProgress: (Float) -> Unit = {},
    ): Uri = withContext(Dispatchers.IO) {
        cleanupOldFiles(context)

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)

            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    inputFormat = format
                    break
                }
            }
            val format = inputFormat
                ?: throw IllegalArgumentException("No audio track was found in the selected file.")

            val channelsIn = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            if (channelsIn < 2) throw MonoSourceException()

            val sampleRateIn = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION))
                format.getLong(MediaFormat.KEY_DURATION) else 0L

            val outFile = File(
                context.getExternalFilesDir(null) ?: context.filesDir,
                "%s%d.wav".format(FILE_PREFIX, System.currentTimeMillis()),
            )
            val raf = RandomAccessFile(outFile, "rw")
            raf.write(ByteArray(44)) // Reserve space for the WAV header; it is written after decoding.

            try {
                val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
                try {
                    decoder.configure(format, null, null, 0)
                    decoder.start()

                    var outChannels = channelsIn
                    var outSampleRate = sampleRateIn
                    var dataSize = 0L
                    var inputDone = false
                    var outputDone = false
                    var idleLoops = 0
                    val bufferInfo = MediaCodec.BufferInfo()

                    while (!outputDone) {
                        // Queue input data for the decoder.
                        if (!inputDone) {
                            val inIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                            if (inIndex >= 0) {
                                val buf = decoder.getInputBuffer(inIndex)!!
                                buf.clear()
                                val sampleSize = extractor.readSampleData(buf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(
                                        inIndex, 0, 0, 0,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(
                                        inIndex, 0, sampleSize, extractor.sampleTime, 0,
                                    )
                                    extractor.advance()
                                    if (durationUs > 0) {
                                        onProgress(
                                            (extractor.getSampleTime().toFloat() / durationUs)
                                                .coerceIn(0f, 0.99f)
                                        )
                                    }
                                }
                            }
                        }

                        // Read decoded PCM output.
                        val outIndex = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                        when {
                            outIndex >= 0 -> {
                                idleLoops = 0
                                if (bufferInfo.size > 0) {
                                    val outBuf = decoder.getOutputBuffer(outIndex)!!
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)

                                    val shorts = ShortArray(bufferInfo.size / 2)
                                    outBuf.order(ByteOrder.LITTLE_ENDIAN)
                                        .asShortBuffer().get(shorts)

                                    val processed = removeCenter(shorts)
                                    val outputBytes = ByteBuffer
                                        .allocate(processed.size * 2)
                                        .order(ByteOrder.LITTLE_ENDIAN)
                                    outputBytes.asShortBuffer().put(processed)
                                    val bytes = outputBytes.array()
                                    raf.write(bytes)
                                    dataSize += bytes.size
                                }
                                decoder.releaseOutputBuffer(outIndex, false)
                                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    outputDone = true
                                }
                            }

                            outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                idleLoops++
                                // Guard against an endless loop if the decoder never signals end-of-stream.
                                if (idleLoops > 2000) {
                                    Log.w(TAG, "Decoding stopped after too many empty iterations.")
                                    outputDone = true
                                }
                            }

                            else -> {
                                // The decoder output format matches the input format.
                                idleLoops = 0
                            }
                        }
                    }

                    if (dataSize == 0L) {
                        raf.close()
                        outFile.delete()
                        throw IllegalStateException("No audio samples could be decoded.")
                    }

                    writeWavHeader(raf, dataSize, outChannels, outSampleRate)
                    onProgress(1f)
                } finally {
                    runCatching { decoder.stop() }
                    runCatching { decoder.release() }
                }
            } finally {
                runCatching { raf.close() }
            }

            Uri.fromFile(outFile)
        } finally {
            extractor.release()
        }
    }

    /** L' = L - R and R' = R - L: centered vocals are cancelled, side-panned instruments remain. */
    private fun removeCenter(input: ShortArray): ShortArray {
        val frames = input.size / 2
        val out = ShortArray(frames * 2)
        for (f in 0 until frames) {
            val l = input[f * 2].toFloat()
            val r = input[f * 2 + 1].toFloat()
            val side = l - r
            out[f * 2] = clampToShort(side)
            out[f * 2 + 1] = clampToShort(-side)
        }
        return out
    }

    private fun clampToShort(v: Float): Short =
        v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

    /** Writes a valid WAV header at the beginning of the file. */
    private fun writeWavHeader(raf: RandomAccessFile, dataSize: Long, channels: Int, sampleRate: Int) {
        fun tag(s: String) = raf.write(s.toByteArray(Charsets.US_ASCII))
        fun u32(v: Long) = raf.write(
            byteArrayOf(
                (v and 0xFF).toByte(),
                (v shr 8 and 0xFF).toByte(),
                (v shr 16 and 0xFF).toByte(),
                (v shr 24 and 0xFF).toByte(),
            )
        )
        fun u16(v: Int) = raf.write(
            byteArrayOf((v and 0xFF).toByte(), (v shr 8 and 0xFF).toByte())
        )

        val byteRate = sampleRate * channels * 2
        raf.seek(0)
        tag("RIFF"); u32(36 + dataSize); tag("WAVE")
        tag("fmt "); u32(16); u16(1); u16(channels)      // 1 = PCM
        u32(sampleRate.toLong()); u32(byteRate.toLong())
        u16(channels * 2); u16(16)
        tag("data"); u32(dataSize)
    }

    /** Deletes processed WAV files older than one week to limit storage use. */
    private fun cleanupOldFiles(context: Context) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val cutoff = System.currentTimeMillis() - MAX_AGE_MS
        dir.listFiles { f -> f.name.startsWith(FILE_PREFIX) && f.name.endsWith(".wav") }
            ?.forEach { f ->
                runCatching {
                    if (f.lastModified() < cutoff) f.delete()
                }
            }
    }
}
