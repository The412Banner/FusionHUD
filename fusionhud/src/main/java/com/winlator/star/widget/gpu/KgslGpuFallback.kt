package com.winlator.star.widget.gpu

/**
 * Library stand-in for Bannerlator's no-root Adreno GPU reader (it samples kgsl through a native
 * library when the sysfs nodes are blocked for apps). The library has no native side, so it reports
 * "not blocked" and [HudMetrics] keeps reading the sysfs nodes it can open.
 */
object KgslGpuFallback {
    @JvmStatic fun loadBlocked(): Boolean = false
    @JvmStatic fun clockBlocked(): Boolean = false
    @JvmStatic fun busyPercent(): Int? = null
    @JvmStatic fun clockMhz(): Int? = null
    @JvmStatic fun loadSource(): String = ""
    @JvmStatic fun clockSource(): String = ""
    @JvmStatic fun status(): String = "not in the library"
}
