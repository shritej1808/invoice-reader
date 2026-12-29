package com.shritej.invoicereader;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {
    @Autowired MockMvc mvc;

    private static byte[] pdf(String... lines) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.setLeading(15);
                cs.newLineAtOffset(50, 740);
                for (String l : lines) { cs.showText(l); cs.newLine(); }
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void readsTextPdfValidatesAndDetectsDuplicate() throws Exception {
        byte[] bytes = pdf("SHARMA TRADERS PVT LTD", "GSTIN: 29ABCDE1234F1ZW", "Invoice No: PDF-77", "Invoice Date: 05-01-2026",
                "Bill To: Acme", "GSTIN: 29WXYZA9876B1ZM", "HSN 7326", "Taxable Value 1,000.00", "CGST 9% 90.00", "SGST 9% 90.00", "Grand Total 1,180.00");
        var file = new MockMultipartFile("file", "inv.pdf", "application/pdf", bytes);
        mvc.perform(multipart("/api/invoices").file(file)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.method").value("pdf-text+rules"))
                .andExpect(jsonPath("$.data.invoiceNumber").value("PDF-77"))
                .andExpect(jsonPath("$.status").value("OK"));
        mvc.perform(multipart("/api/invoices").file(file)).andExpect(jsonPath("$.status").value("WARN"))
                .andExpect(jsonPath("$.findings[?(@.code=='DUPLICATE')]").exists());
        mvc.perform(get("/api/invoices.csv")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"29ABCDE1234F1ZW\",\"SHARMA TRADERS PVT LTD\",\"PDF-77\"")));
    }

    @Test
    void acceptsPlainText() throws Exception {
        mvc.perform(post("/api/invoices/text").contentType("text/plain").content("hello"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ERROR"));
    }
}
