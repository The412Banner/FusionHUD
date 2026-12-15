package com.winlator.star.ui.neuralscale

/** The size helpers of Bannerlator's NeuralScaleUi that the HUD uses (copied as they are). */
object NeuralScaleUi {
    /** "1920x1080", "1920x1080 (16:9)" or "1920×1080" to its width and height; null when it holds no size. */
    fun parseSize(value: String?): Pair<Int, Int>? {
        val m = Regex("""(\d{2,5})\s*[x×]\s*(\d{2,5})""").find(value ?: return null) ?: return null
        val w = m.groupValues[1].toInt()
        val h = m.groupValues[2].toInt()
        return if (w > 0 && h > 0) w to h else null
    }

    fun sizeLabel(w: Int, h: Int) = "$w×$h"

    /** A status-file size ("960x540") as shown: "960×540"; [heightOnly] gives "540p". */
    fun sizeLabel(value: String, heightOnly: Boolean = false): String {
        val (w, h) = parseSize(value) ?: return value
        return if (heightOnly) "${h}p" else sizeLabel(w, h)
    }
}
