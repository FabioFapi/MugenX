package com.rix.mugenx.core.player

import androidx.media3.common.Format
import androidx.media3.common.util.Consumer
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser

/**
 * Subtitle synchronization: shifts every subtitle cue by a configurable offset while the
 * subtitles are parsed, since Media3 has no subtitle delay of its own.
 */

class SubtitleOffset {
    @Volatile
    var offsetMs: Long = 0L

    val parserFactory: SubtitleParser.Factory = object : SubtitleParser.Factory {
        private val base = DefaultSubtitleParserFactory()

        override fun supportsFormat(format: Format): Boolean = base.supportsFormat(format)

        override fun getCueReplacementBehavior(format: Format): Int = base.getCueReplacementBehavior(format)

        override fun create(format: Format): SubtitleParser = OffsetParser(base.create(format))
    }

    private inner class OffsetParser(private val delegate: SubtitleParser) : SubtitleParser {
        override fun parse(
            data: ByteArray,
            offset: Int,
            length: Int,
            outputOptions: SubtitleParser.OutputOptions,
            output: Consumer<CuesWithTiming>,
        ) {
            val shiftUs = offsetMs * 1000
            delegate.parse(data, offset, length, outputOptions) { cues ->
                if (shiftUs == 0L || cues.startTimeUs == androidx.media3.common.C.TIME_UNSET) {
                    output.accept(cues)
                } else {
                    output.accept(CuesWithTiming(cues.cues, (cues.startTimeUs + shiftUs).coerceAtLeast(0), cues.durationUs))
                }
            }
        }

        override fun reset() = delegate.reset()

        override fun getCueReplacementBehavior(): Int = delegate.cueReplacementBehavior
    }
}
