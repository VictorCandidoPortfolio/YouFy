package io.youfy.conversion;

import java.util.Set;

public record ConversionOptions(int quality, Long startMs, Long endMs, Long sourceDurationMs) {
    public ConversionOptions {
        if (!Set.of(128, 192, 256, 320).contains(quality)) {
            throw new IllegalArgumentException("INVALID_QUALITY");
        }
        if ((startMs == null) != (endMs == null) || (startMs != null &&
            (sourceDurationMs == null || startMs < 0 || endMs <= startMs || endMs > sourceDurationMs))) {
            throw new IllegalArgumentException("INVALID_RANGE");
        }
    }

    public String warning(Double sourceRate) {
        if (sourceRate == null || !Double.isFinite(sourceRate) || sourceRate <= 0) return "QUALITY_UNKNOWN";
        return quality < sourceRate ? "QUALITY_LOSS" : "QUALITY_NO_GAIN";
    }
}
