package com.shritej.invoicereader;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class InvoiceReaderApplication {
    public static void main(String[] args) {
        SpringApplication.run(InvoiceReaderApplication.class, args);
    }
}
