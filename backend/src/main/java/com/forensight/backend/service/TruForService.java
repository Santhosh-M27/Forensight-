package com.forensight.backend.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Runs the user's existing TruFor model through the retained Python bridge. */
@Service
public class TruForService {

    private final boolean enabled;
    private final String python;
    private final String bridgePath;
    private final int timeoutSeconds;

    public TruForService(
            @Value("${forensight.trufor.enabled:false}") boolean enabled,
            @Value("${forensight.trufor.python:python3}") String python,
            @Value("${forensight.trufor.bridge:}") String bridgePath,
            @Value("${forensight.trufor.timeout-seconds:105}") int timeoutSeconds) {
        this.enabled = enabled;
        this.python = python;
        this.bridgePath = bridgePath;
        if (timeoutSeconds < 1) throw new IllegalArgumentException("TruFor timeout must be positive.");
        this.timeoutSeconds = timeoutSeconds;
    }

    public boolean isEnabled() { return enabled; }

    public Optional<TruForResult> analyzeIfConfigured(String imagePath, String evidenceId)
            throws IOException {
        if (!enabled) return Optional.empty();
        if (bridgePath == null || bridgePath.isBlank()) {
            throw new IOException("TruFor is enabled but the bridge path is empty.");
        }
        Path bridge = Paths.get(bridgePath).toAbsolutePath().normalize();
        if (!Files.isRegularFile(bridge)) {
            throw new IOException("TruFor bridge not found: " + bridge);
        }
        if (imagePath == null || !Files.isRegularFile(Paths.get(imagePath))) {
            throw new IOException("Evidence image not found: " + imagePath);
        }

        List<String> command = new ArrayList<>();
        command.add(python);
        command.add(bridge.toString());
        command.add(imagePath);
        command.add(evidenceId == null ? "evidence" : evidenceId);

        Path scratch = Files.createTempDirectory("forensight-trufor-");
        boolean success = false;
        try {
            Path logFile = scratch.resolve("bridge.log");
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.environment().put("TRUFOR_OUTPUT_DIR", scratch.toString());
            builder.redirectErrorStream(true);
            builder.redirectOutput(logFile.toFile());
            Process process = builder.start();
            try {
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    stopTree(process);
                    throw new IOException("TruFor timed out after " + timeoutSeconds + " seconds.");
                }
            } catch (InterruptedException ex) {
                stopTree(process);
                Thread.currentThread().interrupt();
                throw new IOException("TruFor process was interrupted.", ex);
            }
            if (Files.size(logFile) > 2_000_000) throw new IOException("TruFor output exceeded the log limit.");
            String log = Files.readString(logFile);
            if (process.exitValue() != 0) {
                throw new IOException("TruFor bridge failed (exit " + process.exitValue() + ").");
            }

            double score = parseDouble(log, "Score:");
            double confidence = parseDouble(log, "Confidence:");
            String heatmap = parseText(log, "Heatmap:");
            String confidenceMap = parseText(log, "ConfidenceMap:");
            String npz = parseText(log, "NPZ:");

            validateRange(score, "TruFor score");
            validateRange(confidence, "TruFor confidence");
            requireFile(heatmap, "TruFor localization heatmap", scratch);
            requireFile(confidenceMap, "TruFor confidence map", scratch);
            requireFile(npz, "TruFor NPZ output", scratch);

            TruForResult result = new TruForResult(score, confidence, heatmap, confidenceMap, npz, log);
            result.scratch = scratch;
            success = true;
            return Optional.of(result);
        } finally {
            if (!success) deleteScratch(scratch);
        }
    }

    private static void stopTree(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
        try { process.waitFor(2, TimeUnit.SECONDS); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }

    private static void deleteScratch(Path scratch) {
        if (scratch == null) return;
        try (var paths = Files.walk(scratch)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); }
                catch (IOException ex) { path.toFile().deleteOnExit(); }
            });
        } catch (IOException ex) { scratch.toFile().deleteOnExit(); }
    }

    private double parseDouble(String text, String label) throws IOException {
        String value = parseText(text, label);
        try { return Double.parseDouble(value); }
        catch (NumberFormatException ex) { throw new IOException("Invalid " + label + " value: " + value, ex); }
    }

    private String parseText(String text, String label) throws IOException {
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(label)) return trimmed.substring(label.length()).trim();
        }
        throw new IOException("TruFor output is missing '" + label + "'. Full output:\n" + text);
    }

    private void validateRange(double value, String label) throws IOException {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IOException(label + " is outside the expected [0,1] range: " + value);
        }
    }

    private void requireFile(String value, String label, Path scratch) throws IOException {
        if (value.isBlank() || !Files.isRegularFile(Paths.get(value))
                || !Paths.get(value).toRealPath().startsWith(scratch.toRealPath())) {
            throw new IOException(label + " was not created: " + value);
        }
    }

    public static class TruForResult implements AutoCloseable {
        private Path scratch;
        @Override public void close() { deleteScratch(scratch); }
        private final double score;
        private final double confidence;
        private final String heatmapPath;
        private final String confidenceMapPath;
        private final String npzPath;
        private final String rawOutput;

        public TruForResult(double score, double confidence, String heatmapPath,
                String confidenceMapPath, String npzPath, String rawOutput) {
            this.score = score;
            this.confidence = confidence;
            this.heatmapPath = heatmapPath;
            this.confidenceMapPath = confidenceMapPath;
            this.npzPath = npzPath;
            this.rawOutput = rawOutput;
        }
        public double getScore() { return score; }
        public double getConfidence() { return confidence; }
        public String getHeatmapPath() { return heatmapPath; }
        public String getConfidenceMapPath() { return confidenceMapPath; }
        public String getNpzPath() { return npzPath; }
        public String getRawOutput() { return rawOutput; }
    }
}
