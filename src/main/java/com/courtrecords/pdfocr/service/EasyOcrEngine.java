package com.courtrecords.pdfocr.service;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * OCR engine backed by EasyOCR server (ocr_server.py).
 * Activated when {@code ocr.engine=easyocr} (default).
 */
@Service
@Slf4j
@ConditionalOnProperty(name = "ocr.engine", havingValue = "easyocr", matchIfMissing = true)
public class EasyOcrEngine implements OcrEngine {

    @Value("${ocr.url}")
    private String ocrUrl;

    @Value("${ocr.timeout-seconds:120}")
    private long timeoutSeconds;

    private final OkHttpClient client;
    private final Gson gson;

    public EasyOcrEngine() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
        this.gson = new Gson();
    }

    @PostConstruct
    void logInit() {
        log.info("OCR engine initialized: {} at {}", getEngineName(), ocrUrl);
    }

    @Override
    public String getEngineName() {
        return "easyocr";
    }

    @Override
    public String performOcr(File imageFile) throws IOException {
        log.debug("Performing OCR on image: {}", imageFile.getName());

        BufferedImage image = ImageIO.read(imageFile);
        String base64Image = convertImageToBase64(image);

        return performOcrOnBase64(base64Image);
    }

    @Override
    public String performOcr(BufferedImage image) throws IOException {
        log.debug("Performing OCR on BufferedImage");

        String base64Image = convertImageToBase64(image);
        return performOcrOnBase64(base64Image);
    }

    @Override
    public boolean isHealthy() {
        try {
            Request request = new Request.Builder()
                    .url(ocrUrl.replace("/predict/ocr_system", "/"))
                    .get()
                    .build();

            try (Response response = client.newCall(request).execute()) {
                return response.isSuccessful();
            }
        } catch (Exception e) {
            log.error("{} service is not available", getEngineName(), e);
            return false;
        }
    }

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
                .url(ocrUrl)
                .post(body)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("OCR API failed: " + response.code());
            }

            String responseBody = response.body().string();
            log.debug("OCR response: {}", responseBody);

            return parseOcrResponse(responseBody);
        }
    }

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

    private String convertImageToBase64(BufferedImage image) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);
        byte[] imageBytes = baos.toByteArray();
        return Base64.getEncoder().encodeToString(imageBytes);
    }
}
