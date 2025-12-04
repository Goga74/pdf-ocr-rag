package com.courtrecords.pdfocr.repository;

import com.courtrecords.pdfocr.model.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long> {
    
    List<Document> findByStatus(Document.ProcessingStatus status);
    
    List<Document> findByFilenameContaining(String filename);
}
