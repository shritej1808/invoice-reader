package com.shritej.invoicereader.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Fields extracted from one invoice. Every field is nullable: extractors fill what they can and {@link #merge} lets a
 * second extractor (the LLM) fill only the gaps, never overwrite rule-based values.
 */
public record InvoiceData(String invoiceNumber, LocalDate invoiceDate, String sellerName, String sellerGstin,
                          String buyerGstin, String placeOfSupply, List<String> hsnCodes, BigDecimal taxableValue,
                          BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal total) {

    public static InvoiceData empty() {
        return new InvoiceData(null, null, null, null, null, null, List.of(), null, null, null, null, null);
    }

    public InvoiceData merge(InvoiceData o) {
        if (o == null) return this;
        return new InvoiceData(or(invoiceNumber, o.invoiceNumber), or(invoiceDate, o.invoiceDate), or(sellerName, o.sellerName),
                or(sellerGstin, o.sellerGstin), or(buyerGstin, o.buyerGstin), or(placeOfSupply, o.placeOfSupply),
                hsnCodes == null || hsnCodes.isEmpty() ? (o.hsnCodes == null ? List.of() : o.hsnCodes) : hsnCodes,
                or(taxableValue, o.taxableValue), or(cgst, o.cgst), or(sgst, o.sgst), or(igst, o.igst), or(total, o.total));
    }

    private static <T> T or(T a, T b) { return a != null ? a : b; }
}
