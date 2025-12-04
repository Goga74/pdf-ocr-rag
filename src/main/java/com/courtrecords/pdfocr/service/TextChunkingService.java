package com.courtrecords.pdfocr.service;

import com.courtrecords.pdfocr.model.DocumentChunk;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Service for text chunking and vector embeddings
 */
@Service
@Slf4j
public class TextChunkingService {

    @Autowired
    private OllamaService ollamaService;

    @Value("${rag.chunk.size}")
    private int chunkSize;

    @Value("${rag.chunk.overlap}")
    private int chunkOverlap;

    /**
     * Split text into chunks with overlap
     */
    /*
    public List<TextChunk> chunkText(String text, int pageNumber)
    {
        List<TextChunk> chunks = new ArrayList<>();
        
        if (text == null || text.trim().isEmpty()) {
            return chunks;
        }

        text = text.trim();
        int textLength = text.length();
        int startIndex = 0;
        int chunkIndex = 0;

        while (startIndex < textLength) {
            int endIndex = Math.min(startIndex + chunkSize, textLength);
            
            // Try to break at sentence boundary
            if (endIndex < textLength) {
                int lastPeriod = text.lastIndexOf('.', endIndex);
                int lastNewline = text.lastIndexOf('\n', endIndex);
                int breakPoint = Math.max(lastPeriod, lastNewline);
                
                if (breakPoint > startIndex && breakPoint < endIndex) {
                    endIndex = breakPoint + 1;
                }
            }

            String chunkText = text.substring(startIndex, endIndex).trim();
            
            if (!chunkText.isEmpty()) {
                TextChunk chunk = new TextChunk();
                chunk.setContent(chunkText);
                chunk.setPageNumber(pageNumber);
                chunk.setChunkIndex(chunkIndex);
                chunk.setStartPosition(startIndex);
                chunk.setEndPosition(endIndex);
                
                chunks.add(chunk);
                chunkIndex++;
            }

            startIndex = endIndex - chunkOverlap;
            
            // Avoid infinite loop
            if (startIndex <= 0 || startIndex >= textLength) {
                break;
            }
        }

        log.debug("Created {} chunks from text of length {}", chunks.size(), textLength);
        return chunks;
    }
    */

    /*
    public List<String> chunkText(String text, int chunkSize, int overlap)
    {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> chunks = new ArrayList<>();
        int textLength = text.length();

        // Ограничение: максимум 1000 чанков для предотвращения OutOfMemory
        int maxChunks = 1000;
        int step = Math.max(chunkSize - overlap, 1);

        for (int i = 0; i < textLength && chunks.size() < maxChunks; i += step) {
            int end = Math.min(i + chunkSize, textLength);
            String chunk = text.substring(i, end).trim();

            if (!chunk.isEmpty() && chunk.length() > 10) { // Игнорируем слишком короткие чанки
                chunks.add(chunk);
            }

            // Если достигли конца текста, выходим
            if (end >= textLength) {
                break;
            }
        }

        log.info("Created {} chunks from text of length {}", chunks.size(), textLength);
        return chunks;
    }
    */

    public List<TextChunk> chunkText(String text, int pageNumber)
    {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }

        List<TextChunk> chunks = new ArrayList<>();
        int chunkSize = 500;
        int overlap = 50;
        int textLength = text.length();

        // Ограничение: максимум 1000 чанков
        int maxChunks = 1000;
        int step = Math.max(chunkSize - overlap, 1);
        int chunkIndex = 0;

        for (int i = 0; i < textLength && chunks.size() < maxChunks; i += step) {
            int end = Math.min(i + chunkSize, textLength);
            String chunkText = text.substring(i, end).trim();

            if (!chunkText.isEmpty() && chunkText.length() > 10) {
                TextChunk chunk = new TextChunk();
                chunk.setContent(chunkText);
                chunk.setPageNumber(pageNumber);
                chunk.setChunkIndex(chunkIndex++);
                chunks.add(chunk);
            }

            if (end >= textLength) {
                break;
            }
        }

        log.info("Created {} chunks from page {} (text length: {})", chunks.size(), pageNumber, textLength);
        return chunks;
    }

    /**
     * Generate embeddings for a chunk
     */
    public List<Double> generateEmbedding(String text) throws IOException {
        return ollamaService.generateEmbedding(text);
    }

    /**
     * Calculate cosine similarity between two vectors
     */
    public double cosineSimilarity(List<Double> vec1, List<Double> vec2) {
        if (vec1.size() != vec2.size()) {
            throw new IllegalArgumentException("Vectors must have the same dimension");
        }

        double dotProduct = 0.0;
        double norm1 = 0.0;
        double norm2 = 0.0;

        for (int i = 0; i < vec1.size(); i++) {
            dotProduct += vec1.get(i) * vec2.get(i);
            norm1 += Math.pow(vec1.get(i), 2);
            norm2 += Math.pow(vec2.get(i), 2);
        }

        return dotProduct / (Math.sqrt(norm1) * Math.sqrt(norm2));
    }

    @Data
    public static class TextChunk {
        private String content;
        private int pageNumber;
        private int chunkIndex;
        private int startPosition;
        private int endPosition;
        private List<Double> embedding;
    }
}
