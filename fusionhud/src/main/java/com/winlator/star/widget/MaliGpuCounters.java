package com.winlator.star.widget;

/**
 * Library stand-in for Bannerlator's Mali hardware-counter reader (native in the app). Without the
 * native side there is no reading; {@link HudMetrics} shows what the sysfs nodes give.
 */
public final class MaliGpuCounters {
    private MaliGpuCounters() {}
    public static Integer usagePercent() { return null; }
    public static Integer clockMhz() { return null; }
}
