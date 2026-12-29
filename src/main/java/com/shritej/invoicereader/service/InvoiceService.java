package com.shritej.invoicereader.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shritej.invoicereader.ReaderProperties;
import com.shritej.invoicereader.extract.LlmExtractor;
import com.shritej.invoicereader.extract.RuleBasedExtractor;
import com.shritej.invoicereader.extract.TextExtractor;
import com.shritej.invoicereader.model.*;
import com.shritej.invoicereader.validate.InvoiceValidator;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Pipeline: bytes → text (PDF/OCR) → rule extraction → optional LLM gap-fill → validation → duplicate check → persist. */
@Service
public class InvoiceService {
    public record Processed(Long id, String fileName, String method, InvoiceData data, List<Finding> findings, String status) {}

    private final TextExtractor text;
    private final RuleBasedExtractor rules;
    private final LlmExtractor llm;
    private final InvoiceValidator validator;
    private final InvoiceRecordRepository repo;
    private final ObjectMapper json;
    private final Clock clock;

    public InvoiceService(TextExtractor text, RuleBasedExtractor rules, LlmExtractor llm, ReaderProperties props,
                          InvoiceRecordRepository repo, ObjectMapper json, Optional<Clock> clock) {
        this.text = text;
        this.rules = rules;
        this.llm = llm;
        this.validator = new InvoiceValidator(props.tolerance());
        this.repo = repo;
        this.json = json;
        this.clock = clock.orElse(Clock.systemDefaultZone());
    }

    public Processed process(String fileName, byte[] bytes) throws IOException {
        TextExtractor.Result t = text.extract(fileName, bytes);
        InvoiceData data = rules.extract(t.text());
        String method = t.method() + "+rules";
        if (llm.enabled() && hasGaps(data)) {
            var filled = llm.extract(t.text());
            if (filled.isPresent()) {
                data = data.merge(filled.get());
                method += "+llm";
            }
        }
        List<Finding> findings = new ArrayList<>(validator.validate(data, LocalDate.now(clock)));
        if (data.sellerGstin() != null && data.invoiceNumber() != null && repo.existsBySellerGstinAndInvoiceNumber(data.sellerGstin(), data.invoiceNumber()))
            findings.add(Finding.warn("DUPLICATE", "Invoice " + data.invoiceNumber() + " from " + data.sellerGstin() + " was already uploaded"));
        String status = InvoiceValidator.status(findings);

        InvoiceRecord r = new InvoiceRecord();
        r.setFileName(fileName);
        r.setInvoiceNumber(data.invoiceNumber());
        r.setSellerGstin(data.sellerGstin());
        r.setTotal(data.total());
        r.setStatus(status);
        r.setMethod(method);
        r.setDataJson(json.writeValueAsString(data));
        r.setFindingsJson(json.writeValueAsString(findings));
        r.setRawText(t.text().length() > 20000 ? t.text().substring(0, 20000) : t.text());
        r = repo.save(r);
        return new Processed(r.getId(), fileName, method, data, findings, status);
    }

    public Processed load(InvoiceRecord r) {
        try {
            return new Processed(r.getId(), r.getFileName(), r.getMethod(), json.readValue(r.getDataJson(), InvoiceData.class),
                    json.readValue(r.getFindingsJson(), new TypeReference<List<Finding>>() {}), r.getStatus());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean hasGaps(InvoiceData d) {
        return d.invoiceNumber() == null || d.invoiceDate() == null || d.sellerGstin() == null || d.total() == null || d.taxableValue() == null;
    }
}
