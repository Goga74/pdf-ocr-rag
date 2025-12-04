#!/usr/bin/env python3
"""
Example Python client for PDF OCR RAG API
"""

import requests
import time
import json
from pathlib import Path


class PdfOcrRagClient:
    def __init__(self, base_url="http://localhost:8080"):
        self.base_url = base_url
        self.api_url = f"{base_url}/api"
    
    def check_health(self):
        """Check system health"""
        response = requests.get(f"{self.api_url}/system/health")
        return response.json()
    
    def upload_document(self, pdf_path):
        """Upload a PDF document"""
        with open(pdf_path, 'rb') as f:
            files = {'file': (Path(pdf_path).name, f, 'application/pdf')}
            response = requests.post(f"{self.api_url}/documents/upload", files=files)
            return response.json()
    
    def get_document_status(self, document_id):
        """Get document processing status"""
        response = requests.get(f"{self.api_url}/documents/{document_id}/status")
        return response.json()
    
    def wait_for_processing(self, document_id, max_wait=300, poll_interval=5):
        """Wait for document to be processed"""
        start_time = time.time()
        
        while time.time() - start_time < max_wait:
            status = self.get_document_status(document_id)
            
            if status['status'] == 'COMPLETED':
                return True, status
            elif status['status'] == 'FAILED':
                return False, status
            
            print(f"Status: {status['status']} - Pages: {status['processedPages']}/{status['totalPages']}")
            time.sleep(poll_interval)
        
        return False, {"error": "Timeout waiting for processing"}
    
    def query_documents(self, question, top_k=5, document_ids=None):
        """Query documents using RAG"""
        payload = {
            "question": question,
            "topK": top_k
        }
        if document_ids:
            payload["documentIds"] = document_ids
        
        response = requests.post(
            f"{self.api_url}/documents/query",
            json=payload,
            headers={"Content-Type": "application/json"}
        )
        return response.json()
    
    def list_documents(self):
        """List all documents"""
        response = requests.get(f"{self.api_url}/documents")
        return response.json()
    
    def delete_document(self, document_id):
        """Delete a document"""
        response = requests.delete(f"{self.api_url}/documents/{document_id}")
        return response.json()


def main():
    # Initialize client
    client = PdfOcrRagClient()
    
    # Check system health
    print("=" * 60)
    print("Checking system health...")
    health = client.check_health()
    print(json.dumps(health, indent=2))
    
    if health.get('status') != 'UP':
        print("System is not healthy. Please check the services.")
        return
    
    # Upload a document
    print("\n" + "=" * 60)
    pdf_path = input("Enter path to PDF file: ").strip()
    
    if not Path(pdf_path).exists():
        print(f"File not found: {pdf_path}")
        return
    
    print(f"Uploading {pdf_path}...")
    upload_result = client.upload_document(pdf_path)
    print(json.dumps(upload_result, indent=2))
    
    document_id = upload_result.get('documentId')
    if not document_id:
        print("Failed to upload document")
        return
    
    # Wait for processing
    print("\n" + "=" * 60)
    print("Waiting for document processing...")
    success, status = client.wait_for_processing(document_id)
    
    if not success:
        print("Document processing failed or timed out")
        print(json.dumps(status, indent=2))
        return
    
    print("Document processed successfully!")
    print(json.dumps(status, indent=2))
    
    # Query the document
    print("\n" + "=" * 60)
    while True:
        question = input("\nEnter your question (or 'quit' to exit): ").strip()
        
        if question.lower() in ['quit', 'exit', 'q']:
            break
        
        if not question:
            continue
        
        print("\nSearching for answer...")
        result = client.query_documents(question, document_ids=[document_id])
        
        print("\n" + "-" * 60)
        print("ANSWER:")
        print(result['answer'])
        
        print("\n" + "-" * 60)
        print("SOURCES:")
        for i, source in enumerate(result['sources'], 1):
            print(f"\n{i}. {source['filename']} (Page {source['page']})")
            print(f"   Relevance: {source['relevanceScore']:.2f}")
            print(f"   Content: {source['content'][:200]}...")
        
        print("\n" + "-" * 60)
        print(f"Processing time: {result['processingTimeMs']}ms")
    
    # List all documents
    print("\n" + "=" * 60)
    print("All documents:")
    documents = client.list_documents()
    for doc in documents:
        print(f"- ID: {doc['documentId']}, File: {doc['filename']}, Status: {doc['status']}")
    
    print("\n" + "=" * 60)
    print("Done!")


if __name__ == "__main__":
    main()
