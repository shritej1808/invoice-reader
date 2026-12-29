package com.shritej.invoicereader.extract;

import com.shritej.invoicereader.model.InvoiceData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Regex extraction tuned for common Indian GST invoice layouts (Tally, Zoho, Busy, hand-made Excel PDFs).
 * Heuristics:
 * <ul>
 *   <li>GSTINs: every 15-char match of the GSTIN shape. The one near "buyer/bill to/ship to/customer" is the buyer,
 *       otherwise the first is the seller and the second the buyer.</li>
 *   <li>Amounts: the number at the end of a line that contains the label (e.g. "CGST @9% 900.00"). For totals the LAST
 *       matching line wins, because subtotals usually come first.</li>
 * </ul>
 */
@Component
public class RuleBasedExtractor {
    public static final Pattern GSTIN = Pattern.compile("\\b(\\d{2}[A-Z]{5}\\d{4}[A-Z][1-9A-Z]Z[0-9A-Z])\\b");
    private static final String AMT = "(?:Rs\\.?|INR|₹)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*$";
    private static final Pattern INVOICE_NO = Pattern.compile("(?im)(?:invoice|bill|inv)\\s*(?:no|number|#)\\.?\\s*[:\\-]?\\s*([A-Z0-9][A-Z0-9/\\-]{1,30})");
    private static final Pattern DATE = Pattern.compile("(?im)(?:invoice\\s*date|date\\s*of\\s*invoice|dated|date)\\s*[:\\-]?\\s*(\\d{1,2}[-/. ](?:\\d{1,2}|[A-Za-z]{3,9})[-/. ]\\d{2,4})");
    private static final Pattern HSN = Pattern.compile("(?i)(?:HSN|SAC)[^\\n]{0,20}?\\b(\\d{4,8})\\b");
    private static final Pattern HSN_ROW = Pattern.compile("(?m)^\\s*\\d+[.)]?\\s+.+?\\s(\\d{4,8})\\s+\\d");
    private static final Pattern POS = Pattern.compile("(?im)place\\s*of\\s*supply\\s*[:\\-]?\\s*([A-Za-z ]+?(?:\\(\\d{2}\\))?|\\d{2}[- ]?[A-Za-z ]+)\\s*$");
    private static final DateTimeFormatter DATES = new DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("[d-M-yyyy][d/M/yyyy][d.M.yyyy][d-M-yy][d/M/yy][d-MMM-yyyy][d MMM yyyy][d-MMM-yy][d MMMM yyyy]").toFormatter(Locale.ENGLISH);

    public InvoiceData extract(String raw) {
        String text = raw.replace('\r', '\n');
        List<String> gstins = new ArrayList<>(new LinkedHashSet<>(all(GSTIN, text.toUpperCase())));
        String buyer = gstinNear(text, "(?i)(buyer|bill(?:ed)?\\s*to|ship(?:ped)?\\s*to|customer|recipient|consignee)");
        String seller = gstins.stream().filter(g -> !g.equals(buyer)).findFirst().orElse(null);
        String buyerG = buyer != null ? buyer : gstins.stream().filter(g -> !g.equals(seller)).findFirst().orElse(null);

        Set<String> hsn = new LinkedHashSet<>(all(HSN, text));
        hsn.addAll(all(HSN_ROW, text));

        return new InvoiceData(first(INVOICE_NO, text), date(first(DATE, text)), sellerName(text), seller, buyerG,
                clean(first(POS, text)), List.copyOf(hsn),
                amount(text, "(?i)(taxable\\s*(value|amount)|sub\\s*-?total|assessable\\s*value)", false),
                amount(text, "(?i)\\bCGST\\b", false), amount(text, "(?i)\\b(SGST|UTGST)\\b", false),
                amount(text, "(?i)\\bIGST\\b", false),
                amount(text, "(?i)(grand\\s*total|total\\s*amount|invoice\\s*total|amount\\s*payable|net\\s*payable|total\\s*\\(inr\\)|^\\s*total\\b)", true));
    }

    private static List<String> all(Pattern p, String s) {
        List<String> out = new ArrayList<>();
        Matcher m = p.matcher(s);
        while (m.find()) out.add(m.group(1).trim());
        return out;
    }

    private static String first(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1).trim() : null;
    }

    private static String gstinNear(String text, String label) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (!Pattern.compile(label).matcher(lines[i]).find()) continue;
            for (int j = i; j < Math.min(lines.length, i + 6); j++) {
                Matcher m = GSTIN.matcher(lines[j].toUpperCase());
                if (m.find()) return m.group(1);
            }
        }
        return null;
    }

    private static BigDecimal amount(String text, String label, boolean last) {
        Pattern lp = Pattern.compile(label);
        Pattern ap = Pattern.compile(AMT);
        BigDecimal found = null;
        for (String line : text.split("\n")) {
            if (!lp.matcher(line).find() || line.toLowerCase().contains("in words")) continue;
            Matcher m = ap.matcher(line.trim());
            if (m.find()) {
                BigDecimal v = new BigDecimal(m.group(1).replace(",", ""));
                if (found == null || last) found = v;
            }
        }
        return found;
    }

    private static String sellerName(String text) {
        for (String line : text.split("\n")) {
            String l = line.trim();
            if (l.isEmpty() || l.matches("(?i).*(tax\\s*invoice|invoice|original|duplicate|gstin|page).*")) continue;
            if (l.matches(".*[A-Za-z]{3,}.*") && l.length() <= 80) return l;
        }
        return null;
    }

    static LocalDate date(String s) {
        if (s == null) return null;
        try {
            return LocalDate.parse(s.replaceAll("\\s+", " ").trim(), DATES);
        } catch (Exception e) {
            return null;
        }
    }

    private static String clean(String s) { return s == null ? null : s.trim(); }
}
