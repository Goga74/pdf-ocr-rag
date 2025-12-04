#!/bin/bash

# Setup script for PDF OCR RAG System

echo "================================"
echo "PDF OCR RAG System Setup"
echo "================================"

# Check if Docker is installed
if ! command -v docker &> /dev/null; then
    echo "Error: Docker is not installed. Please install Docker first."
    exit 1
fi

if ! command -v docker-compose &> /dev/null; then
    echo "Error: Docker Compose is not installed. Please install Docker Compose first."
    exit 1
fi

echo ""
echo "Step 1: Creating docker-compose.yml..."

cat > docker-compose.yml << 'EOF'
version: '3.8'

services:
  # PaddleOCR Service
  paddleocr:
    image: paddlepaddle/paddleocr:latest-gpu-cuda11.2-cudnn8
    container_name: paddleocr
    ports:
      - "8866:8866"
    command: paddleocr --lang=en --use_gpu=false --port=8866
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8866/"]
      interval: 30s
      timeout: 10s
      retries: 3

  # Ollama Service
  ollama:
    image: ollama/ollama:latest
    container_name: ollama
    ports:
      - "11434:11434"
    volumes:
      - ollama_data:/root/.ollama
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:11434/"]
      interval: 30s
      timeout: 10s
      retries: 3

  # ChromaDB Service (optional, for production)
  chromadb:
    image: chromadb/chroma:latest
    container_name: chromadb
    ports:
      - "8000:8000"
    volumes:
      - chroma_data:/chroma/chroma
    environment:
      - IS_PERSISTENT=TRUE
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8000/api/v1/heartbeat"]
      interval: 30s
      timeout: 10s
      retries: 3

volumes:
  ollama_data:
  chroma_data:
EOF

echo "✓ docker-compose.yml created"

echo ""
echo "Step 2: Starting services..."
docker-compose up -d

echo ""
echo "Waiting for services to be healthy..."
sleep 10

echo ""
echo "Step 3: Pulling Ollama models..."

# Wait for Ollama to be ready
max_attempts=30
attempt=0
while ! curl -s http://localhost:11434/ > /dev/null; do
    attempt=$((attempt + 1))
    if [ $attempt -ge $max_attempts ]; then
        echo "Error: Ollama service did not start in time"
        exit 1
    fi
    echo "Waiting for Ollama to be ready... (attempt $attempt/$max_attempts)"
    sleep 2
done

echo "Ollama is ready. Pulling models..."

# Pull LLM model
echo "Pulling llama3.1:8b (this may take several minutes)..."
docker exec ollama ollama pull llama3.1:8b

# Pull embedding model
echo "Pulling nomic-embed-text..."
docker exec ollama ollama pull nomic-embed-text

echo ""
echo "✓ All models downloaded"

echo ""
echo "================================"
echo "Setup Complete!"
echo "================================"
echo ""
echo "Services running:"
echo "  - PaddleOCR:  http://localhost:8866"
echo "  - Ollama:     http://localhost:11434"
echo "  - ChromaDB:   http://localhost:8000"
echo ""
echo "To check service health:"
echo "  docker-compose ps"
echo ""
echo "To view logs:"
echo "  docker-compose logs -f"
echo ""
echo "To stop services:"
echo "  docker-compose down"
echo ""
echo "Now you can build and run the Spring Boot application:"
echo "  mvn clean install"
echo "  mvn spring-boot:run"
echo ""
