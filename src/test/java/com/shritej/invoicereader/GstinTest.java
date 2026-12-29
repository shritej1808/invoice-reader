package com.shritej.invoicereader;

import static org.assertj.core.api.Assertions.assertThat;

import com.shritej.invoicereader.validate.Gstin;
import org.junit.jupiter.api.Test;

class GstinTest {
    @Test
    void acceptsValidChecksums() {
        assertThat(Gstin.checksumValid("27AAPFU0939F1ZV")).isTrue();   // widely published sample GSTIN
        assertThat(Gstin.checksumValid("29ABCDE1234F1ZW")).isTrue();
        assertThat(Gstin.state("29ABCDE1234F1ZW")).isEqualTo("Karnataka");
        assertThat(Gstin.pan("29ABCDE1234F1ZW")).isEqualTo("ABCDE1234F");
    }

    @Test
    void rejectsTyposAndBadShapes() {
        assertThat(Gstin.checksumValid("29ABCDE1234F1ZX")).isFalse();
        assertThat(Gstin.checksumValid("29ABCDE1234F1Z")).isFalse();
        assertThat(Gstin.wellFormed("29abcde1234f1zw")).isFalse();
        assertThat(Gstin.checkChar("29ABCDE1234F1Z")).isEqualTo('W');
    }
}
