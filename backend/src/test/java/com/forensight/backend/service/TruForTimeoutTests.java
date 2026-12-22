package com.forensight.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

@EnabledOnOs({OS.LINUX, OS.MAC})
class TruForTimeoutTests {
    @TempDir Path temp;

    @Test void bridgeWithOpenOutputCannotBlockPastTimeout() throws Exception {
        Path bridge = Files.writeString(temp.resolve("bridge.sh"), "echo still-running\nsleep 30\n");
        Path image = Files.createFile(temp.resolve("test.jpg"));
        var service = new TruForService(true, "sh", bridge.toString(), 1);
        long started = System.nanoTime();
        var error = assertThrows(java.io.IOException.class, () -> service.analyzeIfConfigured(image.toString(), "test"));
        assertTrue(error.getMessage().contains("timed out"));
        assertTrue((System.nanoTime() - started) / 1_000_000_000.0 < 6);
    }

    @Test void acceptsValidMockBridgeAndCleansOwnedScratch() throws Exception {
        Path bridge = Files.writeString(temp.resolve("bridge.sh"), """
                touch "$TRUFOR_OUTPUT_DIR/map.png" "$TRUFOR_OUTPUT_DIR/conf.png" "$TRUFOR_OUTPUT_DIR/raw.npz"
                echo 'Score: 0.3'
                echo 'Confidence: 0.8'
                echo "Heatmap: $TRUFOR_OUTPUT_DIR/map.png"
                echo "ConfidenceMap: $TRUFOR_OUTPUT_DIR/conf.png"
                echo "NPZ: $TRUFOR_OUTPUT_DIR/raw.npz"
                """);
        Path image = Files.createFile(temp.resolve("test.jpg"));
        var service = new TruForService(true, "sh", bridge.toString(), 5);
        Path map;
        try (var result = service.analyzeIfConfigured(image.toString(), "test").orElseThrow()) {
            assertEquals(.3, result.getScore());
            map = Path.of(result.getHeatmapPath());
            assertTrue(Files.exists(map));
        }
        assertFalse(Files.exists(map));
    }
}
