# PDF OCR RAG System

Система распознавания PDF документов с использованием PaddleOCR-VL и локальной Ollama для RAG (Retrieval-Augmented Generation). Специально оптимизирована для работы с криминальными и судебными документами.

## Архитектура

```
PDF → PDFBox (PDF to Image) → PaddleOCR-VL → Text Extraction
                                                    ↓
                                          Text Chunking (500 chars, overlap 50)
                                                    ↓
                                          Ollama Embeddings
                                                    ↓
                                          Vector Store (In-Memory)
                                                    ↓
                                     RAG Query → Ollama LLM → Answer
```

## Технологии

- **Java 17+**
- **Spring Boot 2.7.18**
- **PaddleOCR-VL** - для OCR распознавания
- **Ollama** - локальный LLM для embeddings и генерации ответов
- **Apache PDFBox** - конвертация PDF в изображения
- **H2 Database** - хранение метаданных
- **In-Memory Vector Store** - хранение эмбеддингов

## Предварительные требования

### 1. Установка PaddleOCR

```bash
# Установка PaddlePaddle
pip install paddlepaddle-gpu  # или paddlepaddle для CPU

# Установка PaddleOCR
pip install paddleocr

# Запуск PaddleOCR как сервиса
hub install deploy/hubserving/ocr_system
hub serving start -m ocr_system -p 8866
```

Альтернативно, используйте Docker:

```bash
# Pull PaddleOCR Docker image
docker pull paddlepaddle/paddleocr:latest-gpu-cuda11.2-cudnn8

# Запуск PaddleOCR сервиса
docker run -d --name paddleocr \
  -p 8866:8866 \
  paddlepaddle/paddleocr:latest-gpu-cuda11.2-cudnn8 \
  paddleocr --lang=en --use_gpu=true --port=8866
```

### 2. Установка Ollama

```bash
# Linux
curl -fsSL https://ollama.com/install.sh | sh

# macOS
brew install ollama

# Windows
# Download from https://ollama.com/download
```

### 3. Установка моделей Ollama

```bash
# LLM модель для генерации ответов
ollama pull llama3.1:8b

# Embedding модель
ollama pull nomic-embed-text

# Запуск Ollama сервиса
ollama serve
```

## Установка и запуск

### 1. Клонирование проекта

```bash
git clone <repository-url>
cd pdf-ocr-rag
```

### 2. Сборка проекта

```bash
mvn clean install
```

### 3. Конфигурация

Отредактируйте `src/main/resources/application.yml`:

```yaml
# PaddleOCR Configuration
paddleocr:
  api:
    url: http://localhost:8866/predict/ocr_system
    timeout: 300000

# Ollama Configuration
ollama:
  api:
    base-url: http://localhost:11434
    model: llama3.1:8b
    embedding-model: nomic-embed-text
```

### 4. Запуск приложения

```bash
mvn spring-boot:run
```

Или запуск JAR:

```bash
java -jar target/pdf-ocr-rag-1.0.0-SNAPSHOT.jar
```

Приложение будет доступно на `http://localhost:8080`

## API Endpoints

### Загрузка документа

```bash
curl -X POST http://localhost:8080/api/documents/upload \
  -F "file=@/path/to/document.pdf"
```

Response:
```json
{
  "documentId": 1,
  "filename": "document.pdf",
  "status": "UPLOADED",
  "message": "Document uploaded successfully. Processing will start shortly.",
  "uploadedAt": "2025-12-04T10:30:00"
}
```

### Проверка статуса обработки

```bash
curl http://localhost:8080/api/documents/1/status
```

Response:
```json
{
  "documentId": 1,
  "filename": "document.pdf",
  "status": "COMPLETED",
  "totalPages": 10,
  "processedPages": 10,
  "totalChunks": 45,
  "uploadedAt": "2025-12-04T10:30:00",
  "processedAt": "2025-12-04T10:35:00"
}
```

### Запрос к документам (RAG)

```bash
curl -X POST http://localhost:8080/api/documents/query \
  -H "Content-Type: application/json" \
  -d '{
    "question": "What are the main charges in this case?",
    "topK": 5
  }'
```

Response:
```json
{
  "answer": "Based on the court documents, the main charges include...",
  "sources": [
    {
      "filename": "court_record.pdf",
      "page": 3,
      "content": "The defendant is charged with...",
      "relevanceScore": 0.89
    }
  ],
  "model": "ollama/llama3.1:8b",
  "processingTimeMs": 2345
}
```

### Список всех документов

```bash
curl http://localhost:8080/api/documents
```

### Удаление документа

```bash
curl -X DELETE http://localhost:8080/api/documents/1
```

### Проверка здоровья системы

```bash
curl http://localhost:8080/api/system/health
```

Response:
```json
{
  "paddleOcr": {
    "status": "UP",
    "available": true
  },
  "ollama": {
    "status": "UP",
    "available": true
  },
  "vectorStore": {
    "status": "UP",
    "vectorCount": 234
  },
  "status": "UP",
  "timestamp": 1733310000000
}
```

## Настройка для криминальных документов

### 1. Fine-tuning Ollama модели

Создайте специализированную модель для судебных документов:

```bash
# Создайте Modelfile
cat > Modelfile << EOF
FROM llama3.1:8b

# Параметры для юридических документов
PARAMETER temperature 0.3
PARAMETER top_p 0.9

# System prompt для судебных документов
SYSTEM """
You are a legal document analysis assistant specialized in court records and criminal case documents. 
You analyze court documents, case files, and legal proceedings with high accuracy.
Always cite page numbers and specific document sections in your answers.
Focus on factual information and legal terminology.
"""
EOF

# Создайте специализированную модель
ollama create court-llm -f Modelfile
```

Обновите `application.yml`:
```yaml
ollama:
  api:
    model: court-llm
```

### 2. Добавление юридической терминологии

Создайте файл с юридическими терминами для улучшения chunking:

```java
// В TextChunkingService.java
private static final Set<String> LEGAL_TERMS = Set.of(
    "defendant", "plaintiff", "prosecution", "court order",
    "verdict", "sentence", "indictment", "testimony", 
    "evidence", "jurisdiction", "appeal", "motion"
);

// Модифицируйте chunking для сохранения целостности юридических терминов
```

## Производительность

### Рекомендуемые ресурсы:

- **CPU**: 4+ cores
- **RAM**: 8GB+ (16GB рекомендуется для больших документов)
- **GPU**: Опционально для ускорения PaddleOCR (10-20x быстрее)
- **Disk**: 20GB+ для моделей и данных

### Оптимизация:

1. **Batch processing**: Обрабатывайте несколько страниц параллельно
2. **Кэширование**: Кэшируйте результаты OCR
3. **Vector Store**: Для production используйте ChromaDB или Qdrant вместо in-memory
4. **GPU acceleration**: Используйте GPU для PaddleOCR

## Production Deployment

### Замена In-Memory Vector Store на ChromaDB

1. Установите ChromaDB:
```bash
pip install chromadb
docker run -d -p 8000:8000 chromadb/chroma
```

2. Обновите конфигурацию:
```yaml
vectorstore:
  type: chromadb
  chromadb:
    url: http://localhost:8000
    collection: court_documents
```

3. Реализуйте ChromaDB клиент в `VectorStoreService`

### Docker Compose для всех сервисов

```yaml
version: '3.8'
services:
  paddleocr:
    image: paddlepaddle/paddleocr:latest
    ports:
      - "8866:8866"
    
  ollama:
    image: ollama/ollama:latest
    ports:
      - "11434:11434"
    volumes:
      - ollama_data:/root/.ollama
  
  chromadb:
    image: chromadb/chroma:latest
    ports:
      - "8000:8000"
  
  app:
    build: .
    ports:
      - "8080:8080"
    depends_on:
      - paddleocr
      - ollama
      - chromadb
    environment:
      - PADDLEOCR_URL=http://paddleocr:8866
      - OLLAMA_URL=http://ollama:11434
      - CHROMADB_URL=http://chromadb:8000

volumes:
  ollama_data:
```

## Troubleshooting

### PaddleOCR не отвечает
```bash
# Проверьте статус
curl http://localhost:8866/

# Перезапустите сервис
hub serving stop -m ocr_system
hub serving start -m ocr_system -p 8866
```

### Ollama модель не найдена
```bash
# Проверьте установленные модели
ollama list

# Установите нужную модель
ollama pull llama3.1:8b
```

### Медленная обработка
- Используйте GPU для PaddleOCR
- Уменьшите DPI (в `PdfProcessingService.java`)
- Увеличьте thread pool размер
- Используйте batch processing

## Лицензия

MIT License

## Контакты

Для вопросов и поддержки: [your-email@example.com]
