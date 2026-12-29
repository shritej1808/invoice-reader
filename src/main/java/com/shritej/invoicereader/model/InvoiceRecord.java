package com.shritej.invoicereader.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Persisted result: original filename, extracted data and findings as JSON (schema-free so fields can evolve), plus key columns for listing. */
@Entity
@Table(name = "invoice_record")
public class InvoiceRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String fileName;
    private String invoiceNumber;
    private String sellerGstin;
    private java.math.BigDecimal total;
    private String status;
    private String method;
    @Lob @Column(columnDefinition = "TEXT") private String dataJson;
    @Lob @Column(columnDefinition = "TEXT") private String findingsJson;
    @Lob @Column(columnDefinition = "TEXT") private String rawText;
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getFileName() { return fileName; }
    public void setFileName(String v) { fileName = v; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String v) { invoiceNumber = v; }
    public String getSellerGstin() { return sellerGstin; }
    public void setSellerGstin(String v) { sellerGstin = v; }
    public java.math.BigDecimal getTotal() { return total; }
    public void setTotal(java.math.BigDecimal v) { total = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getMethod() { return method; }
    public void setMethod(String v) { method = v; }
    public String getDataJson() { return dataJson; }
    public void setDataJson(String v) { dataJson = v; }
    public String getFindingsJson() { return findingsJson; }
    public void setFindingsJson(String v) { findingsJson = v; }
    public String getRawText() { return rawText; }
    public void setRawText(String v) { rawText = v; }
    public Instant getCreatedAt() { return createdAt; }
}
