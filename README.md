# GST Invoice Reader

**Drop in an Indian GST invoice (PDF, photo or text) and get clean, validated data out.** It extracts the invoice number, date, GSTINs, HSN/SAC codes, taxable value, CGST, SGST, IGST and total, then checks what an accountant checks before claiming input tax credit.

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![PDFBox](https://img.shields.io/badge/PDFBox-3-D22128)
![Tesseract](https://img.shields.io/badge/OCR-Tesseract-5A5A5A)
![CI](https://github.com/shritej1808/invoice-reader/actions/workflows/ci.yml/badge.svg)

> **AI assistants and new contributors:** read [`AGENTS.md`](AGENTS.md) first. It covers the pipeline, extraction heuristics, every validation rule, the file map and the roadmap.

## Why
Small businesses and accountants in India key in hundreds of purchase invoices by hand each month to reconcile against GSTR-2B. Typos in GSTINs, wrong tax types (CGST+SGST on an inter-state supply) and totals that don't add up cost real money in rejected input tax credit.

## What it checks
| Check | Example finding |
|---|---|
| GSTIN format and **mod-36 checksum** | `SELLER_GSTIN_CHECKSUM`: typo or fake GSTIN |
| State code lookup | "Karnataka, PAN ABCDE1234F" |
| **Tax type versus states** | Inter-state supply must use IGST; same-state must use CGST+SGST |
| CGST = SGST | `CGST_SGST_MISMATCH` |
| Taxable + tax = total (±₹1) | `TOTAL_MISMATCH` |
| Effective rate is a GST slab | Warns on 13.7% (mixed rates or an error) |
| Future date, missing fields, missing HSN | Errors and warnings |
| **Duplicate upload** | Same seller GSTIN + invoice number |

Results export as a **CSV in GSTR-2B column order** for reconciliation.

## How it reads
1. **PDF with text** → PDFBox.
2. **Scanned PDF or photo** → Tesseract OCR (included in the Docker image).
3. **Rule-based extraction** tuned for Tally, Zoho and Busy layouts.
4. **Optional LLM gap-fill:** any OpenAI-compatible API fills only the fields the rules missed. The output is validated the same way and never overwrites rule-based values.

## Quick start
```bash
mvn spring-boot:run                       # text PDFs and .txt work without Tesseract
# open http://localhost:8080 and drop src/test/resources/samples/intra-state.txt
```
With OCR:
```bash
docker build -t invoice-reader . && docker run -p 8080:8080 -v $PWD/data:/app/data invoice-reader
```
Optional LLM:
```bash
export LLM_API_KEY=sk-...                 # LLM_BASE_URL / LLM_MODEL for Groq, Azure, Ollama and others
```

## API
| Method | Path | Description |
|---|---|---|
| POST | `/api/invoices` (multipart `file`) | Read, validate and store |
| POST | `/api/invoices/text` (text/plain) | Same, for raw text |
| GET | `/api/invoices`, `/api/invoices/{id}` | List or detail with findings |
| DELETE | `/api/invoices/{id}` | Delete |
| GET | `/api/invoices.csv` | GSTR-2B style export |

## Local development (IDE)
1. Install JDK 21 and Maven 3.9+. Optionally install `tesseract-ocr` (`apt install tesseract-ocr`, `brew install tesseract`, or the UB-Mannheim build on Windows) for images and scans.
2. IntelliJ: open `pom.xml` as a project and run `InvoiceReaderApplication`. VS Code: use the Java and Spring Boot extension packs.
3. `mvn verify`: the tests generate a PDF on the fly and need no Tesseract or network.

## Privacy
Invoices stay in your database (H2 file `./data` by default). Text is only sent to an LLM if you set `LLM_API_KEY`.

## License
MIT
