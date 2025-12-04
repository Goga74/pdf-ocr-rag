package com.courtrecords.pdfocr.service;

import com.courtrecords.pdfocr.model.DocumentChunk;
import com.google.gson.Gson;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory vector store implementation
 * For production, consider using ChromaDB, Qdrant, or Elasticsearch
 */
@Service
@Slf4j
public class VectorStoreService {

    @Autowired
    private TextChunkingService textChunkingService;

    private final Map<String, VectorEntry> vectorStore = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    /**
     * Add a document chunk with its embedding to the vector store
     */
    public String addVector(DocumentChunk chunk, List<Double> embedding) {
        String vectorId = UUID.randomUUID().toString();
        
        VectorEntry entry = new VectorEntry();
        entry.setVectorId(vectorId);
        entry.setDocumentId(chunk.getDocument().getId());
        entry.setChunkId(chunk.getId());
        entry.setPageNumber(chunk.getPageNumber());
        entry.setContent(chunk.getContent());
        entry.setEmbedding(embedding);
        entry.setMetadata(new HashMap<>());
        entry.getMetadata().put("filename", chunk.getDocument().getOriginalFilename());
        entry.getMetadata().put("chunkIndex", String.valueOf(chunk.getChunkIndex()));
        
        vectorStore.put(vectorId, entry);
        
        log.debug("Added vector {} for document {} chunk {}", 
                vectorId, chunk.getDocument().getId(), chunk.getId());
        
        return vectorId;
    }

    /**
     * Search for similar vectors using cosine similarity
     */
    public List<SearchResult> search(List<Double> queryEmbedding, int topK) {
        return search(queryEmbedding, topK, null);
    }

    /**
     * Search for similar vectors with document filter
     */
    public List<SearchResult> search(List<Double> queryEmbedding, int topK, List<Long> documentIds) {
        List<SearchResult> results = new ArrayList<>();

        for (VectorEntry entry : vectorStore.values()) {
            // Filter by document IDs if provided
            if (documentIds != null && !documentIds.isEmpty()) {
                if (!documentIds.contains(entry.getDocumentId())) {
                    continue;
                }
            }

            double similarity = textChunkingService.cosineSimilarity(
                    queryEmbedding, 
                    entry.getEmbedding()
            );

            SearchResult result = new SearchResult();
            result.setVectorId(entry.getVectorId());
            result.setDocumentId(entry.getDocumentId());
            result.setChunkId(entry.getChunkId());
            result.setPageNumber(entry.getPageNumber());
            result.setContent(entry.getContent());
            result.setScore(similarity);
            result.setMetadata(entry.getMetadata());

            results.add(result);
        }

        // Sort by similarity score (descending) and return top K
        return results.stream()
                .sorted(Comparator.comparingDouble(SearchResult::getScore).reversed())
                .limit(topK)
                .collect(Collectors.toList());
    }

    /**
     * Delete all vectors for a document
     */
    public void deleteByDocumentId(Long documentId) {
        List<String> vectorsToRemove = vectorStore.entrySet().stream()
                .filter(entry -> entry.getValue().getDocumentId().equals(documentId))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());

        vectorsToRemove.forEach(vectorStore::remove);
        
        log.info("Deleted {} vectors for document {}", vectorsToRemove.size(), documentId);
    }

    /**
     * Get total number of vectors
     */
    public int getVectorCount() {
        return vectorStore.size();
    }

    /**
     * Get vectors for a specific document
     */
    public List<VectorEntry> getVectorsByDocumentId(Long documentId) {
        return vectorStore.values().stream()
                .filter(entry -> entry.getDocumentId().equals(documentId))
                .collect(Collectors.toList());
    }

    /**
     * Clear all vectors (use with caution)
     */
    public void clearAll() {
        vectorStore.clear();
        log.warn("Cleared all vectors from store");
    }

    @Data
    public static class VectorEntry {
        private String vectorId;
        private Long documentId;
        private Long chunkId;
        private Integer pageNumber;
        private String content;
        private List<Double> embedding;
        private Map<String, String> metadata;
    }

    @Data
    public static class SearchResult {
        private String vectorId;
        private Long documentId;
        private Long chunkId;
        private Integer pageNumber;
        private String content;
        private Double score;
        private Map<String, String> metadata;
    }
}
