package com.courtrecords.pdfocr.service;

import com.courtrecords.pdfocr.model.DTOs.OcrPageResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Service for processing PDF files
 * Converts PDF pages to images and extracts text using a pluggable OCR engine
 */
@Service
@Slf4j
public class PdfProcessingService {

    private final OcrEngine ocrEngine;

    public PdfProcessingService(OcrEngine ocrEngine) {
        this.ocrEngine = ocrEngine;
    }

    @Value("${upload.temp-directory}")
    private String tempDirectory;

    private static final int DPI = 300; // High DPI for better OCR quality
    private static final int TEXT_THRESHOLD = 50; // Minimum characters to consider as valid text

    /**
     * Process entire PDF file and extract text from all pages
     */
    public List<OcrPageResult> processPdfFile(File pdfFile) throws IOException {
        log.info("Processing PDF file: {}", pdfFile.getName());
        
        List<OcrPageResult> results = new ArrayList<>();
        
        try (PDDocument document = PDDocument.load(pdfFile)) {
            PDFRenderer pdfRenderer = new PDFRenderer(document);
            int totalPages = document.getNumberOfPages();
            
            log.info("Total pages to process: {}", totalPages);
            
            for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
                long startTime = System.currentTimeMillis();
                
                try {
                    OcrPageResult pageResult = processPage(pdfRenderer, pageIndex);
                    results.add(pageResult);
                    
                    long processingTime = System.currentTimeMillis() - startTime;
                    log.info("Processed page {}/{} in {} ms", 
                            pageIndex + 1, totalPages, processingTime);
                    
                } catch (Exception e) {
                    log.error("Error processing page {}: {}", pageIndex + 1, e.getMessage());
                    
                    // Add failed page result
                    results.add(OcrPageResult.builder()
                            .pageNumber(pageIndex + 1)
                            .text("")
                            .usedOcr(true)
                            .processingTimeMs(System.currentTimeMillis() - startTime)
                            .build());
                }
            }
        }
        
        return results;
    }

    /**
     * Process a single page from PDF
     */
    private OcrPageResult processPage(PDFRenderer pdfRenderer, int pageIndex) throws IOException {
        long startTime = System.currentTimeMillis();
        
        // Convert PDF page to high-resolution image
        BufferedImage image = pdfRenderer.renderImageWithDPI(pageIndex, DPI, ImageType.RGB);
        
        // Perform OCR on the image
        String extractedText = ocrEngine.performOcr(image);
        
        long processingTime = System.currentTimeMillis() - startTime;
        
        return OcrPageResult.builder()
                .pageNumber(pageIndex + 1)
                .text(extractedText)
                .usedOcr(true)
                .processingTimeMs(processingTime)
                .build();
    }

    /**
     * Get total number of pages in PDF
     */
    public int getPageCount(File pdfFile) throws IOException {
        try (PDDocument document = PDDocument.load(pdfFile)) {
            return document.getNumberOfPages();
        }
    }

    /**
     * Extract text from specific page range
     */
    public List<OcrPageResult> processPageRange(File pdfFile, int startPage, int endPage) throws IOException {
        log.info("Processing PDF pages {} to {}", startPage, endPage);
        
        List<OcrPageResult> results = new ArrayList<>();
        
        try (PDDocument document = PDDocument.load(pdfFile)) {
            PDFRenderer pdfRenderer = new PDFRenderer(document);
            int totalPages = document.getNumberOfPages();
            
            // Validate page range
            startPage = Math.max(0, startPage);
            endPage = Math.min(totalPages - 1, endPage);
            
            for (int pageIndex = startPage; pageIndex <= endPage; pageIndex++) {
                try {
                    OcrPageResult pageResult = processPage(pdfRenderer, pageIndex);
                    results.add(pageResult);
                } catch (Exception e) {
                    log.error("Error processing page {}: {}", pageIndex + 1, e.getMessage());
                }
            }
        }
        
        return results;
    }

    /**
     * Validate if file is a valid PDF
     */
    public boolean isValidPdf(File file) {
        try (PDDocument document = PDDocument.load(file)) {
            return document.getNumberOfPages() > 0;
        } catch (Exception e) {
            log.error("Invalid PDF file: {}", e.getMessage());
            return false;
        }
    }
}
