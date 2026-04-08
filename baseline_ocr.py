"""
baseline_ocr.py — прогоняет PDF через EasyOCR-сервер и сохраняет результаты.

Использование:
    # Все уникальные PDF из uploads/ в baseline/easyocr/ (default)
    python baseline_ocr.py

    # Кастомные папки
    python baseline_ocr.py --input-dir test-data/pa-public --output-dir baseline/easyocr-pa

    # Конкретные файлы
    python baseline_ocr.py --input-dir test-data/pa-public --output-dir baseline/easyocr-pa \
        --files CP-02-CR-0004738-2022.pdf MJ-05003-TR-0008552-2024.pdf

    # Один PDF по полному пути
    python baseline_ocr.py --file C:/Temp/2026_pa_examples/pdf/CP-02-CR-0004738-2022.pdf

    # Переобработать файлы, даже если stats.json уже существует
    python baseline_ocr.py --input-dir test-data/pa-public --output-dir baseline/easyocr-pa --force

Возможности:
    - Resume: если <output-dir>/<pdf-stem>/stats.json уже существует, PDF пропускается
      (переопределяется флагом --force).
    - Graceful Ctrl+C: текущий PDF завершается, summary.json сохраняется, выход.
    - ETA: оценка оставшегося времени на основе средней скорости.
    - Per-page error isolation: если одна страница падает, другие обрабатываются.

Требования:
    - OCR-сервер на http://localhost:8866
    - Активный venv с pypdfium2, requests, pillow
"""

import argparse
import base64
import hashlib
import io
import json
import signal
import sys
import time
from pathlib import Path

import pypdfium2 as pdfium
import requests

OCR_URL = "http://localhost:8866/predict/ocr_system"
DPI = 300

# Флаг для graceful shutdown
_shutdown_requested = False


def _sigint_handler(signum, frame):
    global _shutdown_requested
    if _shutdown_requested:
        # Второй Ctrl+C — жёсткий выход
        print("\n!! Second Ctrl+C — forcing immediate exit")
        sys.exit(130)
    _shutdown_requested = True
    print("\n!! Ctrl+C received — will finish current PDF and exit gracefully")
    print("!! Press Ctrl+C again to force immediate exit")


def check_server() -> bool:
    try:
        r = requests.get("http://localhost:8866/", timeout=5)
        return r.status_code == 200 and r.json().get("status") == "ok"
    except Exception as e:
        print(f"ERROR: OCR server not reachable: {e}")
        return False


def file_hash(path: Path) -> str:
    h = hashlib.md5()
    with open(path, "rb") as f:
        h.update(f.read())
    return h.hexdigest()


def find_unique_pdfs(uploads: Path) -> list[Path]:
    seen = {}
    for pdf in sorted(uploads.glob("*.pdf")):
        h = file_hash(pdf)
        if h not in seen:
            seen[h] = pdf
    return list(seen.values())


def render_page_to_png_bytes(pdf_page, dpi: int = DPI) -> bytes:
    scale = dpi / 72.0
    pil_image = pdf_page.render(scale=scale).to_pil()
    buf = io.BytesIO()
    pil_image.save(buf, format="PNG")
    return buf.getvalue()


def ocr_image_bytes(png_bytes: bytes) -> dict:
    b64 = base64.b64encode(png_bytes).decode("ascii")
    payload = {"images": [b64]}
    r = requests.post(OCR_URL, json=payload, timeout=300)
    r.raise_for_status()
    return r.json()


def extract_text_from_ocr_result(ocr_result: dict) -> str:
    results = ocr_result.get("results", [])
    if not results:
        return ""
    data = results[0].get("data", [])
    return "\n".join(item.get("text", "") for item in data)


def load_existing_stats(out_dir: Path) -> dict | None:
    """Загрузить stats.json если он есть (для resume)."""
    stats_path = out_dir / "stats.json"
    if not stats_path.exists():
        return None
    try:
        return json.loads(stats_path.read_text(encoding="utf-8"))
    except Exception:
        return None


def process_pdf(pdf_path: Path, output_base: Path, force: bool = False) -> tuple[dict, bool]:
    """
    Обработать один PDF.
    Возвращает (stats, was_skipped).
    """
    out_dir = output_base / pdf_path.stem

    # Resume: если stats.json уже есть и не force — пропускаем
    if not force:
        existing = load_existing_stats(out_dir)
        if existing is not None:
            print(f"  SKIP (already processed): {out_dir}")
            return existing, True

    print(f"  Size: {pdf_path.stat().st_size:,} bytes")
    md5 = file_hash(pdf_path)
    print(f"  MD5:  {md5}")

    out_dir.mkdir(parents=True, exist_ok=True)

    pdf = pdfium.PdfDocument(str(pdf_path))
    num_pages = len(pdf)
    print(f"  Pages: {num_pages}")

    page_stats = []
    all_texts = []
    total_start = time.time()

    for i in range(num_pages):
        page_num = i + 1
        page_label = f"page-{page_num:02d}"
        print(f"  [{page_num}/{num_pages}] Rendering...", end=" ", flush=True)

        page = pdf[i]
        render_start = time.time()
        png_bytes = render_page_to_png_bytes(page, DPI)
        render_time = time.time() - render_start

        png_path = out_dir / f"{page_label}.png"
        png_path.write_bytes(png_bytes)
        print(f"rendered ({len(png_bytes):,} bytes, {render_time:.1f}s)", end=" ", flush=True)

        print("OCR...", end=" ", flush=True)
        ocr_start = time.time()
        try:
            ocr_result = ocr_image_bytes(png_bytes)
        except Exception as e:
            print(f"FAILED: {e}")
            page_stats.append({
                "page": page_num,
                "render_time_sec": round(render_time, 2),
                "ocr_time_sec": None,
                "png_bytes": len(png_bytes),
                "error": str(e),
                "words": 0,
                "chars": 0,
            })
            continue
        ocr_time = time.time() - ocr_start

        json_path = out_dir / f"{page_label}.json"
        json_path.write_text(json.dumps(ocr_result, indent=2, ensure_ascii=False), encoding="utf-8")

        page_text = extract_text_from_ocr_result(ocr_result)
        words = len(page_text.split())
        chars = len(page_text)
        all_texts.append(f"=== Page {page_num} ===\n{page_text}\n")

        print(f"done ({ocr_time:.1f}s, {words}w, {chars}c)")

        page_stats.append({
            "page": page_num,
            "render_time_sec": round(render_time, 2),
            "ocr_time_sec": round(ocr_time, 2),
            "png_bytes": len(png_bytes),
            "words": words,
            "chars": chars,
        })

    pdf.close()

    full_text = "\n".join(all_texts)
    (out_dir / "full-text.txt").write_text(full_text, encoding="utf-8")

    total_time = time.time() - total_start
    successful = [p for p in page_stats if "error" not in p]
    total_words = sum(p["words"] for p in successful)
    total_chars = sum(p["chars"] for p in successful)
    num_successful = len(successful)

    stats = {
        "pdf_file": pdf_path.name,
        "pdf_md5": md5,
        "pdf_bytes": pdf_path.stat().st_size,
        "num_pages": num_pages,
        "num_successful_pages": num_successful,
        "num_failed_pages": num_pages - num_successful,
        "dpi": DPI,
        "ocr_engine": "easyocr",
        "ocr_url": OCR_URL,
        "total_time_sec": round(total_time, 2),
        "total_words": total_words,
        "total_chars": total_chars,
        "avg_words_per_page": round(total_words / num_successful, 1) if num_successful else 0,
        "avg_ocr_time_per_page_sec": round(
            sum(p["ocr_time_sec"] for p in successful) / num_successful, 2
        ) if num_successful else 0,
        "pages": page_stats,
    }
    (out_dir / "stats.json").write_text(json.dumps(stats, indent=2), encoding="utf-8")

    print(f"  Total: {total_time:.1f}s, {total_words}w, {total_chars}c", end="")
    if stats["num_failed_pages"]:
        print(f"  [FAIL: {stats['num_failed_pages']} pages]")
    else:
        print()
    return stats, False


def format_eta(seconds: float) -> str:
    if seconds < 60:
        return f"{seconds:.0f}s"
    if seconds < 3600:
        m = int(seconds // 60)
        s = int(seconds % 60)
        return f"{m}m{s:02d}s"
    h = int(seconds // 3600)
    m = int((seconds % 3600) // 60)
    return f"{h}h{m:02d}m"


def resolve_pdfs(args) -> list[Path]:
    if args.file:
        p = Path(args.file)
        if not p.exists():
            print(f"ERROR: File not found: {p}")
            sys.exit(1)
        return [p]

    input_dir = Path(args.input_dir)
    if not input_dir.exists():
        print(f"ERROR: Input dir not found: {input_dir}")
        sys.exit(1)

    if args.files:
        pdfs = []
        for name in args.files:
            p = input_dir / name
            if not p.exists():
                print(f"WARNING: Not found, skipping: {p}")
                continue
            pdfs.append(p)
        return pdfs

    return find_unique_pdfs(input_dir)


def save_summary(output_base: Path, all_stats: list, failed_pdfs: list,
                 overall_time: float, attempted: int, skipped_count: int) -> Path:
    successful_pages_total = sum(s.get("num_successful_pages", 0) for s in all_stats)
    summary = {
        "ocr_engine": "easyocr",
        "ocr_url": OCR_URL,
        "dpi": DPI,
        "overall_time_sec": round(overall_time, 2),
        "total_pdfs_attempted": attempted,
        "total_pdfs_succeeded": len(all_stats),
        "total_pdfs_failed": len(failed_pdfs),
        "total_pdfs_skipped_resume": skipped_count,
        "aggregate": {
            "total_pages": sum(s.get("num_pages", 0) for s in all_stats),
            "total_successful_pages": successful_pages_total,
            "total_words": sum(s.get("total_words", 0) for s in all_stats),
            "total_chars": sum(s.get("total_chars", 0) for s in all_stats),
            "avg_words_per_page": round(
                sum(s.get("total_words", 0) for s in all_stats) / max(1, successful_pages_total), 1
            ),
            "avg_sec_per_page": round(
                sum(s.get("avg_ocr_time_per_page_sec", 0) * s.get("num_successful_pages", 0) for s in all_stats)
                / max(1, successful_pages_total), 2
            ),
        },
        "documents": all_stats,
        "failed": failed_pdfs,
    }
    summary_path = output_base / "summary.json"
    summary_path.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    return summary_path


def main():
    parser = argparse.ArgumentParser(description="EasyOCR baseline runner")
    parser.add_argument("--input-dir", default="uploads",
                        help="Directory with input PDFs (default: uploads)")
    parser.add_argument("--output-dir", default="baseline/easyocr",
                        help="Output directory (default: baseline/easyocr)")
    parser.add_argument("--files", nargs="+",
                        help="Specific filenames (relative to --input-dir) to process")
    parser.add_argument("--file",
                        help="Single PDF by full path (overrides --input-dir and --files)")
    parser.add_argument("--force", action="store_true",
                        help="Re-process PDFs even if stats.json already exists (disable resume)")
    args = parser.parse_args()

    signal.signal(signal.SIGINT, _sigint_handler)

    output_base = Path(args.output_dir)

    print("EasyOCR baseline runner")
    print(f"  Input:    {Path(args.input_dir).resolve() if not args.file else Path(args.file).resolve()}")
    print(f"  Output:   {output_base.resolve()}")
    print(f"  OCR URL:  {OCR_URL}")
    print(f"  DPI:      {DPI}")
    print(f"  Force:    {args.force}")
    print()

    if not check_server():
        print("Start the OCR server first: python ocr_server.py")
        sys.exit(1)
    print("OCR server: OK")

    pdfs = resolve_pdfs(args)
    if not pdfs:
        print("No PDFs to process.")
        sys.exit(0)

    print(f"\nFound {len(pdfs)} PDF(s) to process")
    output_base.mkdir(parents=True, exist_ok=True)

    all_stats = []
    failed_pdfs = []
    skipped_count = 0
    total_pages_done = 0
    total_time_on_pages = 0.0
    overall_start = time.time()

    try:
        for idx, pdf_path in enumerate(pdfs, start=1):
            if _shutdown_requested:
                print(f"\n!! Shutdown requested — stopping before [{idx}/{len(pdfs)}]")
                break

            # Прогресс и ETA
            processed_count = idx - 1
            if processed_count > 0 and total_time_on_pages > 0:
                avg_sec_per_pdf = total_time_on_pages / processed_count
                remaining = len(pdfs) - processed_count
                eta = avg_sec_per_pdf * remaining
                eta_str = f" ETA: {format_eta(eta)}"
            else:
                eta_str = ""

            print(f"\n{'=' * 60}")
            print(f"[{idx}/{len(pdfs)}] {pdf_path.name}{eta_str}")

            try:
                pdf_start = time.time()
                stats, was_skipped = process_pdf(pdf_path, output_base, force=args.force)
                pdf_time = time.time() - pdf_start

                all_stats.append(stats)
                if was_skipped:
                    skipped_count += 1
                else:
                    total_pages_done += stats.get("num_successful_pages", 0)
                    total_time_on_pages += pdf_time
            except Exception as e:
                print(f"\nERROR processing {pdf_path.name}: {e}")
                import traceback
                traceback.print_exc()
                failed_pdfs.append({"file": pdf_path.name, "error": str(e)})
    finally:
        overall_time = time.time() - overall_start

        # Сводка
        print(f"\n{'=' * 60}")
        status = "INTERRUPTED" if _shutdown_requested else "DONE"
        print(f"{status}: {len(all_stats)} of {len(pdfs)} PDF(s) "
              f"({skipped_count} skipped/resumed) in {format_eta(overall_time)}")

        for s in all_stats:
            warn = f" [FAIL:{s.get('num_failed_pages', 0)}]" if s.get("num_failed_pages") else ""
            print(
                f"  {s['pdf_file']}: "
                f"{s.get('num_pages', 0)}p, "
                f"{s.get('total_words', 0)}w, "
                f"{s.get('total_time_sec', 0)}s, "
                f"{s.get('avg_ocr_time_per_page_sec', 0)}s/page"
                f"{warn}"
            )
        if failed_pdfs:
            print(f"\nFailed PDFs ({len(failed_pdfs)}):")
            for f in failed_pdfs:
                print(f"  - {f['file']}: {f['error']}")

        summary_path = save_summary(
            output_base, all_stats, failed_pdfs, overall_time,
            attempted=len(pdfs), skipped_count=skipped_count,
        )
        print(f"\nSummary saved to: {summary_path}")

    if _shutdown_requested:
        sys.exit(130)


if __name__ == "__main__":
    main()
