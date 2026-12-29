package com.shritej.invoicereader.model;

/** One validation outcome. ERROR = invoice is wrong or unusable for input tax credit, WARN = suspicious, OK = check passed. */
public record Finding(Level level, String code, String message) {
    public enum Level { OK, WARN, ERROR }

    public static Finding ok(String code, String m) { return new Finding(Level.OK, code, m); }
    public static Finding warn(String code, String m) { return new Finding(Level.WARN, code, m); }
    public static Finding error(String code, String m) { return new Finding(Level.ERROR, code, m); }
}
