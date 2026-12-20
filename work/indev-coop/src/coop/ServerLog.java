package coop;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public final class ServerLog {
    private static String product;
    private static String gameBuild;
    private static final DateTimeFormatter REPORT_TIME = DateTimeFormatter
        .ofPattern("uuuu-MM-dd_HH-mm-ss").withZone(ZoneOffset.UTC);

    private ServerLog() {}

    public static void start(String name, String build) {
        product = name;
        gameBuild = build;
        try {
            Path logs = Files.createDirectories(Paths.get("logs"));
            Path latest = logs.resolve("latest.log");
            if (Files.exists(latest)) {
                Files.move(latest, Files.createTempFile(logs, "server-" + REPORT_TIME.format(Instant.now()) + "-", ".log"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            OutputStream log = Files.newOutputStream(latest);
            System.setOut(tee(System.out, log));
            System.setErr(tee(System.err, log));
        } catch (IOException exception) {
            System.err.println("Could not open logs/latest.log: " + exception);
        }
        Thread.setDefaultUncaughtExceptionHandler(ServerLog::crash);
    }

    public static void crash(Thread thread, Throwable failure) {
        failure.printStackTrace(System.err);
        try {
            Path directory = Files.createDirectories(Paths.get("crash-reports"));
            Path path = Files.createTempFile(directory, "crash-" + REPORT_TIME.format(Instant.now()) + "-", ".txt");
            try (PrintStream report = new PrintStream(Files.newOutputStream(path), true, "UTF-8")) {
                report.println(product + " server crash");
                report.println("Time (UTC): " + Instant.now());
                report.println("Game build: " + gameBuild);
                report.println("Java: " + System.getProperty("java.version"));
                report.println("Thread: " + thread.getName());
                failure.printStackTrace(report);
            }
            System.err.println("Crash report written to " + path);
        } catch (IOException exception) {
            System.err.println("Could not write crash report: " + exception);
        }
    }

    private static PrintStream tee(PrintStream console, OutputStream log) throws IOException {
        return new PrintStream(new OutputStream() {
            @Override public void write(int value) throws IOException {
                synchronized (log) {
                    console.write(value);
                    log.write(value);
                }
            }

            @Override public void write(byte[] bytes, int offset, int length) throws IOException {
                synchronized (log) {
                    console.write(bytes, offset, length);
                    log.write(bytes, offset, length);
                }
            }

            @Override public void flush() throws IOException {
                synchronized (log) {
                    console.flush();
                    log.flush();
                }
            }
        }, true, "UTF-8");
    }
}
