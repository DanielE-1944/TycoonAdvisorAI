package com.tycoonadvisorai.app;

/** Two-language text helper. */
public final class Txt {
    public static volatile boolean hebrew = true;

    private Txt() { }

    public static String t(String he, String en) {
        return hebrew ? he : en;
    }
}
