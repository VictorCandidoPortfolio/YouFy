package io.youfy.conversion;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConversionOptionsTest {
    @Test void validatesRangeAndComparesRate() {
        assertEquals("QUALITY_LOSS", new ConversionOptions(128, null, null, 40_000L).warning(192.0));
        var clip = new ConversionOptions(192, 10_000L, 30_000L, 40_000L);
        assertEquals("QUALITY_NO_GAIN", clip.warning(192.0));
        assertEquals("QUALITY_NO_GAIN", clip.warning(128.0));
        assertEquals("QUALITY_UNKNOWN", clip.warning(null));
        assertThrows(IllegalArgumentException.class, () -> new ConversionOptions(42, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new ConversionOptions(192, 0L, null, 40_000L));
        assertThrows(IllegalArgumentException.class, () -> new ConversionOptions(192, 300L, 300L, 40_000L));
        assertThrows(IllegalArgumentException.class, () -> new ConversionOptions(192, 0L, 40_001L, 40_000L));
        assertThrows(IllegalArgumentException.class, () -> new ConversionOptions(192, 0L, 1000L, null));
    }
}
