package io.youfy.conversion;

import io.youfy.foundation.ProcessRunner;
import io.youfy.importing.AudioSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class Mp3EncoderTest {
    @TempDir Path folder;
    @Test void encodesFullAudioAndTheRequestedTwentySecondClip() throws Exception {
        Path media = Path.of("..", ".local", "media").toAbsolutePath();
        Path tools = Mp3Encoder.toolsDirectory(media);
        var runner = new ProcessRunner(Map.of("ffmpeg", tools.resolve("ffmpeg.exe")), folder);
        var fixture = runner.run("ffmpeg", List.of("-nostdin", "-v", "error", "-f", "lavfi", "-i",
            "sine=frequency=440:duration=40", "source.wav"), Duration.ofSeconds(20), () -> false);
        assertEquals(0, fixture.exitCode(), fixture.stderr());
        var encoder = new Mp3Encoder(tools);
        var progress = new ArrayList<Integer>();
        var source = folder.resolve("source.wav");
        Path full = folder.resolve("full.mp3");
        Path clip = folder.resolve("clip.mp3");
        assertEquals(40, encoder.encode(source, full, new ConversionOptions(192, null, null, 40_000L), progress::add), 0.5);
        assertEquals(20, encoder.encode(source, clip, new ConversionOptions(192, 10_000L, 30_000L, 40_000L), progress::add), 0.5);
        assertEquals(List.of(0, 100, 0, 100), progress);
        assertTrue(Files.size(clip) < Files.size(full));
        assertThrows(java.io.IOException.class,
            () -> encoder.encode(source, full, new ConversionOptions(192, null, null, null), progress::add));
        assertTrue(Files.size(full) > 0);
        Path picture = folder.resolve("cover.jpg");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16, 12, java.awt.image.BufferedImage.TYPE_INT_RGB),
            "jpeg", picture.toFile());
        var tags = Map.of("title", "Título", "artist", "Artista", "album", "Álbum", "genre", "Gênero", "date", "2024", "track", "7");
        Path tagged = folder.resolve("tagged.mp3");
        assertEquals(20, encoder.encode(source, tagged, new ConversionOptions(192, 10_000L, 30_000L, 40_000L),
            ignored -> {}, () -> false, tags, picture), 0.5);
        var probe = new ProcessRunner(Map.of("ffprobe", tools.resolve("ffprobe.exe")), folder).run("ffprobe",
            List.of("-v", "error", "-show_streams", "-show_format", "-of", "json", tagged.toString()), Duration.ofSeconds(10), () -> false);
        var view = probe.jsonOutput();
        tags.forEach((key, value) -> assertEquals(value, view.path("format").path("tags").path(key).asString(), key));
        assertEquals(1, view.path("streams").get(1).path("disposition").path("attached_pic").asInt());
        assertEquals(16, view.path("streams").get(1).path("width").asInt());

        Files.createDirectory(folder.resolve("tmp"));
        var origin = mock(AudioSource.class);
        var id = UUID.randomUUID();
        var item = new AudioSource.Item("abcdefghijk", 40_000L, 128.0);
        when(origin.find(id)).thenReturn(Optional.of(item));
        when(origin.extract(eq(item), any(Path.class), any(java.util.function.BooleanSupplier.class))).thenAnswer(invocation ->
            Files.copy(source, invocation.getArgument(1, Path.class).resolve("source.wav")));
        var conversion = new IndividualConversion(origin, folder.toString(), media.toString(), new io.youfy.storage.StorageBudget());
        var options = new ConversionOptions(192, 10_000L, 30_000L, 40_000L);
        var phases = new ArrayList<Integer>();
        assertThrows(IllegalArgumentException.class, () -> conversion.convert(id, options, false, phases::add));
        Path artifact;
        try (var result = conversion.convert(id, options, true, phases::add)) {
            artifact = result.file();
            assertTrue(Files.isRegularFile(artifact));
            assertEquals(List.of(0, 25, 100), phases);
        }
        assertFalse(Files.exists(artifact));
    }
}
