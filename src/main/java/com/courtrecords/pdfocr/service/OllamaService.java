package com.courtrecords.pdfocr.service;

import com.courtrecords.pdfocr.model.DTOs.*;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Service for interacting with Ollama API
 */
@Service
@Slf4j
public class OllamaService {

    @Value("${ollama.api.base-url}")
    private String ollamaBaseUrl;

    @Value("${ollama.api.model}")
    private String defaultModel;

    @Value("${ollama.api.embedding-model}")
    private String embeddingModel;

    @Value("${ollama.api.timeout}")
    private long timeout;

    private final OkHttpClient client;
    private final Gson gson;

    public OllamaService() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
        this.gson = new Gson();
    }

    /**
     * Generate text completion using Ollama
     */
    public String generate(String prompt) throws IOException {
        return generate(prompt, defaultModel, null);
    }

    /**
     * Generate text completion with custom model and options
     */
    public String generate(String prompt, String model, OllamaOptions options) throws IOException {
        log.debug("Generating text with model: {}", model);

        OllamaGenerateRequest request = OllamaGenerateRequest.builder()
                .model(model != null ? model : defaultModel)
                .prompt(prompt)
                .stream(false)
                .options(options != null ? options : getDefaultOptions())
                .build();

        String jsonRequest = gson.toJson(request);

        RequestBody body = RequestBody.create(
                jsonRequest,
                MediaType.parse("application/json")
        );

        Request httpRequest = new Request.Builder()
                .url(ollamaBaseUrl + "/api/generate")
                .post(body)
                .build();

        try (Response response = client.newCall(httpRequest).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Ollama API failed: " + response.code());
            }

            String responseBody = response.body().string();
            OllamaGenerateResponse genResponse = gson.fromJson(responseBody, OllamaGenerateResponse.class);
            
            return genResponse.getResponse();
        }
    }

    /**
     * Generate embeddings for text
     */
    public List<Double> generateEmbedding(String text) throws IOException {
        log.debug("Generating embedding for text of length: {}", text.length());

        JsonObject request = new JsonObject();
        request.addProperty("model", embeddingModel);
        request.addProperty("prompt", text);

        RequestBody body = RequestBody.create(
                request.toString(),
                MediaType.parse("application/json")
        );

        Request httpRequest = new Request.Builder()
                .url(ollamaBaseUrl + "/api/embeddings")
                .post(body)
                .build();

        try (Response response = client.newCall(httpRequest).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Ollama embeddings API failed: " + response.code());
            }

            String responseBody = response.body().string();
            JsonObject jsonResponse = gson.fromJson(responseBody, JsonObject.class);
            JsonArray embeddingArray = jsonResponse.getAsJsonArray("embedding");

            List<Double> embedding = new ArrayList<>();
            for (int i = 0; i < embeddingArray.size(); i++) {
                embedding.add(embeddingArray.get(i).getAsDouble());
            }

            return embedding;
        }
    }

    /**
     * Generate answer using RAG context
     */
    public String generateWithContext(String question, List<String> contextChunks) throws IOException {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a helpful assistant specialized in court records and legal documents. ");
        prompt.append("Answer the question based on the provided context. ");
        prompt.append("Cite page numbers when relevant.\n\n");
        prompt.append("Context:\n");
        
        for (int i = 0; i < contextChunks.size(); i++) {
            prompt.append("Document ").append(i + 1).append(":\n");
            prompt.append(contextChunks.get(i)).append("\n\n");
        }
        
        prompt.append("Question: ").append(question).append("\n\n");
        prompt.append("Answer:");

        return generate(prompt.toString());
    }

    /**
     * Check if Ollama service is available
     */
    public boolean isAvailable() {
        try {
            Request request = new Request.Builder()
                    .url(ollamaBaseUrl + "/api/tags")
                    .get()
                    .build();

            try (Response response = client.newCall(request).execute()) {
                return response.isSuccessful();
            }
        } catch (Exception e) {
            log.error("Ollama service is not available", e);
            return false;
        }
    }

    /**
     * List available models
     */
    public List<String> listModels() throws IOException {
        Request request = new Request.Builder()
                .url(ollamaBaseUrl + "/api/tags")
                .get()
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Failed to list models: " + response.code());
            }

            String responseBody = response.body().string();
            JsonObject jsonResponse = gson.fromJson(responseBody, JsonObject.class);
            JsonArray models = jsonResponse.getAsJsonArray("models");

            List<String> modelNames = new ArrayList<>();
            for (int i = 0; i < models.size(); i++) {
                JsonObject model = models.get(i).getAsJsonObject();
                modelNames.add(model.get("name").getAsString());
            }

            return modelNames;
        }
    }

    private OllamaOptions getDefaultOptions() {
        return OllamaOptions.builder()
                .temperature(0.7)
                .numPredict(1024)
                .topK(40)
                .topP(0.9)
                .build();
    }
}
