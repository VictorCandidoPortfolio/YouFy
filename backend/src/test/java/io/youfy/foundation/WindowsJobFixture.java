package io.youfy.foundation;

import java.nio.file.Files;
import java.nio.file.Path;

public class WindowsJobFixture {
    public static void main(String[] args) throws Exception {
        WindowsProcessJob.containCurrentProcess();
        String java = ProcessHandle.current().info().command().orElseThrow();
        var child = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
            ProcessFixture.class.getName(), "wait").start();
        Files.writeString(Path.of(args[0]), Long.toString(child.pid()));
        Thread.sleep(60_000);
    }
}
