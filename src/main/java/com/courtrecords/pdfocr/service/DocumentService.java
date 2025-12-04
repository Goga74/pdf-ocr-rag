package com.courtrecords.pdfocr.service;

import com.courtrecords.pdfocr.model.Document;
import com.courtrecords.pdfocr.model.DocumentChunk;
import com.courtrecords.pdfocr.model.DTOs.*;
import com.courtrecords.pdfocr.repository.DocumentChunkRepository;
import com.courtrecords.pdfocr.repository.DocumentRepository;
import com.google.gson.Gson;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Main service for document processing and RAG operations
 */
@Service
@Slf4j
public class DocumentService {

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentChunkRepository chunkRepository;

    @Autowired
    private PdfProcessingService pdfProcessingService;

    @Autowired
    private TextChunkingService textChunkingService;

    @Autowired
    private VectorStoreService vectorStoreService;

    @Autowired
    private OllamaService ollamaService;

    @Value("${upload.directory}")
    private String uploadDirectory;

    private final Gson gson = new Gson();

    /**
     * Upload and save PDF file
     */
    @Transactional
    public UploadResponse uploadDocument(MultipartFile file) throws IOException {
        log.info("Uploading document: {}", file.getOriginalFilename());

        // Create upload directory if not exists
        Files.createDirectories(Paths.get(uploadDirectory));

        // Generate unique filename
        String filename = UUID.randomUUID().toString() + ".pdf";
        Path filepath = Paths.get(uploadDirectory, filename);

        // Save file
        file.transferTo(filepath.toFile());

        // Validate PDF
        if (!pdfProcessingService.isValidPdf(filepath.toFile())) {
            Files.deleteIfExists(filepath);
            throw new IllegalArgumentException("Invalid PDF file");
        }

        // Get page count
        int pageCount = pdfProcessingService.getPageCount(filepath.toFile());

        // Create document record
        Document document = Document.builder()
                .filename(filename)
                .originalFilename(file.getOriginalFilename())
                .filepath(filepath.toString())
                .fileSize(file.getSize())
                .totalPages(pageCount)
                .processedPages(0)
                .status(Document.ProcessingStatus.UPLOADED)
                .uploadedAt(LocalDateTime.now())
                .build();

        document = documentRepository.save(document);

        log.info("Document uploaded successfully: {} (ID: {})", filename, document.getId());

        return UploadResponse.builder()
                .documentId(document.getId())
                .filename(file.getOriginalFilename())
                .status(document.getStatus().toString())
                .message("Document uploaded successfully. Processing will start shortly.")
                .uploadedAt(document.getUploadedAt())
                .build();
    }

    /**
     * Process document asynchronously
     */
    @Async("taskExecutor")
    @Transactional
    public void processDocument(Long documentId) {
        log.info("Starting processing for document ID: {}", documentId);

        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));

        try {
            // Update status
            document.setStatus(Document.ProcessingStatus.PROCESSING);
            documentRepository.save(document);

            File pdfFile = new File(document.getFilepath());

            // Extract text from all pages using OCR
            List<OcrPageResult> ocrResults = pdfProcessingService.processPdfFile(pdfFile);

            int totalChunks = 0;

            // Process each page
            for (OcrPageResult pageResult : ocrResults) {
                String pageText = pageResult.getText();
                
                if (pageText == null || pageText.trim().isEmpty()) {
                    continue;
                }

                // Chunk the text
                List<TextChunkingService.TextChunk> chunks =
                        textChunkingService.chunkText(pageText, pageResult.getPageNumber());
                //List<String> chunks = textChunkingService.chunkText(pageText, chunkSize, 50);

                // Process each chunk
                for (TextChunkingService.TextChunk chunk : chunks) {
                    try {
                        // Generate embedding
                        List<Double> embedding = textChunkingService.generateEmbedding(chunk.getContent());

                        // Save chunk to database
                        DocumentChunk documentChunk = DocumentChunk.builder()
                                .document(document)
                                .pageNumber(chunk.getPageNumber())
                                .content(chunk.getContent())
                                .chunkIndex(chunk.getChunkIndex())
                                .embedding(gson.toJson(embedding))
                                .build();

                        documentChunk = chunkRepository.save(documentChunk);

                        // Add to vector store
                        String vectorId = vectorStoreService.addVector(documentChunk, embedding);
                        documentChunk.setVectorId(vectorId);
                        chunkRepository.save(documentChunk);

                        totalChunks++;

                    } catch (Exception e) {
                        log.error("Error processing chunk {} for page {}: {}", 
                                chunk.getChunkIndex(), chunk.getPageNumber(), e.getMessage());
                    }
                }

                // Update processed pages count
                document.setProcessedPages(pageResult.getPageNumber());
                documentRepository.save(document);
            }

            // Mark as completed
            document.setStatus(Document.ProcessingStatus.COMPLETED);
            document.setProcessedAt(LocalDateTime.now());
            document.setTotalChunks(totalChunks);
            documentRepository.save(document);

            log.info("Document {} processed successfully. Total chunks: {}", documentId, totalChunks);

        } catch (Exception e) {
            log.error("Error processing document {}: {}", documentId, e.getMessage(), e);
            
            document.setStatus(Document.ProcessingStatus.FAILED);
            document.setErrorMessage(e.getMessage());
            documentRepository.save(document);
        }
    }

    /**
     * Query documents using RAG
     */
    @Transactional(readOnly = true)
    public QueryResponse queryDocuments(QueryRequest request) throws IOException {
        long startTime = System.currentTimeMillis();
        
        log.info("Processing query: {}", request.getQuestion());

        // Generate embedding for the question
        List<Double> queryEmbedding = textChunkingService.generateEmbedding(request.getQuestion());

        // Search for similar chunks
        List<VectorStoreService.SearchResult> searchResults = vectorStoreService.search(
                queryEmbedding,
                request.getTopK() != null ? request.getTopK() : 5,
                request.getDocumentIds()
        );

        if (searchResults.isEmpty()) {
            return QueryResponse.builder()
                    .answer("I couldn't find any relevant information in the documents to answer your question.")
                    .sources(new ArrayList<>())
                    .model(ollamaService.toString())
                    .processingTimeMs(System.currentTimeMillis() - startTime)
                    .build();
        }

        // Prepare context from search results
        List<String> contextChunks = searchResults.stream()
                .map(result -> String.format("Page %d: %s", result.getPageNumber(), result.getContent()))
                .collect(Collectors.toList());

        // Generate answer using Ollama
        String answer = ollamaService.generateWithContext(request.getQuestion(), contextChunks);

        // Prepare source references
        List<SourceReference> sources = searchResults.stream()
                .map(result -> SourceReference.builder()
                        .filename(result.getMetadata().get("filename"))
                        .page(result.getPageNumber())
                        .content(result.getContent().length() > 200 
                                ? result.getContent().substring(0, 200) + "..." 
                                : result.getContent())
                        .relevanceScore(result.getScore())
                        .build())
                .collect(Collectors.toList());

        long processingTime = System.currentTimeMillis() - startTime;

        return QueryResponse.builder()
                .answer(answer)
                .sources(sources)
                .model("ollama/" + ollamaService.toString())
                .processingTimeMs(processingTime)
                .build();
    }

    /**
     * Get document processing status
     */
    @Transactional(readOnly = true)
    public ProcessingStatusResponse getDocumentStatus(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));

        return ProcessingStatusResponse.builder()
                .documentId(document.getId())
                .filename(document.getOriginalFilename())
                .status(document.getStatus().toString())
                .totalPages(document.getTotalPages())
                .processedPages(document.getProcessedPages())
                .totalChunks(document.getTotalChunks())
                .uploadedAt(document.getUploadedAt())
                .processedAt(document.getProcessedAt())
                .errorMessage(document.getErrorMessage())
                .build();
    }

    /**
     * List all documents
     */
    @Transactional(readOnly = true)
    public List<ProcessingStatusResponse> listDocuments() {
        return documentRepository.findAll().stream()
                .map(doc -> ProcessingStatusResponse.builder()
                        .documentId(doc.getId())
                        .filename(doc.getOriginalFilename())
                        .status(doc.getStatus().toString())
                        .totalPages(doc.getTotalPages())
                        .processedPages(doc.getProcessedPages())
                        .totalChunks(doc.getTotalChunks())
                        .uploadedAt(doc.getUploadedAt())
                        .processedAt(doc.getProcessedAt())
                        .build())
                .collect(Collectors.toList());
    }

    /**
     * Delete document and its chunks
     */
    @Transactional
    public void deleteDocument(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));

        // Delete from vector store
        vectorStoreService.deleteByDocumentId(documentId);

        // Delete chunks
        chunkRepository.deleteByDocumentId(documentId);

        // Delete file
        try {
            Files.deleteIfExists(Paths.get(document.getFilepath()));
        } catch (IOException e) {
            log.error("Error deleting file: {}", e.getMessage());
        }

        // Delete document record
        documentRepository.delete(document);

        log.info("Document {} deleted successfully", documentId);
    }
}
