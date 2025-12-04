package com.courtrecords.pdfocr.model;

import lombok.Data;
import lombok.Builder;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class DTOs {

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class UploadResponse {
        private Long documentId;
        private String filename;
        private String status;
        private String message;
        private LocalDateTime uploadedAt;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ProcessingStatusResponse {
        private Long documentId;
        private String filename;
        private String status;
        private Integer totalPages;
        private Integer processedPages;
        private Integer totalChunks;
        private LocalDateTime uploadedAt;
        private LocalDateTime processedAt;
        private String errorMessage;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class QueryRequest {
        private String question;
        private Integer topK = 5;
        private List<Long> documentIds;  // Фильтр по конкретным документам
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class QueryResponse {
        private String answer;
        private List<SourceReference> sources;
        private String model;
        private Long processingTimeMs;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class SourceReference {
        private String filename;
        private Integer page;
        private String content;
        private Double relevanceScore;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class OcrPageResult {
        private Integer pageNumber;
        private String text;
        private Boolean usedOcr;
        private Long processingTimeMs;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class EmbeddingRequest {
        private String model;
        private String prompt;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class EmbeddingResponse {
        private List<Double> embedding;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class OllamaGenerateRequest {
        private String model;
        private String prompt;
        private Boolean stream = false;
        private OllamaOptions options;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class OllamaOptions {
        private Double temperature;
        private Integer numPredict;
        private Integer topK;
        private Double topP;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class OllamaGenerateResponse {
        private String model;
        private String createdAt;
        private String response;
        private Boolean done;
    }
}
