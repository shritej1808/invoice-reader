package com.shritej.invoicereader.validate;

import static com.shritej.invoicereader.model.Finding.*;

import com.shritej.invoicereader.model.Finding;
import com.shritej.invoicereader.model.InvoiceData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Business checks an accountant would do before claiming input tax credit. Each rule produces OK, WARN or ERROR with a code. */
public class InvoiceValidator {
    private final BigDecimal tolerance;

    public InvoiceValidator(BigDecimal tolerance) { this.tolerance = tolerance; }

    public List<Finding> validate(InvoiceData d, LocalDate today) {
        List<Finding> f = new ArrayList<>();
        required(f, d.invoiceNumber(), "INVOICE_NUMBER", "Invoice number");
        required(f, d.invoiceDate(), "INVOICE_DATE", "Invoice date");
        required(f, d.total(), "TOTAL", "Total amount");

        gstin(f, d.sellerGstin(), "SELLER_GSTIN", "Seller GSTIN", true);
        gstin(f, d.buyerGstin(), "BUYER_GSTIN", "Buyer GSTIN", false);
        if (d.sellerGstin() != null && d.sellerGstin().equals(d.buyerGstin()))
            f.add(error("SAME_GSTIN", "Seller and buyer GSTIN are identical"));

        if (d.invoiceDate() != null && d.invoiceDate().isAfter(today))
            f.add(error("FUTURE_DATE", "Invoice date " + d.invoiceDate() + " is in the future"));

        boolean hasCgstSgst = nz(d.cgst()) || nz(d.sgst()), hasIgst = nz(d.igst());
        if (hasCgstSgst && hasIgst) f.add(error("TAX_TYPE_MIX", "Invoice charges both CGST/SGST and IGST"));
        if (hasCgstSgst && !Objects.equals(scale(d.cgst()), scale(d.sgst())))
            f.add(error("CGST_SGST_MISMATCH", "CGST " + d.cgst() + " and SGST " + d.sgst() + " should be equal"));

        if (Gstin.wellFormed(d.sellerGstin()) && Gstin.wellFormed(d.buyerGstin())) {
            boolean intra = d.sellerGstin().substring(0, 2).equals(d.buyerGstin().substring(0, 2));
            if (intra && hasIgst) f.add(error("WRONG_TAX_TYPE", "Same-state supply (" + Gstin.state(d.sellerGstin()) + ") should use CGST+SGST, not IGST"));
            else if (!intra && hasCgstSgst) f.add(error("WRONG_TAX_TYPE", "Inter-state supply (" + Gstin.state(d.sellerGstin()) + " → "
                    + Gstin.state(d.buyerGstin()) + ") should use IGST, not CGST+SGST"));
            else if (hasCgstSgst || hasIgst) f.add(ok("TAX_TYPE", (intra ? "Intra" : "Inter") + "-state supply uses the correct tax type"));
        }

        if (d.taxableValue() != null && d.total() != null) {
            BigDecimal tax = z(d.cgst()).add(z(d.sgst())).add(z(d.igst()));
            BigDecimal computed = d.taxableValue().add(tax);
            BigDecimal diff = computed.subtract(d.total()).abs();
            if (diff.compareTo(tolerance) <= 0) f.add(ok("TOTAL_MATCH", "Taxable " + d.taxableValue() + " + tax " + tax + " = total " + d.total()));
            else f.add(error("TOTAL_MISMATCH", "Taxable " + d.taxableValue() + " + tax " + tax + " = " + computed + " but invoice total is " + d.total()));
            if (d.taxableValue().signum() > 0 && tax.signum() > 0) {
                double rate = tax.doubleValue() / d.taxableValue().doubleValue() * 100;
                boolean standard = List.of(0.1, 0.25, 1.5, 3.0, 5.0, 12.0, 18.0, 28.0).stream().anyMatch(r -> Math.abs(r - rate) < 0.6);
                f.add(standard ? ok("GST_RATE", "Effective GST rate %.1f%% is a standard slab".formatted(rate))
                        : warn("GST_RATE", "Effective GST rate %.1f%% is not a standard slab (mixed rates or an error?)".formatted(rate)));
            }
        }
        if (d.hsnCodes() == null || d.hsnCodes().isEmpty()) f.add(warn("HSN_MISSING", "No HSN/SAC codes found (mandatory above ₹5 crore turnover)"));
        return f;
    }

    public static String status(List<Finding> f) {
        if (f.stream().anyMatch(x -> x.level() == Finding.Level.ERROR)) return "ERROR";
        if (f.stream().anyMatch(x -> x.level() == Finding.Level.WARN)) return "WARN";
        return "OK";
    }

    private static void required(List<Finding> f, Object v, String code, String label) {
        if (v == null) f.add(error(code + "_MISSING", label + " not found"));
    }

    private static void gstin(List<Finding> f, String g, String code, String label, boolean mandatory) {
        if (g == null) {
            f.add(mandatory ? error(code + "_MISSING", label + " not found") : warn(code + "_MISSING", label + " not found (B2C invoice?)"));
        } else if (!Gstin.wellFormed(g)) {
            f.add(error(code + "_FORMAT", label + " " + g + " is not a valid GSTIN format"));
        } else if (!Gstin.checksumValid(g)) {
            f.add(error(code + "_CHECKSUM", label + " " + g + " fails the checksum (typo or fake): expected last char " + Gstin.checkChar(g.substring(0, 14))));
        } else if (Gstin.state(g) == null) {
            f.add(error(code + "_STATE", label + " " + g + " has unknown state code " + g.substring(0, 2)));
        } else {
            f.add(ok(code, label + " " + g + " valid (" + Gstin.state(g) + ", PAN " + Gstin.pan(g) + ")"));
        }
    }

    private static boolean nz(BigDecimal b) { return b != null && b.signum() != 0; }
    private static BigDecimal z(BigDecimal b) { return b == null ? BigDecimal.ZERO : b; }
    private static BigDecimal scale(BigDecimal b) { return b == null ? null : b.setScale(2, java.math.RoundingMode.HALF_UP); }
}
