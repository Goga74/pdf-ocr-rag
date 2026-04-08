# PDF OCR RAG System - User Guide

## Overview

This system is an intelligent document processing application that extracts text from PDF files using OCR (Optical Character Recognition) and enables natural language queries using RAG (Retrieval-Augmented Generation) technology.

**Key Features:**
- ✅ PDF document upload and processing
- ✅ High-quality OCR text extraction (EasyOCR)
- ✅ Intelligent text chunking and vector storage
- ✅ Natural language queries with context-aware answers
- ✅ Source attribution for all responses

---

## System Architecture

```
┌─────────────┐
│  PDF File   │
└──────┬──────┘
       │
       ▼
┌─────────────────────────────────────┐
│  Spring Boot Application (Port 8080)│
│  ┌─────────────────────────────┐   │
│  │  Document Upload Service    │   │
│  └───────────┬─────────────────┘   │
│              │                      │
│              ▼                      │
│  ┌─────────────────────────────┐   │
│  │  PDF → Images (300 DPI)     │   │
│  └───────────┬─────────────────┘   │
└──────────────┼──────────────────────┘
               │
               ▼
┌──────────────────────────────────┐
│  EasyOCR Server (Port 8866)      │
│  - Python Flask Application      │
│  - CPU-based OCR processing      │
│  - English language support      │
└───────────┬──────────────────────┘
            │
            │ Extracted Text
            ▼
┌─────────────────────────────────────┐
│  Text Processing Pipeline           │
│  ┌─────────────────────────────┐   │
│  │  Text Chunking Service      │   │
│  │  - Chunk size: 500 chars    │   │
│  │  - Overlap: 50 chars        │   │
│  │  - Max chunks: 1000         │   │
│  └───────────┬─────────────────┘   │
│              │                      │
│              ▼                      │
│  ┌─────────────────────────────┐   │
│  │  Embedding Generation       │───┤
│  └─────────────────────────────┘   │
└─────────────────────────────────────┘
                                      │
                                      ▼
                        ┌──────────────────────────┐
                        │  Ollama (Port 11434)     │
                        │  - llama3.1:8b (4.9 GB)  │
                        │  - nomic-embed-text      │
                        │    (274 MB)              │
                        └────────┬─────────────────┘
                                 │
                                 │ Embeddings
                                 ▼
                        ┌─────────────────────────┐
                        │  In-Memory Vector Store │
                        │  - Cosine similarity    │
                        │  - Fast retrieval       │
                        └────────┬────────────────┘
                                 │
                                 │ Query Processing
                                 ▼
                        ┌─────────────────────────┐
                        │  RAG Query Engine       │
                        │  1. Generate query      │
                        │     embedding           │
                        │  2. Find top-K similar  │
                        │     chunks (default: 5) │
                        │  3. Build context       │
                        │  4. LLM generates       │
                        │     answer              │
                        └─────────────────────────┘
```

---

## Technology Stack

### Backend
- **Java 17+** (OpenJDK)
- **Spring Boot 2.7.18**
- **Maven** for dependency management
- **H2 Database** (embedded, in-memory)
- **JPA/Hibernate** for data persistence

### OCR Component
- **Python 3.12**
- **Flask** web framework
- **EasyOCR** for text recognition
- **Pillow** for image processing
- **NumPy** for array operations

### AI/ML Components
- **Ollama** (native Windows service)
  - **llama3.1:8b** - Large Language Model for text generation
  - **nomic-embed-text** - Embedding model for vector generation
- **In-Memory Vector Store** - Fast similarity search

### Development Tools
- **IntelliJ IDEA** - IDE
- **PowerShell** - Command line interface
- **curl** - HTTP client for API testing

---

## System Requirements

### Hardware
- **CPU:** Multi-core processor (OCR is CPU-intensive)
- **RAM:** Minimum 4 GB for JVM (8 GB recommended)
- **Disk:** 10 GB free space (for Ollama models and temporary files)

### Software
- **Windows 10/11**
- **Java 17+ (OpenJDK)**
- **Python 3.12**
- **Ollama for Windows**
- **Docker Desktop** (optional, not required for current setup)

---

## Installation & Setup

### 1. Install Prerequisites

**Java 17+ (OpenJDK):**
```powershell
# Download from: https://adoptium.net/temurin/releases/?version=17
# Install with options:
# ✅ Set JAVA_HOME variable
# ✅ Add to PATH
```

**Python 3.12:**
```powershell
# Download from: https://www.python.org/downloads/
# Install with options:
# ✅ Add Python to PATH
# ✅ Install pip
```

**Ollama:**
```powershell
# Download from: https://ollama.com/download/OllamaSetup.exe
# Install - it runs as a Windows service automatically
```

### 2. Install Ollama Models

```powershell
# Large Language Model (4.9 GB)
ollama pull llama3.1:8b

# Embedding Model (274 MB)
ollama pull nomic-embed-text

# Verify installation
ollama list
```

### 3. Install Python Dependencies

```powershell
cd C:\Users\igor.zamiatin\pdf-ocr-rag

# Install EasyOCR and dependencies
pip install flask pillow numpy easyocr
```

### 4. Configure Application

**Create required directories:**
```powershell
cd C:\Users\igor.zamiatin\pdf-ocr-rag
mkdir uploads
mkdir temp
mkdir uploads\dev
mkdir temp\dev
```

**Update `application.yml`:**
```yaml
upload:
  directory: C:/Users/igor.zamiatin/pdf-ocr-rag/uploads
  temp-directory: C:/Users/igor.zamiatin/pdf-ocr-rag/temp
```

### 5. Configure IntelliJ IDEA

**Set Java 17:**
- File → Project Structure (Ctrl+Alt+Shift+S)
- Project → Project SDK: Java 17
- Project language level: 17
- Apply → OK

**Set VM Options:**
- Run → Edit Configurations
- VM options: `-Xmx4096m -Xms1024m`
- Apply → OK

---

## Running the System

### Step 1: Start EasyOCR Server

```powershell
cd C:\Users\igor.zamiatin\pdf-ocr-rag
python ocr_server.py
```

**Expected output:**
```
Initializing EasyOCR...
Using CPU. Note: This module is much faster with a GPU.
EasyOCR ready!
Starting OCR server on http://localhost:8866
 * Running on all addresses (0.0.0.0)
 * Running on http://127.0.0.1:8866
```

**⚠️ Keep this window open!**

### Step 2: Verify Ollama is Running

```powershell
# Check service status
ollama --version

# Test API
curl.exe http://localhost:11434/
# Should return: "Ollama is running"
```

### Step 3: Start Spring Boot Application

**Option A: From IntelliJ IDEA**
- Open project in IntelliJ IDEA
- Run → Run 'PdfOcrRagApplication' (▶️ green arrow)
- Wait for: `Started PdfOcrRagApplication in X.XXX seconds`

**Option B: From Command Line**
```powershell
cd C:\Users\igor.zamiatin\pdf-ocr-rag
mvn spring-boot:run
```

### Step 4: Verify System Health

```powershell
curl.exe http://localhost:8080/api/system/health
```

**Expected response:**
```json
{
  "paddleOcr": {"status": "UP", "available": true},
  "ollama": {"status": "UP", "available": true},
  "vectorStore": {"status": "UP", "vectorCount": 0},
  "status": "UP"
}
```

---

## Usage Guide

### Uploading a Document

```powershell
curl.exe -X POST http://localhost:8080/api/documents/upload `
  -F "file=@C:\Temp\6\MJ-05302-TR-0003105-2025.pdf"
```

**Response:**
```json
{
  "documentId": 1,
  "filename": "MJ-05302-TR-0003105-2025.pdf",
  "status": "UPLOADED",
  "message": "Document uploaded successfully. Processing will start shortly.",
  "uploadedAt": "2025-12-04T10:41:33.893"
}
```

### Monitoring Processing Status

**PowerShell Script (`mon.ps1`):**
```powershell
param([int]$docId = 1)

Write-Host "`nProcessing document ID: $docId`n" -ForegroundColor Cyan

while ($true) {
    $response = curl.exe -s "http://localhost:8080/api/documents/$docId/status"
    $status = $response | ConvertFrom-Json
    
    $time = Get-Date -Format "HH:mm:ss"
    Write-Host "[$time] Status: $($status.status) | Pages: $($status.processedPages)/$($status.totalPages) | Chunks: $($status.totalChunks)"
    
    if ($status.status -eq "COMPLETED") {
        Write-Host "`n✓ Processing completed!" -ForegroundColor Green
        break
    }
    
    if ($status.status -eq "FAILED") {
        Write-Host "`n✗ Processing failed!" -ForegroundColor Red
        break
    }
    
    Start-Sleep -Seconds 5
}
```

**Usage:**
```powershell
.\mon.ps1 1
```

### Querying Documents

![Query Example](image__5_.png)
*Figure 1: Creating and executing a query in PowerShell*

![Query Response](image__4_.png)
*Figure 2: System response with answer and processing details*

**PowerShell Query:**
```powershell
$body = @{ 
    question = "What are all the fines and fees? List each amount." 
} | ConvertTo-Json

$result = Invoke-RestMethod `
    -Uri "http://localhost:8080/api/documents/query" `
    -Method Post `
    -Body $body `
    -ContentType "application/json"

# Display answer
Write-Host "`n========== ANSWER ==========" -ForegroundColor Cyan
Write-Host $result.answer -ForegroundColor White

# Display sources
Write-Host "`n========== SOURCES ==========" -ForegroundColor Cyan
foreach ($source in $result.sources) {
    Write-Host "Page $($source.page): Score $([math]::Round($source.relevanceScore, 3))" -ForegroundColor Yellow
    Write-Host "  $($source.content.Substring(0, 100))...`n" -ForegroundColor Gray
}

Write-Host "Processing time: $($result.processingTimeMs) ms" -ForegroundColor Green
```

**Example Response:**
```json
{
  "answer": "Based on Document 4, the following are the fines and fees:...",
  "sources": [
    {
      "filename": "MJ-05302-TR-0003105-2025.pdf",
      "page": 1,
      "content": "er, Zachary W:\nDefendant\nGarcia, Joseph Anthony...",
      "relevanceScore": 0.5723841790414393
    }
  ],
  "processingTimeMs": 55246
}
```

### Example Queries

**1. Document Summary:**
```powershell
$body = @{ question = "What is this document about? Give me a summary." } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/documents/query" -Method Post -Body $body -ContentType "application/json"
```

**2. Specific Information:**
```powershell
$body = @{ question = "Who is the defendant and what are the charges?" } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/documents/query" -Method Post -Body $body -ContentType "application/json"
```

**3. Timeline Creation:**
```powershell
$body = @{ question = "Create a timeline of all events with dates." } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/documents/query" -Method Post -Body $body -ContentType "application/json"
```

**4. Financial Details:**
```powershell
$body = @{ question = "List all fines, fees, and payment amounts in detail." } | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/documents/query" -Method Post -Body $body -ContentType "application/json"
```

---

## API Reference

### Document Management

**Upload Document:**
```
POST /api/documents/upload
Content-Type: multipart/form-data
Body: file=@path/to/document.pdf
```

**Get Document Status:**
```
GET /api/documents/{id}/status
```

**List All Documents:**
```
GET /api/documents
```

**Delete Document:**
```
DELETE /api/documents/{id}
```

### Query Operations

**Query Documents:**
```
POST /api/documents/query
Content-Type: application/json
Body: {
  "question": "Your question here",
  "topK": 5,              // Optional, default: 5
  "documentIds": [1, 2]   // Optional, default: all documents
}
```

### System Information

**Health Check:**
```
GET /api/system/health
```

**List Models:**
```
GET /api/system/models
```

**System Statistics:**
```
GET /api/system/stats
```

---

## Processing Pipeline Details

### 1. Document Upload
- User uploads PDF file
- File saved to `uploads/` directory
- Document record created in database with status "UPLOADED"
- Async processing task scheduled

### 2. PDF to Images
- Each page converted to high-resolution image (300 DPI)
- Images stored temporarily for OCR processing

### 3. OCR Processing
- Each image sent to EasyOCR server (port 8866)
- Text extracted with bounding box information
- Processing time: ~35-40 seconds per page (CPU mode)
- Results returned as JSON

### 4. Text Chunking
- Extracted text split into overlapping chunks
- Chunk size: 500 characters
- Overlap: 50 characters
- Maximum chunks: 1000 per document (memory protection)
- Chunks < 10 characters discarded

### 5. Embedding Generation
- Each chunk sent to Ollama for embedding generation
- Model: nomic-embed-text
- Vector dimension: 768
- Embeddings stored in in-memory vector store

### 6. Query Processing
- User question converted to embedding vector
- Cosine similarity search finds top-K relevant chunks (default: 5)
- Context built from retrieved chunks
- LLM generates answer using context
- Response includes answer, sources, and relevance scores

---

## Performance Metrics

### Processing Times (2-page document, Example: MJ-05302-TR-0003105-2025.pdf)

- **OCR per page:** ~38 seconds (CPU mode)
- **Total OCR:** ~76 seconds (2 pages)
- **Chunking:** <1 second
- **Embedding generation:** ~2-3 seconds per chunk
- **Total chunks created:** 10
- **Total processing time:** ~90 seconds

### Query Performance
- **Embedding generation:** <1 second
- **Vector search:** <100 ms
- **LLM generation:** 50-60 seconds
- **Total query time:** 50-60 seconds

### Memory Usage
- **JVM heap:** 4 GB configured (-Xmx4096m)
- **Ollama models in memory:** ~5.2 GB (llama3.1:8b + embeddings)
- **Vector store:** ~10 MB per 100 chunks
- **Total system memory:** ~10-12 GB recommended

---

## Troubleshooting

### Problem: OutOfMemoryError

**Symptoms:**
```
java.lang.OutOfMemoryError: Java heap space
```

**Solution:**
Increase JVM memory in IntelliJ IDEA:
- Run → Edit Configurations
- VM options: `-Xmx4096m -Xms1024m` (or higher)

### Problem: EasyOCR Server Not Responding

**Symptoms:**
```
paddleOcr: {"status": "DOWN", "available": false}
```

**Solution:**
1. Check if OCR server is running: `curl.exe http://localhost:8866/`
2. Restart OCR server: `python ocr_server.py`
3. Verify port 8866 is not in use

### Problem: Ollama Connection Failed

**Symptoms:**
```
ollama: {"status": "DOWN", "available": false}
```

**Solution:**
1. Check Ollama service: `ollama --version`
2. Test API: `curl.exe http://localhost:11434/`
3. Verify models installed: `ollama list`
4. Restart Ollama service if needed

### Problem: Slow Query Response

**Causes:**
- CPU-bound LLM inference (llama3.1:8b running on CPU)
- Large context size (many chunks retrieved)

**Solutions:**
- Reduce topK parameter in queries (default: 5)
- Use GPU for faster inference (if available)
- Consider using smaller model (llama3.1:3b)

### Problem: Document Processing Stuck

**Symptoms:**
Status remains "UPLOADED" for extended time

**Solution:**
1. Check Spring Boot logs for errors
2. Verify EasyOCR server is responding
3. Check system memory availability
4. Delete stuck document and re-upload:
```powershell
curl.exe -X DELETE http://localhost:8080/api/documents/{id}
curl.exe -X POST http://localhost:8080/api/documents/upload -F "file=@path/to/file.pdf"
```

---

## Best Practices

### For Optimal Performance

1. **Keep EasyOCR Server Running:** Start it once and leave running for multiple document processing sessions

2. **Monitor Memory Usage:** For large documents or many concurrent documents, increase JVM heap size

3. **Use Specific Questions:** More specific queries return better, focused answers

4. **Leverage Source Attribution:** Check relevance scores to verify answer quality

5. **Batch Processing:** Upload multiple documents and query them together for comparative analysis

### For Better Query Results

1. **Be Specific:** "What fines were imposed?" vs "Tell me about the document"

2. **Use Context:** "According to the traffic citation, what was the violation date?"

3. **Ask Follow-up Questions:** Build on previous queries for deeper understanding

4. **Request Structure:** "List all dates and events in chronological order"

---

## Security Considerations

### Current Implementation

- **Local deployment only:** All components run on localhost
- **No authentication:** API endpoints are open (suitable for development)
- **Temporary file cleanup:** Files removed after processing
- **In-memory storage:** Vector store and embeddings not persisted

### Production Recommendations

1. **Add Authentication:** Implement JWT or OAuth2 for API access
2. **Enable HTTPS:** Use SSL/TLS for encrypted communication
3. **Input Validation:** Sanitize file uploads and query inputs
4. **Rate Limiting:** Prevent abuse of OCR and LLM resources
5. **Persistent Storage:** Consider PostgreSQL + pgvector for production
6. **Access Control:** Implement document-level permissions

---

## Future Enhancements

### Planned Features

1. **Multi-language Support:** Extend OCR to support Russian, Estonian, etc.
2. **GPU Acceleration:** Optimize OCR and LLM inference with CUDA
3. **Document Comparison:** Compare multiple documents side-by-side
4. **Export Functionality:** Save extracted text to TXT/DOCX/HTML
5. **Batch Upload:** Process multiple PDFs simultaneously
6. **Web UI:** Replace PowerShell with user-friendly web interface
7. **Document Versioning:** Track changes and updates to documents
8. **Advanced Search:** Boolean operators, phrase matching, filters

### Technical Improvements

1. **Persistent Vector Store:** Replace in-memory with Qdrant/Weaviate
2. **Streaming Responses:** Real-time LLM output streaming
3. **Caching:** Cache embeddings and frequent queries
4. **Horizontal Scaling:** Kubernetes deployment for load distribution
5. **Monitoring:** Prometheus + Grafana for system metrics

---

## Conclusion

This PDF OCR RAG system provides an intelligent way to extract, store, and query information from PDF documents using state-of-the-art AI technologies. The combination of EasyOCR for text extraction, Ollama for embeddings and language generation, and Spring Boot for orchestration creates a powerful, locally-deployable document intelligence platform.

**Key Advantages:**
- ✅ **Privacy:** All processing happens locally, no cloud dependencies
- ✅ **Accuracy:** High-quality OCR with context-aware answers
- ✅ **Source Attribution:** Every answer includes source references
- ✅ **Scalability:** Can handle documents with hundreds of pages
- ✅ **Extensibility:** Modular architecture allows easy enhancements

**System Status:** ✅ Fully operational and tested with real court documents

For questions or issues, check the troubleshooting section or review Spring Boot application logs for detailed error messages.

---

**Project Location:** `C:\Users\igor.zamiatin\pdf-ocr-rag\`

**Contact Information:** igor.zamiatin@hireright.com

**Last Updated:** December 4, 2025
