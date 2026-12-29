package com.shritej.invoicereader;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("reader")
public record ReaderProperties(@DefaultValue Ocr ocr, @DefaultValue Llm llm, @DefaultValue("1.00") BigDecimal tolerance) {
    public record Ocr(@DefaultValue("tesseract") String tesseractPath, @DefaultValue("eng") String language) {}
    public record Llm(String apiKey, @DefaultValue("https://api.openai.com/v1") String baseUrl, @DefaultValue("gpt-4o-mini") String model) {
        public boolean enabled() { return apiKey != null && !apiKey.isBlank(); }
    }
}
