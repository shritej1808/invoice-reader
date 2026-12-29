package com.shritej.invoicereader.model;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceRecordRepository extends JpaRepository<InvoiceRecord, Long> {
    List<InvoiceRecord> findTop200ByOrderByCreatedAtDesc();
    boolean existsBySellerGstinAndInvoiceNumber(String sellerGstin, String invoiceNumber);
}
