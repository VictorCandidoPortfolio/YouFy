package io.youfy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YouFyApplicationTest {
    @TempDir Path folder;

    @Test
    void startsApplicationContext() {
        try (var context = new SpringApplicationBuilder(YouFyApplication.class)
            .web(WebApplicationType.NONE).run("--youfy.data-dir=" + folder)) {
            assertTrue(context.isActive());
        }
    }
}
