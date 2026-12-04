package com.freetushkan.revocal.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Live stereo center cancellation. Intensity 0 is the untouched source; intensity 1
 * reproduces the previous offline algorithm exactly: L' = L - R, R' = R - L.
 */
@UnstableApi
class CenterChannelAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var targetIntensity = DEFAULT_INTENSITY

    private var currentIntensity = DEFAULT_INTENSITY

    fun setIntensity(intensity: Float) {
        targetIntensity = intensity.coerceIn(0f, 1f)
    }

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT

        return if (inputAudioFormat.channelCount == 2 && supportedEncoding) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        currentIntensity = targetIntensity
    }

    override fun onReset() {
        targetIntensity = DEFAULT_INTENSITY
        currentIntensity = DEFAULT_INTENSITY
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val frameSize = inputAudioFormat.bytesPerFrame
        if (frameSize <= 0) return

        val frameCount = inputBuffer.remaining() / frameSize
        val outputBuffer = replaceOutputBuffer(frameCount * frameSize)
        val source = inputBuffer.order(ByteOrder.nativeOrder())
        val target = outputBuffer.order(ByteOrder.nativeOrder())

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                repeat(frameCount) {
                    currentIntensity += (targetIntensity - currentIntensity) * SMOOTHING
                    val left = source.short.toFloat()
                    val right = source.short.toFloat()
                    val amount = currentIntensity

                    // Crossfade from the original to the exact legacy L-R cancellation.
                    val processedLeft = (left - right * amount)
                        .roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    val processedRight = (right - left * amount)
                        .roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())

                    target.putShort(processedLeft.toShort())
                    target.putShort(processedRight.toShort())
                }
            }

            C.ENCODING_PCM_FLOAT -> {
                repeat(frameCount) {
                    currentIntensity += (targetIntensity - currentIntensity) * SMOOTHING
                    val left = source.float
                    val right = source.float
                    val amount = currentIntensity

                    target.putFloat((left - right * amount).coerceIn(-1f, 1f))
                    target.putFloat((right - left * amount).coerceIn(-1f, 1f))
                }
            }
        }

        inputBuffer.position(inputBuffer.limit())
        target.flip()
    }

    private companion object {
        const val DEFAULT_INTENSITY = 1f

        // Smooth changes over a few milliseconds to avoid clicks while moving the slider.
        const val SMOOTHING = 0.0025f
    }
}
