# Conclusion: OCR + LLM/RAG Is Not Justified for PA UJS Documents

**Date:** 2026-04-08
**Evidence:** `docs/benchmarks/easyocr-cpu-baseline/comparison/comparison-report.md`

Applying OCR (and especially with LLM/RAG on top) to PA UJS court documents does not make sense. The existing production PDFBox-based extraction is significantly faster, more reliable, simpler, cheaper, and delivers acceptable quality.

PA UJS documents are vector PDFs with an embedded text layer — PDFBox extracts this text directly in milliseconds. EasyOCR takes ~44 seconds per page, systematically corrupts `$` into `s`/`S` (destroying dollar amounts critical in court records), and on one of five test documents extracted only a boilerplate disclaimer instead of the actual case content.

**Decision:** Keep PDFBox-based extraction as the primary path. Reserve OCR only as a fallback for documents without a text layer (scanned/raster PDFs).
