#!/usr/bin/env python3
"""
Compare EasyOCR output vs PDFBox ground-truth text extraction.

Default paths point to docs/benchmarks/easyocr-cpu-baseline/.
Override with --easyocr-dir, --pdfbox-dir, --output-dir.

Dependencies: stdlib only.
"""

import argparse
import json
import re
import string
from collections import Counter
from datetime import date
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent
BENCHMARK_DIR = PROJECT_ROOT / "docs" / "benchmarks" / "easyocr-cpu-baseline"

DEFAULT_EASYOCR_DIR = BENCHMARK_DIR / "easyocr-output"
DEFAULT_PDFBOX_DIR = BENCHMARK_DIR / "pdfbox-groundtruth"
DEFAULT_OUTPUT_DIR = BENCHMARK_DIR / "comparison"


def tokenize(text: str) -> list[str]:
    """Split on whitespace, return list of tokens."""
    return text.split()


def normalize_words(words: list[str]) -> list[str]:
    """Lowercase and strip punctuation from each word."""
    table = str.maketrans("", "", string.punctuation)
    return [w.lower().translate(table) for w in words if w.translate(table)]


def unique_word_set(words: list[str]) -> set[str]:
    return set(normalize_words(words))


def word_freq(words: list[str]) -> Counter:
    return Counter(normalize_words(words))


def count_digit_sequences(text: str, min_len: int = 4) -> list[str]:
    """Return all digit sequences of length >= min_len."""
    return re.findall(r"\d{" + str(min_len) + r",}", text)


def count_dollar_amounts(text: str) -> list[str]:
    return re.findall(r"\$\d[\d,]*\.?\d*", text)


def count_cap_lines(text: str) -> int:
    """Lines starting with an uppercase letter."""
    return sum(1 for line in text.splitlines() if line and line[0].isupper())


def count_blank_lines(text: str) -> int:
    return sum(1 for line in text.splitlines() if not line.strip())


def compare_one(easyocr_text: str, pdfbox_text: str) -> dict:
    """Compare a single document pair. Returns metrics dict."""
    e_words = tokenize(easyocr_text)
    p_words = tokenize(pdfbox_text)

    e_freq = word_freq(e_words)
    p_freq = word_freq(p_words)

    e_unique = set(e_freq.keys())
    p_unique = set(p_freq.keys())

    common = e_unique & p_unique
    only_e = e_unique - p_unique
    only_p = p_unique - e_unique
    union = e_unique | p_unique

    jaccard = len(common) / len(union) if union else 0.0

    # Top-20 words only in EasyOCR, sorted by frequency in easyocr text
    top_only_easyocr = sorted(only_e, key=lambda w: e_freq[w], reverse=True)[:20]
    top_only_pdfbox = sorted(only_p, key=lambda w: p_freq[w], reverse=True)[:20]

    # Numeric artifacts
    e_digits = count_digit_sequences(easyocr_text)
    p_digits = count_digit_sequences(pdfbox_text)
    e_dollars = count_dollar_amounts(easyocr_text)
    p_dollars = count_dollar_amounts(pdfbox_text)

    return {
        "basic_metrics": {
            "chars_easyocr": len(easyocr_text),
            "chars_pdfbox": len(pdfbox_text),
            "words_easyocr": len(e_words),
            "words_pdfbox": len(p_words),
            "unique_words_easyocr": len(e_unique),
            "unique_words_pdfbox": len(p_unique),
            "lines_easyocr": len(easyocr_text.splitlines()),
            "lines_pdfbox": len(pdfbox_text.splitlines()),
        },
        "vocabulary_overlap": {
            "common_words_count": len(common),
            "only_in_easyocr": len(only_e),
            "only_in_pdfbox": len(only_p),
            "jaccard_similarity": round(jaccard, 4),
        },
        "content_differences": {
            "top20_only_in_easyocr": [
                {"word": w, "freq": e_freq[w]} for w in top_only_easyocr
            ],
            "top20_only_in_pdfbox": [
                {"word": w, "freq": p_freq[w]} for w in top_only_pdfbox
            ],
        },
        "numeric_artifacts": {
            "digit_sequences_easyocr": len(e_digits),
            "digit_sequences_pdfbox": len(p_digits),
            "digit_sequences_match": e_digits == p_digits,
            "dollar_amounts_easyocr": len(e_dollars),
            "dollar_amounts_pdfbox": len(p_dollars),
            "dollar_amounts_match": sorted(e_dollars) == sorted(p_dollars),
        },
        "structural": {
            "cap_lines_easyocr": count_cap_lines(easyocr_text),
            "cap_lines_pdfbox": count_cap_lines(pdfbox_text),
            "blank_lines_easyocr": count_blank_lines(easyocr_text),
            "blank_lines_pdfbox": count_blank_lines(pdfbox_text),
        },
    }


def generate_report(results: dict[str, dict], output_dir: Path) -> str:
    """Generate comparison-report.md in Russian. Returns report text."""
    lines: list[str] = []
    lines.append(f"# Сравнение EasyOCR vs PDFBox — PA court documents")
    lines.append("")
    lines.append(f"**Дата:** {date.today().isoformat()}")
    lines.append("")
    lines.append(
        "**Что сравнивается:** полнотекстовый вывод EasyOCR (CPU, batch-режим) "
        "против текста, извлечённого production-скрапером HireRight на базе Apache PDFBox "
        "(без OCR, чистый text extraction из vector PDF)."
    )
    lines.append("")
    lines.append(
        "**Цель:** определить, даёт ли OCR pipeline дополнительную ценность "
        "по сравнению с PDFBox text extraction для vector PDF из Pennsylvania UJS."
    )
    lines.append("")

    # Summary table
    lines.append("## Сводная таблица")
    lines.append("")
    lines.append(
        "| Документ | Words (OCR) | Words (PDFBox) | Unique (OCR) | Unique (PDFBox) "
        "| Jaccard | % только в OCR | % только в PDFBox |"
    )
    lines.append("|---|---:|---:|---:|---:|---:|---:|---:|")

    totals = {
        "words_e": 0, "words_p": 0, "unique_e": 0, "unique_p": 0,
        "common": 0, "only_e": 0, "only_p": 0,
    }

    for stem, data in sorted(results.items()):
        bm = data["basic_metrics"]
        vo = data["vocabulary_overlap"]
        short = stem[:30]
        pct_only_e = (
            round(100 * vo["only_in_easyocr"] / bm["unique_words_easyocr"], 1)
            if bm["unique_words_easyocr"] else 0
        )
        pct_only_p = (
            round(100 * vo["only_in_pdfbox"] / bm["unique_words_pdfbox"], 1)
            if bm["unique_words_pdfbox"] else 0
        )
        lines.append(
            f"| {short} | {bm['words_easyocr']} | {bm['words_pdfbox']} "
            f"| {bm['unique_words_easyocr']} | {bm['unique_words_pdfbox']} "
            f"| {vo['jaccard_similarity']:.4f} | {pct_only_e}% | {pct_only_p}% |"
        )
        totals["words_e"] += bm["words_easyocr"]
        totals["words_p"] += bm["words_pdfbox"]
        totals["unique_e"] += bm["unique_words_easyocr"]
        totals["unique_p"] += bm["unique_words_pdfbox"]
        totals["common"] += vo["common_words_count"]
        totals["only_e"] += vo["only_in_easyocr"]
        totals["only_p"] += vo["only_in_pdfbox"]

    lines.append("")

    # Aggregated conclusions
    lines.append("## Агрегированные выводы")
    lines.append("")

    avg_jaccard = sum(
        r["vocabulary_overlap"]["jaccard_similarity"] for r in results.values()
    ) / len(results)
    lines.append(f"- **Средний Jaccard similarity:** {avg_jaccard:.4f}")
    lines.append(f"- **Всего слов EasyOCR:** {totals['words_e']}")
    lines.append(f"- **Всего слов PDFBox:** {totals['words_p']}")
    lines.append(f"- **Общих уникальных слов (суммарно):** {totals['common']}")
    lines.append(
        f"- **Только в EasyOCR (суммарно):** {totals['only_e']} уникальных слов"
    )
    lines.append(
        f"- **Только в PDFBox (суммарно):** {totals['only_p']} уникальных слов"
    )
    lines.append("")

    if avg_jaccard > 0.85:
        lines.append(
            "**Вывод:** Высокий Jaccard similarity указывает на то, что PDFBox и EasyOCR "
            "извлекают по существу одинаковый текст. Для vector PDF документов PA UJS "
            "OCR pipeline не добавляет значительной ценности по сравнению с text extraction."
        )
    elif avg_jaccard > 0.6:
        lines.append(
            "**Вывод:** Умеренный Jaccard similarity. Есть значимые различия между OCR и "
            "text extraction. Необходимо проанализировать, какие именно данные теряются/добавляются "
            "каждым методом."
        )
    else:
        lines.append(
            "**Вывод:** Низкий Jaccard similarity указывает на существенные различия. "
            "OCR pipeline может быть оправдан, если уникальные данные EasyOCR содержат "
            "ценную информацию (таблицы, печати, нестандартные шрифты)."
        )
    lines.append("")

    # Check numeric artifacts
    digits_match_count = sum(
        1 for r in results.values() if r["numeric_artifacts"]["digit_sequences_match"]
    )
    dollars_match_count = sum(
        1 for r in results.values() if r["numeric_artifacts"]["dollar_amounts_match"]
    )
    lines.append(
        f"- Числовые последовательности совпадают в {digits_match_count}/{len(results)} документах."
    )
    lines.append(
        f"- Долларовые суммы совпадают в {dollars_match_count}/{len(results)} документах."
    )
    lines.append("")

    # Per-document details
    lines.append("## По каждому документу")
    lines.append("")

    for stem, data in sorted(results.items()):
        vo = data["vocabulary_overlap"]
        bm = data["basic_metrics"]
        cd = data["content_differences"]
        na = data["numeric_artifacts"]
        st = data["structural"]

        lines.append(f"### {stem}")
        lines.append("")
        lines.append(
            f"- **Jaccard:** {vo['jaccard_similarity']:.4f} | "
            f"Words: {bm['words_easyocr']} (OCR) vs {bm['words_pdfbox']} (PDFBox) | "
            f"Chars: {bm['chars_easyocr']} vs {bm['chars_pdfbox']}"
        )
        lines.append(
            f"- **Только в OCR:** {vo['only_in_easyocr']} слов | "
            f"**Только в PDFBox:** {vo['only_in_pdfbox']} слов"
        )

        top_e = [e["word"] for e in cd["top20_only_in_easyocr"][:10]]
        top_p = [e["word"] for e in cd["top20_only_in_pdfbox"][:10]]
        if top_e:
            lines.append(f"- **Топ-10 только в OCR:** {', '.join(top_e)}")
        if top_p:
            lines.append(f"- **Топ-10 только в PDFBox:** {', '.join(top_p)}")

        lines.append(
            f"- **Числовые seq:** OCR={na['digit_sequences_easyocr']}, "
            f"PDFBox={na['digit_sequences_pdfbox']} "
            f"({'совпадают' if na['digit_sequences_match'] else 'НЕ совпадают'})"
        )
        lines.append(
            f"- **Долларовые суммы:** OCR={na['dollar_amounts_easyocr']}, "
            f"PDFBox={na['dollar_amounts_pdfbox']} "
            f"({'совпадают' if na['dollar_amounts_match'] else 'НЕ совпадают'})"
        )
        lines.append(
            f"- **Структура:** Заголовки {st['cap_lines_easyocr']} vs {st['cap_lines_pdfbox']}, "
            f"Пустые строки {st['blank_lines_easyocr']} vs {st['blank_lines_pdfbox']}"
        )
        lines.append("")

    # Recommendation
    lines.append("## Рекомендация")
    lines.append("")
    if avg_jaccard > 0.85:
        lines.append(
            "Для **vector PDF** документов Pennsylvania UJS court system PDFBox text extraction "
            "уже извлекает подавляющее большинство текстовой информации. OCR pipeline "
            "(EasyOCR или другие движки) **не оправдан** для этой категории документов "
            "как замена PDFBox."
        )
        lines.append("")
        lines.append("OCR может быть оправдан только для:")
        lines.append("- Scanned PDF (растровые, без text layer)")
        lines.append("- Документов с нестандартными шрифтами/кодировками")
        lines.append("- Извлечения информации из печатей, штампов, рукописных пометок")
    elif avg_jaccard > 0.6:
        lines.append(
            "Результаты неоднозначны. PDFBox покрывает основной текст, но EasyOCR "
            "находит дополнительную информацию. Рекомендуется гибридный подход: "
            "PDFBox как основной метод + OCR для страниц, где PDFBox возвращает мало текста."
        )
    else:
        lines.append(
            "OCR pipeline оправдан — EasyOCR существенно дополняет то, что извлекает PDFBox. "
            "Рекомендуется продолжить развитие OCR+RAG архитектуры."
        )
    lines.append("")

    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(
        description="Compare EasyOCR output vs PDFBox ground-truth"
    )
    parser.add_argument("--easyocr-dir", type=Path, default=DEFAULT_EASYOCR_DIR)
    parser.add_argument("--pdfbox-dir", type=Path, default=DEFAULT_PDFBOX_DIR)
    parser.add_argument("--output-dir", type=Path, default=DEFAULT_OUTPUT_DIR)
    args = parser.parse_args()

    easyocr_dir: Path = args.easyocr_dir
    pdfbox_dir: Path = args.pdfbox_dir
    output_dir: Path = args.output_dir

    per_doc_dir = output_dir / "per-document"
    per_doc_dir.mkdir(parents=True, exist_ok=True)

    # Find matching files
    easyocr_files = {f.stem: f for f in easyocr_dir.glob("*.txt")}
    pdfbox_files = {f.stem: f for f in pdfbox_dir.glob("*.txt")}
    common_stems = sorted(set(easyocr_files) & set(pdfbox_files))

    if not common_stems:
        print(f"ERROR: No matching .txt files in {easyocr_dir} and {pdfbox_dir}")
        return

    print(f"Comparing {len(common_stems)} documents...")

    results: dict[str, dict] = {}
    for stem in common_stems:
        e_text = easyocr_files[stem].read_text(encoding="utf-8")
        p_text = pdfbox_files[stem].read_text(encoding="utf-8")
        metrics = compare_one(e_text, p_text)
        results[stem] = metrics

        # Save per-document JSON
        out_path = per_doc_dir / f"{stem}.json"
        out_path.write_text(
            json.dumps(metrics, indent=2, ensure_ascii=False), encoding="utf-8"
        )
        vo = metrics["vocabulary_overlap"]
        print(f"  {stem}: jaccard={vo['jaccard_similarity']:.4f}")

    # Generate report
    report = generate_report(results, output_dir)
    report_path = output_dir / "comparison-report.md"
    report_path.write_text(report, encoding="utf-8")

    print(f"\nResults written to {output_dir}/")
    print(f"  - comparison-report.md")
    print(f"  - per-document/ ({len(common_stems)} files)")


if __name__ == "__main__":
    main()
