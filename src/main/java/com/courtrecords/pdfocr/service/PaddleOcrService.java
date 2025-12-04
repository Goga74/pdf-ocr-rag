package com.courtrecords.pdfocr.service;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Service for interacting with PaddleOCR-VL API
 */
@Service
@Slf4j
public class PaddleOcrService {

    @Value("${paddleocr.api.url}")
    private String paddleOcrUrl;

    @Value("${paddleocr.api.timeout}")
    private long timeout;

    private final OkHttpClient client;
    private final Gson gson;

    public PaddleOcrService() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
        this.gson = new Gson();
    }

    /**
     * Perform OCR on an image file
     */
    public String performOcr(File imageFile) throws IOException {
        log.debug("Performing OCR on image: {}", imageFile.getName());
        
        BufferedImage image = ImageIO.read(imageFile);
        String base64Image = convertImageToBase64(image);
        
        return performOcrOnBase64(base64Image);
    }

    /**
     * Perform OCR on a BufferedImage
     */
    public String performOcr(BufferedImage image) throws IOException {
        log.debug("Performing OCR on BufferedImage");
        
        String base64Image = convertImageToBase64(image);
        return performOcrOnBase64(base64Image);
    }

    /**
     * Perform OCR on base64 encoded image
     */
    private String performOcrOnBase64(String base64Image) throws IOException {
        JsonObject requestBody = new JsonObject();
        
        JsonArray images = new JsonArray();
        images.add(base64Image);
        requestBody.add("images", images);

        RequestBody body = RequestBody.create(
                requestBody.toString(),
                MediaType.parse("application/json")
        );

        Request request = new Request.Builder()
                .url(paddleOcrUrl)
                .post(body)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("PaddleOCR API failed: " + response.code());
            }

            String responseBody = response.body().string();
            log.debug("PaddleOCR response: {}", responseBody);

            return parseOcrResponse(responseBody);
        }
    }

    /**
     * Parse OCR response and extract text
     */
    private String parseOcrResponse(String jsonResponse) {
        JsonObject response = gson.fromJson(jsonResponse, JsonObject.class);
        
        JsonArray results = response.getAsJsonArray("results");
        if (results == null || results.size() == 0) {
            return "";
        }

        JsonObject result = results.get(0).getAsJsonObject();
        JsonArray data = result.getAsJsonArray("data");
        
        if (data == null || data.size() == 0) {
            return "";
        }

        StringBuilder extractedText = new StringBuilder();
        
        for (int i = 0; i < data.size(); i++) {
            JsonObject textBlock = data.get(i).getAsJsonObject();
            String text = textBlock.get("text").getAsString();
            extractedText.append(text).append("\n");
        }

        return extractedText.toString().trim();
    }

    /**
     * Convert BufferedImage to base64 string
     */
    private String convertImageToBase64(BufferedImage image) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);
        byte[] imageBytes = baos.toByteArray();
        return Base64.getEncoder().encodeToString(imageBytes);
    }

    /**
     * Check if PaddleOCR service is available
     */
    public boolean isAvailable() {
        try {
            Request request = new Request.Builder()
                    .url(paddleOcrUrl.replace("/predict/ocr_system", "/"))
                    .get()
                    .build();

            try (Response response = client.newCall(request).execute()) {
                return response.isSuccessful();
            }
        } catch (Exception e) {
            log.error("PaddleOCR service is not available", e);
            return false;
        }
    }
}
