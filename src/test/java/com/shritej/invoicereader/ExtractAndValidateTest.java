package com.shritej.invoicereader;

import static org.assertj.core.api.Assertions.assertThat;

import com.shritej.invoicereader.extract.RuleBasedExtractor;
import com.shritej.invoicereader.model.Finding;
import com.shritej.invoicereader.model.InvoiceData;
import com.shritej.invoicereader.validate.InvoiceValidator;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExtractAndValidateTest {
    private final RuleBasedExtractor extractor = new RuleBasedExtractor();
    private final InvoiceValidator validator = new InvoiceValidator(new BigDecimal("1.00"));
    private final LocalDate today = LocalDate.of(2026, 6, 1);

    private static String sample(String n) throws Exception {
        return new String(ExtractAndValidateTest.class.getResourceAsStream("/samples/" + n).readAllBytes(), StandardCharsets.UTF_8);
    }

    private static List<String> codes(List<Finding> f, Finding.Level l) {
        return f.stream().filter(x -> x.level() == l).map(Finding::code).toList();
    }

    @Test
    void extractsIntraStateInvoice() throws Exception {
        InvoiceData d = extractor.extract(sample("intra-state.txt"));
        assertThat(d.invoiceNumber()).isEqualTo("ST/2026/0142");
        assertThat(d.invoiceDate()).isEqualTo(LocalDate.of(2026, 1, 12));
        assertThat(d.sellerName()).isEqualTo("SHARMA TRADERS PVT LTD");
        assertThat(d.sellerGstin()).isEqualTo("29ABCDE1234F1ZW");
        assertThat(d.buyerGstin()).isEqualTo("29WXYZA9876B1ZM");
        assertThat(d.hsnCodes()).contains("7326", "998719");
        assertThat(d.taxableValue()).isEqualByComparingTo("10000");
        assertThat(d.cgst()).isEqualByComparingTo("900");
        assertThat(d.sgst()).isEqualByComparingTo("900");
        assertThat(d.igst()).isNull();
        assertThat(d.total()).isEqualByComparingTo("11800");

        var f = validator.validate(d, today);
        assertThat(InvoiceValidator.status(f)).isEqualTo("OK");
        assertThat(codes(f, Finding.Level.OK)).contains("SELLER_GSTIN", "BUYER_GSTIN", "TAX_TYPE", "TOTAL_MATCH", "GST_RATE");
    }

    @Test
    void flagsInterStateInvoiceChargingCgstSgstAndWrongTotal() throws Exception {
        InvoiceData d = extractor.extract(sample("wrong-tax.txt"));
        assertThat(d.sellerGstin()).isEqualTo("27PQRSX5678K1ZY");
        assertThat(d.buyerGstin()).isEqualTo("29WXYZA9876B1ZM");
        assertThat(d.invoiceDate()).isEqualTo(LocalDate.of(2026, 2, 3));
        var f = validator.validate(d, today);
        assertThat(codes(f, Finding.Level.ERROR)).contains("WRONG_TAX_TYPE", "TOTAL_MISMATCH");
    }

    @Test
    void catchesChecksumTypoFutureDateAndMixedTax() {
        InvoiceData d = new InvoiceData("X1", LocalDate.of(2027, 1, 1), "A", "29ABCDE1234F1ZX", null, null, List.of("1234"),
                new BigDecimal("100"), new BigDecimal("9"), new BigDecimal("9"), new BigDecimal("18"), new BigDecimal("136"));
        var errors = codes(validator.validate(d, today), Finding.Level.ERROR);
        assertThat(errors).contains("SELLER_GSTIN_CHECKSUM", "FUTURE_DATE", "TAX_TYPE_MIX");
    }

    @Test
    void mergeOnlyFillsGaps() {
        InvoiceData a = InvoiceData.empty().merge(new InvoiceData("N1", null, null, "G1", null, null, List.of(), null, null, null, null, BigDecimal.TEN));
        InvoiceData b = a.merge(new InvoiceData("N2", LocalDate.of(2026, 1, 1), null, "G2", null, null, List.of("99"), null, null, null, null, BigDecimal.ONE));
        assertThat(b.invoiceNumber()).isEqualTo("N1");
        assertThat(b.sellerGstin()).isEqualTo("G1");
        assertThat(b.invoiceDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(b.total()).isEqualByComparingTo("10");
        assertThat(b.hsnCodes()).containsExactly("99");
    }
}
