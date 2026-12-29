package com.shritej.invoicereader.extract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shritej.invoicereader.ReaderProperties;
import com.shritej.invoicereader.model.InvoiceData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Optional second pass with any OpenAI-compatible /chat/completions endpoint (OpenAI, Azure OpenAI, Groq, Ollama...).
 * Only used to fill gaps left by the rule-based extractor; its output is validated like everything else.
 * Disabled when reader.llm.api-key is empty. Text is truncated to 12k chars to bound cost.
 */
@Component
public class LlmExtractor {
    private static final Logger log = LoggerFactory.getLogger(LlmExtractor.class);
    private static final String PROMPT = """
            Extract fields from this Indian GST invoice text. Reply with ONLY a JSON object with keys:
            invoiceNumber, invoiceDate (YYYY-MM-DD), sellerName, sellerGstin, buyerGstin, placeOfSupply,
            hsnCodes (array of strings), taxableValue, cgst, sgst, igst, total (numbers, no currency symbols).
            Use null for anything not present. Do not guess.
            """;
    private final ReaderProperties.Llm cfg;
    private final ObjectMapper json;

    public LlmExtractor(ReaderProperties props, ObjectMapper json) {
        this.cfg = props.llm();
        this.json = json;
    }

    public boolean enabled() { return cfg.enabled(); }

    public Optional<InvoiceData> extract(String text) {
        if (!enabled()) return Optional.empty();
        try {
            String content = text.length() > 12000 ? text.substring(0, 12000) : text;
            JsonNode res = RestClient.create(cfg.baseUrl()).post().uri("/chat/completions")
                    .header("Authorization", "Bearer " + cfg.apiKey())
                    .body(Map.of("model", cfg.model(), "temperature", 0, "response_format", Map.of("type", "json_object"),
                            "messages", List.of(Map.of("role", "system", "content", PROMPT), Map.of("role", "user", "content", content))))
                    .retrieve().body(JsonNode.class);
            return Optional.of(parse(json.readTree(res.at("/choices/0/message/content").asText())));
        } catch (Exception e) {
            log.warn("LLM extraction failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    static InvoiceData parse(JsonNode n) {
        List<String> hsn = new ArrayList<>();
        n.path("hsnCodes").forEach(h -> hsn.add(h.asText()));
        return new InvoiceData(str(n, "invoiceNumber"), date(str(n, "invoiceDate")), str(n, "sellerName"), upper(str(n, "sellerGstin")),
                upper(str(n, "buyerGstin")), str(n, "placeOfSupply"), hsn, num(n, "taxableValue"), num(n, "cgst"), num(n, "sgst"),
                num(n, "igst"), num(n, "total"));
    }

    private static String str(JsonNode n, String f) { return n.hasNonNull(f) && !n.get(f).asText().isBlank() ? n.get(f).asText().trim() : null; }
    private static String upper(String s) { return s == null ? null : s.toUpperCase(); }
    private static LocalDate date(String s) { try { return s == null ? null : LocalDate.parse(s); } catch (Exception e) { return null; } }
    private static BigDecimal num(JsonNode n, String f) {
        String s = str(n, f);
        try { return s == null ? null : new BigDecimal(s.replace(",", "")); } catch (Exception e) { return null; }
    }
}
