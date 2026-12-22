package io.youfy;

import io.youfy.foundation.DesktopBootstrap;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class YouFyApplication {
    public static void main(String[] args) {
        try {
            DesktopBootstrap.run();
        } catch (Exception | LinkageError e) {
            // Send a fixed category only. A bootstrap exception can contain the private input.
            Throwable cause = e;
            for (int depth = 0; depth < 20 && cause.getCause() != null && !(cause instanceof LinkageError); depth++) {
                cause = cause.getCause();
            }
            System.out.println(cause instanceof LinkageError
                ? "{\"type\":\"failed\",\"code\":\"BACKEND_DEPENDENCY_FAILED\"}"
                : "{\"type\":\"failed\",\"code\":\"BACKEND_STARTUP_FAILED\"}");
            System.exit(1);
        }
    }
}
