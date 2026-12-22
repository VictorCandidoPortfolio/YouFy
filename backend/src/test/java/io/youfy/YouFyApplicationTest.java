package io.youfy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

import static org.junit.jupiter.api.Assertions.assertTrue;

class YouFyApplicationTest {

    @Test
    void startsApplicationContext() {
        var application = new SpringApplication(YouFyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        try (var context = application.run()) {
            assertTrue(context.isActive());
        }
    }
}
