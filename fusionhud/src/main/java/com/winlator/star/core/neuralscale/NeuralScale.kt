package com.winlator.star.core.neuralscale

import android.content.Context

/**
 * Library stand-in for Bannerlator's NeuralScale upscaler hooks: the HUD shows an upscaler line only
 * while a NeuralScale session runs, which never happens outside the app.
 */
object NeuralScaleLive {
    fun isSessionActive(context: Context): Boolean = false
    fun status(context: Context): NeuralScaleStatus? = null
}

/** Same shape as Bannerlator's NeuralScaleStatus (what the HUD reads). */
data class NeuralScaleStatus(
    val active: Boolean,
    /** e.g. "FSR 4.1 Lite (NPU)". */
    val engineLabel: String,
    val api: String?,
    val renderSize: String?,
    val outputSize: String?,
    val gpuMs: Float?,
    val npuMs: Float?,
    /** True when an NPU engine was asked for but the frame ran on the GPU. */
    val gpuFallback: Boolean,
    /** The layer runs and is on, but the game sends it no frames. */
    val waiting: Boolean = false,
)
