package com.courtrecords.pdfocr.service;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Pluggable OCR engine interface.
 * Implementations are activated via {@code ocr.engine} property.
 */
public interface OcrEngine {

    /**
     * Perform OCR on an image file
     */
    String performOcr(File imageFile) throws IOException;

    /**
     * Perform OCR on a BufferedImage
     */
    String performOcr(BufferedImage image) throws IOException;

    /**
     * Check if the OCR backend is reachable
     */
    boolean isHealthy();

    /**
     * Human-readable engine identifier for logging
     */
    String getEngineName();
}
