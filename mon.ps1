param([int]$docId = 1)

Write-Host "`nProcessing document ID: $docId`n" -ForegroundColor Cyan

while ($true) {
    try {
        $response = curl.exe -s "http://localhost:8080/api/documents/$docId/status"
        
        if ($LASTEXITCODE -ne 0) {
            Write-Host "Error: Cannot connect to server. Is Spring Boot running?" -ForegroundColor Red
            break
        }
        
        $status = $response | ConvertFrom-Json
        
        $time = Get-Date -Format "HH:mm:ss"
        Write-Host "[$time] Status: $($status.status) | Pages: $($status.processedPages)/$($status.totalPages) | Chunks: $($status.totalChunks)" -ForegroundColor White
        
        if ($status.status -eq "COMPLETED") {
            Write-Host "`n========================================" -ForegroundColor Green
            Write-Host "✓ Processing completed successfully!" -ForegroundColor Green
            Write-Host "========================================" -ForegroundColor Green
            Write-Host "Total chunks: $($status.totalChunks)`n" -ForegroundColor Cyan
            break
        }
        
        if ($status.status -eq "FAILED") {
            Write-Host "`n✗ Processing failed!" -ForegroundColor Red
            Write-Host "Error: $($status.errorMessage)" -ForegroundColor Red
            break
        }
        
        Start-Sleep -Seconds 5
    } catch {
        Write-Host "Error: $_" -ForegroundColor Red
        Write-Host "Response was: $response" -ForegroundColor Yellow
        break
    }
}

Write-Host "`nPress any key to exit..."
$null = $Host.UI.RawUI.ReadKey("NoEcho,IncludeKeyDown")
