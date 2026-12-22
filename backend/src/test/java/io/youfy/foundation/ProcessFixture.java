package io.youfy.foundation;

import java.nio.file.Files;
import java.nio.file.Path;

public class ProcessFixture {
    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "report" -> {
                System.out.println("{\"fixture\":true}");
                System.err.println("fixture diagnostic");
                System.exit(7);
            }
            case "overflow" -> System.out.println("x".repeat(512_000));
            case "tree" -> {
                String executable = ProcessHandle.current().info().command().orElseThrow();
                var child = new ProcessBuilder(executable, "-cp", System.getProperty("java.class.path"),
                    ProcessFixture.class.getName(), "wait").start();
                Files.writeString(Path.of(args[1]), Long.toString(child.pid()));
                Thread.sleep(60_000);
            }
            case "wait" -> Thread.sleep(60_000);
            default -> throw new IllegalArgumentException("Unknown fixture");
        }
    }
}
