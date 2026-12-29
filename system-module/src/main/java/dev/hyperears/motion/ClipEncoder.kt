package dev.hyperears.motion

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import android.view.Surface
import java.io.File

/** Off-screen rendering. One EGL context per cache miss, independent of any UI thread or window. */
internal object ClipEncoder {
    fun encode(target: File, request: ClipRequest, slot: ClipSlot, edge: Int) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, edge, edge).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 224_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, request.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            try {
                codec.start()
                writeFrames(codec, surface, target, request, slot, edge)
            } finally {
                surface.release()
            }
        } finally {
            codec.release()
        }
    }

    private fun writeFrames(codec: MediaCodec, surface: Surface, target: File, request: ClipRequest, slot: ClipSlot, edge: Int) {
        val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val info = MediaCodec.BufferInfo()
        var track = -1
        var samples = 0
        fun drain(end: Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 5_000
            while (true) {
                check(SystemClock.elapsedRealtime() < deadline) { "AVC encoder stalled" }
                when (val out = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }
                    else -> if (out >= 0) {
                        try {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                // Generated frames have a fixed cadence and no B-frames. Normalize the
                                // encoder's time origin before publishing the MP4 to the native host.
                                check(track >= 0 && samples < request.frameCount)
                                info.presentationTimeUs = samples * 1_000_000L / request.fps
                                muxer.writeSampleData(track, requireNotNull(codec.getOutputBuffer(out)), info)
                                samples++
                            }
                        } finally {
                            codec.releaseOutputBuffer(out, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
        try {
            HeadsetRenderer.render(request.model, edge, slot, surface) {
                for (frame in 0 until request.frameCount) {
                    drain(false)
                    encode(frame.toFloat() / (request.frameCount - 1), frame * 1_000_000_000L / request.fps)
                }
                codec.signalEndOfInputStream()
                drain(true)
                check(samples == request.frameCount)
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }
}
