package com.shritej.invoicereader.web;

import com.shritej.invoicereader.model.InvoiceRecordRepository;
import com.shritej.invoicereader.service.InvoiceService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final InvoiceService service;
    private final InvoiceRecordRepository repo;

    public ApiController(InvoiceService service, InvoiceRecordRepository repo) {
        this.service = service;
        this.repo = repo;
    }

    @PostMapping(value = "/invoices", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) return ResponseEntity.badRequest().body(Map.of("error", "Empty file"));
        try {
            return ResponseEntity.status(201).body(service.process(file.getOriginalFilename(), file.getBytes()));
        } catch (IOException e) {
            return ResponseEntity.unprocessableEntity().body(Map.of("error", e.getMessage()));
        }
    }

    /** Plain-text input, handy for testing and for piping OCR output from elsewhere. */
    @PostMapping(value = "/invoices/text", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<?> text(@RequestBody String body) throws IOException {
        return ResponseEntity.status(201).body(service.process("pasted.txt", body.getBytes()));
    }

    @GetMapping("/invoices")
    public List<InvoiceService.Processed> list() {
        return repo.findTop200ByOrderByCreatedAtDesc().stream().map(service::load).toList();
    }

    @GetMapping("/invoices/{id}")
    public ResponseEntity<InvoiceService.Processed> get(@PathVariable Long id) {
        return repo.findById(id).map(service::load).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/invoices/{id}")
    public void delete(@PathVariable Long id) { repo.deleteById(id); }

    /** CSV in a GSTR-2B-like column order so it can be pasted next to the portal download for reconciliation. */
    @GetMapping(value = "/invoices.csv", produces = "text/csv")
    public ResponseEntity<String> csv() {
        StringBuilder sb = new StringBuilder("Supplier GSTIN,Supplier Name,Invoice Number,Invoice Date,Place of Supply,Taxable Value,IGST,CGST,SGST,Invoice Value,Status\n");
        for (var p : list()) {
            var d = p.data();
            sb.append(String.join(",", q(d.sellerGstin()), q(d.sellerName()), q(d.invoiceNumber()), q(d.invoiceDate()), q(d.placeOfSupply()),
                    q(d.taxableValue()), q(d.igst()), q(d.cgst()), q(d.sgst()), q(d.total()), q(p.status()))).append('\n');
        }
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=invoices.csv").body(sb.toString());
    }

    private static String q(Object o) {
        if (o == null) return "";
        String s = o.toString();
        if (s.matches("^[=+\\-@].*")) s = "'" + s;   // block CSV formula injection in Excel
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
