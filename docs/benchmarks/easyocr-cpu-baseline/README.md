# EasyOCR CPU Baseline

**Status:** Initial baseline, no optimizations applied.
**Date:** 2026-04-08
**Git commit:** `b62ec59` (branch `feature/surya-ocr`)

## Summary

First reproducible OCR baseline for the `pdf-ocr-rag` project, measured against 5 real Pennsylvania court documents from the public PA UJS portal. Establishes a starting point for evaluating future optimizations (INT8 quantization, GPU acceleration, alternative engines).

## Configuration

### Engine
- **OCR engine:** EasyOCR 1.7.2
- **Backend:** PyTorch 2.11.0 (CPU only, no acceleration)
- **Language model:** English (`en`)
- **DPI:** 300
- **Quantization:** disabled (default)
- **Batch size:** 1 page per HTTP request

### Hardware
- **CPU:** Intel (Windows host, details from `wmic cpu get name` if needed)
- **RAM:** 32 GB
- **GPU:** Intel Arc (not used by OCR — PyTorch has no Arc support out-of-the-box)
- **OS:** Windows 11
- **Python:** 3.12 in project-local `.venv/`

### Stack
- `ocr_server.py` — Flask wrapper around EasyOCR `Reader`
- `baseline_ocr.py` — client script (pypdfium2 for PDF rendering, requests for HTTP)
- Both running locally on the same machine (`http://localhost:8866`)

## Test dataset

5 PDF documents from Pennsylvania Unified Judicial System public portal, covering 5 different case types:

| File | Type | Year | Pages | Size |
|---|---|---|---|---|
| CP-02-CR-0004738-2022.pdf | Common Pleas Criminal (modern) | 2022 | 7 | 81 KB |
| CP-02-CR-0011049-1989.pdf | Common Pleas Criminal (old) | 1989 | 5 | 72 KB |
| MJ-05003-TR-0008552-2024.pdf | Magisterial Traffic | 2024 | 2 | 70 KB |
| MJ-05206-CV-0000406-2024.pdf | Magisterial Civil | 2024 | 1 | 61 KB |
| MJ-05240-LT-0000065-2025.pdf | Magisterial Landlord/Tenant | 2025 | 2 | 67 KB |

All documents are **publicly accessible** via the PA UJS portal. No FCRA-regulated data was used.

## Results

### Aggregate

| Metric | Value |
|---|---|
| Documents processed | 5 / 5 (0 failed) |
| Pages processed | 17 / 17 (0 failed) |
| Total wall time | **12m 35s** |
| Total words recognized | 4,882 |
| Total characters recognized | 33,815 |
| Average words per page | ~287 |
| Average OCR time per page | **~44 sec** |
| Page time variance | ±6 sec (range: 38.5 – 53.7) |

### Per-document

| Document | Pages | Words | Total time | Sec/page |
|---|---|---|---|---|
| CP-02-CR-0004738-2022 | 7 | 2229 | 323.6s | 46.0 |
| CP-02-CR-0011049-1989 | 5 | 1468 | 219.3s | 43.7 |
| MJ-05003-TR-0008552-2024 | 2 | 534 | 88.1s | 43.9 |
| MJ-05206-CV-0000406-2024 | 1 | 197 | 40.6s | 40.4 |
| MJ-05240-LT-0000065-2025 | 2 | 454 | 83.5s | 41.6 |

See `summary.json` for machine-readable full results and `stats/*.json` for per-page breakdowns.

## Key observations

1. **Predictable throughput.** Speed varies by only ±6 sec across document types, years, and layouts. Easy to plan capacity.

2. **No degradation on older scans.** The 1989 document runs at 43.7 sec/page — slightly faster than average. EasyOCR handles old docket sheets reliably.

3. **Rendering is not the bottleneck.** `pypdfium2` renders pages in 0.1–0.3 sec regardless of page complexity. Over 99% of time is spent in OCR itself. Optimization effort should target the OCR engine, not PDF rendering.

4. **Quality is acceptable.** Manual spot-check of `full-text.txt` for multiple documents confirms text is readable and faithful to source. Qualitative inspection performed but full text not included in benchmark (not needed for metrics).

5. **Throughput is low for production.** ~44 sec/page means a 100-page court record takes ~73 minutes. Acceptable for batch baseline, not acceptable for interactive or high-volume processing.

## How to reproduce

```powershell
# Prerequisites
cd C:\path\to\pdf-ocr-rag
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements-ocr.txt

# Terminal 1 — start OCR server
python ocr_server.py

# Terminal 2 — place test PDFs in test-data/pa-public/ and run
python baseline_ocr.py `
    --input-dir test-data\pa-public `
    --output-dir baseline\easyocr-pa-sample

# Results appear in baseline/easyocr-pa-sample/
# Copy summary.json and per-document stats.json to docs/benchmarks/<name>/
```

## Next steps (not part of this benchmark)

Candidates for future benchmark runs, in rough order of expected effort / reward:

1. **`easyocr-cpu-quantize`** — enable `quantize=True` in `easyocr.Reader(...)`. Expected 2–3x speedup on CPU with minimal quality loss. Cheapest optimization.

2. **`easyocr-cpu-batch`** — send multiple pages per HTTP request instead of one at a time. Current `ocr_server.py` already accepts `{"images": [...]}` array, client just needs to batch. Expected 20–30% speedup.

3. **`easyocr-cpu-lower-dpi`** — drop from 300 DPI to 200 DPI. Area ratio ~0.44, expected ~2x speedup. Risk: quality loss on small text or faint scans.

4. **`easyocr-xpu-ipex`** — run PyTorch on Intel Arc GPU via `intel-extension-for-pytorch`. Expected 5–15x speedup. High effort: requires patching EasyOCR cuda-hardcoded paths and isolating from the host IPEX-LLM Ollama setup.

5. **`paddleocr-cpu`** and **`surya-cpu`** — alternative engines to compare on the same dataset. Will reveal whether slowness is EasyOCR-specific or a general PyTorch-on-CPU limitation.

6. **`paddleocr-openvino`** — PaddleOCR with OpenVINO backend, which natively supports Intel Arc. Potentially simpler path to GPU than patching EasyOCR.

Each future benchmark should live in its own `docs/benchmarks/<name>/` directory with the same structure (README.md + summary.json + stats/) to enable direct comparison.
