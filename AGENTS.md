# AGENTS.md: full context for AI assistants and contributors

Everything needed to continue **invoice-reader** without prior conversation. Read it before editing, and keep it current.

## 1. Purpose
- **Problem:** Indian MSMEs and accountants manually key purchase invoices to reconcile with GSTR-2B. Mistakes (GSTIN typos, wrong tax type, totals that don't add up, duplicates) lose input tax credit (ITC).
- **Solution:** upload → extract → validate with explainable findings → export.
- **Users:** small-business owners and accountants; portfolio piece for document AI and domain validation.
- **Non-goals now:** e-invoice IRN/QR verification, filing GST returns, multi-user accounts.

## 2. Stack
| Choice | Why |
|---|---|
| Java 21 and Spring Boot 3.3 | Owner's stack |
| PDFBox 3.0.3 | Text-layer extraction and page rendering for OCR |
| Tesseract CLI (not tess4j) | No JNI or native-library pain; installed via apt in the Dockerfile. OCR is optional at runtime |
| OpenAI-compatible REST via `RestClient` | Provider-agnostic; disabled unless `LLM_API_KEY` is set |
| JPA, H2 file by default, Postgres optional | Zero setup. `ddl-auto: update` (see roadmap) |
| Static HTML and JS (bento CSS) | No front-end build |

## 3. Pipeline (`service/InvoiceService.process`)
```
bytes ─► TextExtractor ─► RuleBasedExtractor ─► (LLM gap-fill if enabled and fields missing) ─► InvoiceValidator
         pdf-text | pdf-ocr | image-ocr | text                    merge() never overwrites            + DUPLICATE check
                                                                                                        ─► InvoiceRecord (JSON columns)
```
- `method` records how it was read, for example `pdf-text+rules` or `image-ocr+rules+llm`.
- **Scanned-PDF rule:** if the PDFBox text is under 40 characters, render up to 5 pages at 300 DPI grayscale and OCR them.
- `hasGaps` = missing invoice number, date, seller GSTIN, total or taxable value. Only then is the LLM called (cost control).
- Status = ERROR if any ERROR finding, else WARN if any WARN, else OK.

## 4. Extraction heuristics (`extract/RuleBasedExtractor`)
- **GSTIN regex:** `\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]`, run on the upper-cased text, keeping unique values in order.
- **Buyer:** the first GSTIN on a line at or within 5 lines after a label matching buyer, bill to, ship to, customer, recipient or consignee. **Seller:** the first GSTIN that isn't the buyer's.
- **Amounts:** for lines containing a label, take the number at the **end of the line** (optional Rs, INR or ₹, Indian commas OK). Lines containing "in words" are ignored. For totals the **last** matching line wins (subtotals come first); for others the first wins.
- **Invoice number:** after `invoice|bill|inv` + `no|number|#`.
- **Date:** after `invoice date|dated|date`. Formats: d-M-yyyy, d/M/yyyy, d.M.yyyy, 2-digit years, d-MMM-yyyy, d MMMM yyyy.
- **HSN:** `HSN|SAC` followed by 4–8 digits, **plus** table rows `<sl> <desc> <4-8 digits> <number>`.
- **Seller name:** the first line with 3 or more letters that isn't a "tax invoice/original/gstin/page" header and is at most 80 characters.
- **Known weak spots:** multi-column PDFs where PDFBox interleaves columns; invoices with several tax rates (per-rate CGST lines, where only the first is taken); OCR noise on GSTINs (0/O, 1/I).

## 5. Validation rules (`validate/InvoiceValidator`, `Gstin`)
| Code | Level | Rule |
|---|---|---|
| `INVOICE_NUMBER_MISSING`, `INVOICE_DATE_MISSING`, `TOTAL_MISSING` | ERROR | Required |
| `SELLER_GSTIN_*` | ERROR | Missing, bad format, bad checksum or unknown state |
| `BUYER_GSTIN_MISSING` | WARN | Possibly a B2C invoice |
| `BUYER_GSTIN_*` (format, checksum, state) | ERROR | |
| `SAME_GSTIN` | ERROR | Seller = buyer |
| `FUTURE_DATE` | ERROR | Date after today (Clock injectable) |
| `TAX_TYPE_MIX` | ERROR | Both IGST and CGST/SGST |
| `CGST_SGST_MISMATCH` | ERROR | Not equal at 2 decimal places |
| `WRONG_TAX_TYPE` | ERROR | Same state code with IGST, or different state codes with CGST+SGST |
| `TOTAL_MISMATCH` / `TOTAL_MATCH` | ERROR / OK | `taxable + cgst + sgst + igst` vs total, with `reader.tolerance` (₹1) |
| `GST_RATE` | WARN / OK | Effective rate within 0.6 of {0.1, 0.25, 1.5, 3, 5, 12, 18, 28} |
| `HSN_MISSING` | WARN | |
| `DUPLICATE` | WARN | Same seller GSTIN + invoice number already stored (added in the service) |

The GSTIN checksum is mod-36: for each of the first 14 characters, value × (1 for even index, 2 for odd), sum (p/36 + p%36), check = (36 − sum%36)%36. It was verified against the published sample `27AAPFU0939F1ZV`. Test fixtures use **made-up GSTINs with valid checksums** (`29ABCDE1234F1ZW`, `27PQRSX5678K1ZY`, `29WXYZA9876B1ZM`), so no real businesses are referenced.

## 6. File map
| Path | Responsibility |
|---|---|
| `ReaderProperties.java` | `reader.ocr.*`, `reader.llm.*`, `reader.tolerance` |
| `model/InvoiceData.java` | Extracted fields and `merge()` (fills gaps only) |
| `model/Finding.java` | Level, code, message |
| `model/InvoiceRecord(.java/Repository)` | Persistence: key columns plus JSON `dataJson`, `findingsJson`, and `rawText` (truncated to 20k) |
| `extract/TextExtractor.java` | PDF, OCR or text |
| `extract/RuleBasedExtractor.java` | Section 4 |
| `extract/LlmExtractor.java` | JSON-mode prompt; truncates input to 12k characters; failures are logged and ignored |
| `validate/Gstin.java` | Checksum, state map (incl. 38 Ladakh, 97, 99), PAN |
| `validate/InvoiceValidator.java` | Section 5 |
| `service/InvoiceService.java` | Section 3 |
| `web/ApiController.java` | REST and CSV (CSV escapes leading `= + - @` against formula injection) |
| `resources/static/*` | Drag-and-drop UI, list, detail, export |
| `src/test/resources/samples/*.txt` | Realistic sample invoices (also good for manual testing) |

## 7. Tests
- `GstinTest`: valid and invalid checksums, state, PAN.
- `ExtractAndValidateTest`: a full intra-state sample is OK with all fields extracted; an inter-state invoice with CGST/SGST plus a wrong total gives `WRONG_TAX_TYPE` and `TOTAL_MISMATCH`; checksum typo, future date and mixed tax; `merge()` semantics.
- `ApiIntegrationTest`: builds a real PDF with PDFBox, uploads it (pdf-text path, OK), re-uploads it (DUPLICATE gives WARN), checks the CSV contents, and plain text with no fields gives ERROR.
- Test profile: `application-test.yml` (in-memory H2). Never name it `application.yml`.

## 8. Roadmap (priority order)
1. **Line items:** extract a table of rows (description, HSN, qty, rate, amount, tax rate) and validate the sum of rows against the taxable value; support multiple tax rates per invoice.
2. **GSTR-2B reconciliation:** upload the portal's 2B JSON or Excel and match by GSTIN + invoice number + amount → matched, mismatched, missing in 2B, or missing in books.
3. **E-invoice QR:** decode the signed QR (JWT) on e-invoices, check IRN fields against the extracted data, and optionally verify the NIC signature.
4. **OCR quality:** image pre-processing (deskew, threshold) and GSTIN-aware correction (O→0 in digit positions), re-checking the checksum after correction.
5. **Flyway migrations and Postgres compose.**
6. **Auth and multi-company** (tenant per GSTIN).
7. **WhatsApp or email intake:** forward a photo and get a validation reply.

## 9. Verify a change
```bash
mvn -B verify
mvn spring-boot:run
curl -F file=@src/test/resources/samples/intra-state.txt localhost:8080/api/invoices   # expect status OK
curl -F file=@src/test/resources/samples/wrong-tax.txt localhost:8080/api/invoices     # expect WRONG_TAX_TYPE, TOTAL_MISMATCH
```

## UI theme
The UI uses the shared kit `bento.css` + `theme.js` (identical copies in all of the owner's repos; edit the master copy and re-copy). This app uses `<html data-theme="finance">`; themes: bento, ops, finance, bank, chat, ai, link. `theme.js` sets `data-mode` (light/dark) from localStorage key `ui-mode`, falling back to the OS preference, and injects the toggle into `.top`. **Never hard-code colours** in pages or JS: use variables (`--ink`, `--muted`, `--surface`, `--surface-2`, `--line`, `--accent`, `--ok`, `--warn`, `--bad`, `--c1`..`--c5`). For SVG use `style="stroke:var(--c1)"`, because CSS variables don't work in presentation attributes. All URLs in the UI are relative so the app also works behind a path prefix (e.g. `/shritej1808/<app>/`).
