#!/bin/bash

# API Testing Script for PDF OCR RAG System

BASE_URL="http://localhost:8080"

echo "================================"
echo "PDF OCR RAG API Testing"
echo "================================"

# Colors for output
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Function to print colored messages
print_success() {
    echo -e "${GREEN}✓ $1${NC}"
}

print_error() {
    echo -e "${RED}✗ $1${NC}"
}

print_info() {
    echo -e "${YELLOW}ℹ $1${NC}"
}

# Test 1: Health Check
echo ""
print_info "Test 1: Checking system health..."
response=$(curl -s "$BASE_URL/api/system/health")
if echo "$response" | grep -q "UP"; then
    print_success "System is healthy"
    echo "$response" | jq .
else
    print_error "System health check failed"
    echo "$response"
fi

# Test 2: List available models
echo ""
print_info "Test 2: Listing available Ollama models..."
models=$(curl -s "$BASE_URL/api/system/models")
print_success "Available models:"
echo "$models" | jq .

# Test 3: Upload a document
echo ""
print_info "Test 3: Uploading a PDF document..."
if [ ! -f "test_document.pdf" ]; then
    print_error "test_document.pdf not found. Please provide a test PDF file."
else
    upload_response=$(curl -s -X POST "$BASE_URL/api/documents/upload" \
        -F "file=@test_document.pdf")
    
    if echo "$upload_response" | grep -q "documentId"; then
        print_success "Document uploaded successfully"
        doc_id=$(echo "$upload_response" | jq -r '.documentId')
        echo "Document ID: $doc_id"
        
        # Test 4: Check processing status
        echo ""
        print_info "Test 4: Checking document processing status..."
        
        # Wait for processing
        max_wait=60
        waited=0
        while [ $waited -lt $max_wait ]; do
            status_response=$(curl -s "$BASE_URL/api/documents/$doc_id/status")
            status=$(echo "$status_response" | jq -r '.status')
            
            echo "Status: $status (waited ${waited}s)"
            
            if [ "$status" = "COMPLETED" ]; then
                print_success "Document processing completed"
                echo "$status_response" | jq .
                break
            elif [ "$status" = "FAILED" ]; then
                print_error "Document processing failed"
                echo "$status_response" | jq .
                break
            fi
            
            sleep 5
            waited=$((waited + 5))
        done
        
        # Test 5: Query the document
        if [ "$status" = "COMPLETED" ]; then
            echo ""
            print_info "Test 5: Querying the document..."
            
            query='{"question": "What is this document about?", "topK": 3}'
            query_response=$(curl -s -X POST "$BASE_URL/api/documents/query" \
                -H "Content-Type: application/json" \
                -d "$query")
            
            if echo "$query_response" | grep -q "answer"; then
                print_success "Query executed successfully"
                echo "Answer:"
                echo "$query_response" | jq -r '.answer'
                echo ""
                echo "Sources:"
                echo "$query_response" | jq '.sources'
            else
                print_error "Query failed"
                echo "$query_response"
            fi
        fi
        
        # Test 6: List all documents
        echo ""
        print_info "Test 6: Listing all documents..."
        list_response=$(curl -s "$BASE_URL/api/documents")
        doc_count=$(echo "$list_response" | jq '. | length')
        print_success "Found $doc_count document(s)"
        echo "$list_response" | jq .
        
    else
        print_error "Document upload failed"
        echo "$upload_response"
    fi
fi

# Test 7: System statistics
echo ""
print_info "Test 7: Getting system statistics..."
stats=$(curl -s "$BASE_URL/api/system/stats")
print_success "System statistics:"
echo "$stats" | jq .

echo ""
echo "================================"
echo "Testing Complete"
echo "================================"
