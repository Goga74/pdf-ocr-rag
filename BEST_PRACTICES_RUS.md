# Best Practices и Рекомендации

## Оптимизация для судебных документов

### 1. Настройка PaddleOCR для юридических документов

PaddleOCR поддерживает различные языки и параметры. Для судебных документов рекомендуется:

```bash
# Для документов на английском с юридической терминологией
paddleocr --lang=en --det_db_box_thresh=0.3 --rec_batch_num=6

# Для многоязычных документов (например, с латынью)
paddleocr --lang=en --use_angle_cls=true
```

### 2. Chunk Size для разных типов документов

```yaml
# Для коротких документов (протоколы, повестки)
rag:
  chunk:
    size: 300
    overlap: 30

# Для длинных документов (решения суда, экспертизы)
rag:
  chunk:
    size: 800
    overlap: 100
```

### 3. Специализированные промпты для Ollama

Создайте Modelfile с системным промптом для судебных документов:

```
FROM llama3.1:8b

PARAMETER temperature 0.2
PARAMETER top_p 0.85
PARAMETER top_k 30
PARAMETER num_ctx 4096

SYSTEM """
Вы - ассистент для анализа криминальных и судебных документов. 

Ваши задачи:
1. Точный анализ содержания судебных документов
2. Извлечение ключевых фактов: обвинения, доказательства, решения
3. Идентификация участников: обвиняемые, потерпевшие, свидетели
4. Хронология событий
5. Ссылки на статьи законодательства

Всегда цитируйте номера страниц и разделы документа.
Используйте юридическую терминологию точно.
При неуверенности указывайте на необходимость проверки оригинала.
"""
```

Создание модели:
```bash
ollama create court-analyzer -f Modelfile
```

## Производительность и масштабирование

### 1. Оптимизация обработки PDF

#### Параллельная обработка страниц
```java
// В PdfProcessingService.java
@Value("${processing.parallel.enabled:true}")
private boolean parallelProcessingEnabled;

@Value("${processing.parallel.threads:4}")
private int parallelThreads;

public List<OcrPageResult> processPdfFileParallel(File pdfFile) throws IOException {
    try (PDDocument document = PDDocument.load(pdfFile)) {
        PDFRenderer pdfRenderer = new PDFRenderer(document);
        int totalPages = document.getNumberOfPages();
        
        ExecutorService executor = Executors.newFixedThreadPool(parallelThreads);
        List<Future<OcrPageResult>> futures = new ArrayList<>();
        
        for (int i = 0; i < totalPages; i++) {
            final int pageIndex = i;
            futures.add(executor.submit(() -> processPage(pdfRenderer, pageIndex)));
        }
        
        List<OcrPageResult> results = new ArrayList<>();
        for (Future<OcrPageResult> future : futures) {
            results.add(future.get());
        }
        
        executor.shutdown();
        return results;
    }
}
```

#### Кэширование OCR результатов
```java
@Service
public class OcrCacheService {
    private final Cache<String, String> ocrCache;
    
    public OcrCacheService() {
        this.ocrCache = CacheBuilder.newBuilder()
            .maximumSize(1000)
            .expireAfterWrite(24, TimeUnit.HOURS)
            .build();
    }
    
    public String getCachedOcr(String pageHash) {
        return ocrCache.getIfPresent(pageHash);
    }
    
    public void cacheOcr(String pageHash, String text) {
        ocrCache.put(pageHash, text);
    }
}
```

### 2. Vector Store: переход на ChromaDB

Для production замените in-memory хранилище на ChromaDB:

```java
@Service
@Slf4j
public class ChromaDbVectorStore implements VectorStore {
    
    @Value("${vectorstore.chromadb.url}")
    private String chromaUrl;
    
    @Value("${vectorstore.chromadb.collection}")
    private String collectionName;
    
    private final OkHttpClient client;
    private final Gson gson;
    
    public void addVector(String id, List<Double> embedding, Map<String, Object> metadata) {
        JsonObject request = new JsonObject();
        request.addProperty("id", id);
        request.add("embedding", gson.toJsonTree(embedding));
        request.add("metadata", gson.toJsonTree(metadata));
        
        RequestBody body = RequestBody.create(
            request.toString(),
            MediaType.parse("application/json")
        );
        
        Request httpRequest = new Request.Builder()
            .url(chromaUrl + "/api/v1/collections/" + collectionName + "/add")
            .post(body)
            .build();
        
        // Execute request...
    }
    
    public List<SearchResult> search(List<Double> queryEmbedding, int topK) {
        // Implement similarity search...
    }
}
```

### 3. Database: переход на PostgreSQL

Для production замените H2 на PostgreSQL:

```yaml
# application-prod.yml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/pdfocr
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
    driver-class-name: org.postgresql.Driver
  
  jpa:
    database-platform: org.hibernate.dialect.PostgreSQLDialect
    properties:
      hibernate:
        jdbc:
          batch_size: 20
        order_inserts: true
        order_updates: true
```

Добавьте зависимость:
```xml
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <version>42.6.0</version>
</dependency>
```

## Мониторинг и логирование

### 1. Spring Boot Actuator

Добавьте мониторинг:
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,metrics,prometheus,info
  metrics:
    export:
      prometheus:
        enabled: true
```

### 2. Логирование обработки

```java
@Aspect
@Component
@Slf4j
public class ProcessingMetricsAspect {
    
    @Around("execution(* com.courtrecords.pdfocr.service.*.process*(..))")
    public Object logProcessingMetrics(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();
        
        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;
            
            log.info("Method: {} completed in {}ms", methodName, duration);
            return result;
            
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("Method: {} failed after {}ms: {}", methodName, duration, e.getMessage());
            throw e;
        }
    }
}
```

## Безопасность

### 1. Аутентификация API

Добавьте Spring Security:
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    
    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http
            .csrf().disable()
            .authorizeRequests()
                .antMatchers("/api/system/health").permitAll()
                .antMatchers("/api/**").authenticated()
            .and()
            .httpBasic();
    }
}
```

### 2. Валидация загружаемых файлов

```java
@Service
public class FileValidationService {
    
    private static final long MAX_FILE_SIZE = 100 * 1024 * 1024; // 100MB
    private static final List<String> ALLOWED_MIME_TYPES = Arrays.asList(
        "application/pdf"
    );
    
    public void validateFile(MultipartFile file) throws ValidationException {
        // Check file size
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ValidationException("File size exceeds maximum allowed size");
        }
        
        // Check file type
        String contentType = file.getContentType();
        if (!ALLOWED_MIME_TYPES.contains(contentType)) {
            throw new ValidationException("Invalid file type. Only PDF files are allowed");
        }
        
        // Check file content (magic numbers)
        try (InputStream is = file.getInputStream()) {
            byte[] header = new byte[4];
            is.read(header);
            
            // PDF magic number: %PDF
            if (!(header[0] == 0x25 && header[1] == 0x50 && 
                  header[2] == 0x44 && header[3] == 0x46)) {
                throw new ValidationException("File is not a valid PDF");
            }
        }
    }
}
```

## Troubleshooting

### Проблема: Медленная обработка документов

**Решение:**
1. Включите параллельную обработку страниц
2. Используйте GPU для PaddleOCR
3. Уменьшите DPI (300 -> 200)
4. Увеличьте heap size JVM: `-Xmx4g`

### Проблема: Out of Memory ошибки

**Решение:**
1. Обрабатывайте документы в батчах
2. Используйте потоковую обработку для больших PDF
3. Настройте JVM параметры:
```bash
java -Xmx4g -Xms1g -XX:+UseG1GC -jar app.jar
```

### Проблема: Низкое качество OCR

**Решение:**
1. Увеличьте DPI до 400-600
2. Предобработка изображений: контрастность, яркость
3. Используйте PaddleOCR с GPU
4. Проверьте качество исходного PDF

### Проблема: Неточные ответы RAG

**Решение:**
1. Увеличьте chunk overlap (50 -> 100)
2. Увеличьте topK (5 -> 10)
3. Улучшите системный промпт
4. Используйте специализированную модель
5. Добавьте постобработку ответов

## Примеры запросов для судебных документов

```python
# Извлечение ключевой информации
questions = [
    "Какие обвинения предъявлены подсудимому?",
    "Перечислите всех участников судебного процесса",
    "Какие доказательства были представлены обвинением?",
    "Какое решение вынес суд?",
    "На какие статьи УК РФ ссылается обвинение?",
    "Когда состоялось судебное заседание?",
    "Кто является потерпевшим в данном деле?",
    "Какая мера пресечения была избрана?"
]

for question in questions:
    result = client.query_documents(question)
    print(f"Q: {question}")
    print(f"A: {result['answer']}\n")
```

## Дополнительные возможности

### 1. Экспорт результатов в JSON/CSV

```java
@GetMapping("/{id}/export")
public ResponseEntity<?> exportDocument(@PathVariable Long id,
                                       @RequestParam(defaultValue = "json") String format) {
    // Экспорт всех чанков документа с метаданными
}
```

### 2. Batch обработка

```java
@PostMapping("/batch/upload")
public ResponseEntity<?> uploadBatch(@RequestParam("files") MultipartFile[] files) {
    // Обработка нескольких файлов
}
```

### 3. Сравнение документов

```java
@PostMapping("/compare")
public ResponseEntity<?> compareDocuments(@RequestBody CompareRequest request) {
    // Сравнение содержания двух или более документов
}
```
