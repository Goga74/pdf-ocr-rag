package com.courtrecords.pdfocr.controller;

import com.courtrecords.pdfocr.service.OllamaService;
import com.courtrecords.pdfocr.service.PaddleOcrService;
import com.courtrecords.pdfocr.service.VectorStoreService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller for system health and status checks
 */
@RestController
@RequestMapping("/api/system")
@Slf4j
@CrossOrigin(origins = "*")
public class SystemController {

    @Autowired
    private PaddleOcrService paddleOcrService;

    @Autowired
    private OllamaService ollamaService;

    @Autowired
    private VectorStoreService vectorStoreService;

    /**
     * Check system health
     * GET /api/system/health
     */
    @GetMapping("/health")
    public ResponseEntity<?> healthCheck() {
        Map<String, Object> health = new HashMap<>();
        
        // Check PaddleOCR
        boolean paddleOcrAvailable = paddleOcrService.isAvailable();
        health.put("paddleOcr", Map.of(
                "status", paddleOcrAvailable ? "UP" : "DOWN",
                "available", paddleOcrAvailable
        ));

        // Check Ollama
        boolean ollamaAvailable = ollamaService.isAvailable();
        health.put("ollama", Map.of(
                "status", ollamaAvailable ? "UP" : "DOWN",
                "available", ollamaAvailable
        ));

        // Vector store stats
        health.put("vectorStore", Map.of(
                "status", "UP",
                "vectorCount", vectorStoreService.getVectorCount()
        ));

        // Overall status
        boolean allHealthy = paddleOcrAvailable && ollamaAvailable;
        health.put("status", allHealthy ? "UP" : "DEGRADED");
        health.put("timestamp", System.currentTimeMillis());

        return ResponseEntity.ok(health);
    }

    /**
     * List available Ollama models
     * GET /api/system/models
     */
    @GetMapping("/models")
    public ResponseEntity<?> listModels() {
        try {
            List<String> models = ollamaService.listModels();
            return ResponseEntity.ok(Map.of(
                    "models", models,
                    "count", models.size()
            ));
        } catch (Exception e) {
            log.error("Error listing models", e);
            return ResponseEntity.ok(Map.of(
                    "error", e.getMessage(),
                    "models", List.of()
            ));
        }
    }

    /**
     * Get system statistics
     * GET /api/system/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<?> getStats() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("vectorStore", Map.of(
                "totalVectors", vectorStoreService.getVectorCount()
        ));
        
        stats.put("system", Map.of(
                "javaVersion", System.getProperty("java.version"),
                "maxMemory", Runtime.getRuntime().maxMemory() / (1024 * 1024) + " MB",
                "freeMemory", Runtime.getRuntime().freeMemory() / (1024 * 1024) + " MB",
                "totalMemory", Runtime.getRuntime().totalMemory() / (1024 * 1024) + " MB"
        ));

        return ResponseEntity.ok(stats);
    }
}
