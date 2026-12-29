package com.tycoonadvisorai.app;

/** Static description of the 40 tiles. */
public final class Board {
    public static final int SIZE = 40;
    public static final int START = 0, CITY = 1, AIRPORT = 2, UTILITY = 3, NEWS = 4, TAX = 5,
            CUSTOMS = 6, FESTIVAL = 7, GO_CUSTOMS = 8;
    public static final int CUSTOMS_POS = 7;
    public static final int MAX_LEVEL = 4;
    private static final int[] MULT = {1, 5, 14, 30, 48};

    public static final int[] TYPE = new int[SIZE];
    public static final int[] GROUP = new int[SIZE]; // 0-7 for cities, otherwise -1
    public static final int[] PRICE = new int[SIZE]; // for TAX tiles: the amount to pay
    public static final String[] HE = new String[SIZE];
    public static final String[] EN = new String[SIZE];
    public static final int[][] MEMBERS = new int[8][3];

    static {
        java.util.Arrays.fill(GROUP, -1);
        set(0, START, 0, "התחלה", "Start");
        set(7, CUSTOMS, 0, "מכס", "Customs");
        set(20, FESTIVAL, 0, "פסטיבל", "Festival");
        set(27, GO_CUSTOMS, 0, "עיכוב", "Detained");
        for (int i : new int[]{2, 13, 23, 33}) set(i, NEWS, 0, "חדשות", "News");
        set(6, TAX, 150, "מס הכנסה", "Income tax");
        set(38, TAX, 100, "מס יוקרה", "Luxury tax");
        set(5, AIRPORT, 200, "תעופה צפון", "North Air");
        set(16, AIRPORT, 200, "תעופה מזרח", "East Air");
        set(25, AIRPORT, 200, "תעופה דרום", "South Air");
        set(35, AIRPORT, 200, "תעופה מערב", "West Air");
        set(10, UTILITY, 160, "אנרגיה", "Energy");
        set(30, UTILITY, 160, "תקשורת", "Telecom");
        city(0, 0, 1, 80, "קהיר", "Cairo");
        city(0, 1, 3, 80, "ניירובי", "Nairobi");
        city(0, 2, 4, 100, "האנוי", "Hanoi");
        city(1, 0, 8, 120, "אתונה", "Athens");
        city(1, 1, 9, 120, "לימה", "Lima");
        city(1, 2, 11, 140, "בנגקוק", "Bangkok");
        city(2, 0, 12, 160, "איסטנבול", "Istanbul");
        city(2, 1, 14, 160, "מקסיקו", "Mexico C.");
        city(2, 2, 15, 180, "ב. איירס", "B. Aires");
        city(3, 0, 17, 200, "ליסבון", "Lisbon");
        city(3, 1, 18, 200, "פראג", "Prague");
        city(3, 2, 19, 220, "ורשה", "Warsaw");
        city(4, 0, 21, 240, "מדריד", "Madrid");
        city(4, 1, 22, 240, "רומא", "Rome");
        city(4, 2, 24, 260, "ברלין", "Berlin");
        city(5, 0, 26, 280, "סיאול", "Seoul");
        city(5, 1, 28, 280, "סידני", "Sydney");
        city(5, 2, 29, 300, "תל אביב", "Tel Aviv");
        city(6, 0, 31, 320, "דובאי", "Dubai");
        city(6, 1, 32, 320, "סינגפור", "Singapore");
        city(6, 2, 34, 340, "פריז", "Paris");
        city(7, 0, 36, 360, "טוקיו", "Tokyo");
        city(7, 1, 37, 380, "לונדון", "London");
        city(7, 2, 39, 400, "ניו יורק", "New York");
    }

    private Board() { }

    private static void set(int i, int type, int price, String he, String en) {
        TYPE[i] = type;
        PRICE[i] = price;
        HE[i] = he;
        EN[i] = en;
    }

    private static void city(int group, int k, int i, int price, String he, String en) {
        set(i, CITY, price, he, en);
        GROUP[i] = group;
        MEMBERS[group][k] = i;
    }

    public static String name(int i) {
        return Txt.t(HE[i], EN[i]);
    }

    /** The full name, for places with room for it; name() is the short one that fits a tile. */
    public static String fullName(int i) {
        switch (i) {
            case 14: return Txt.t("מקסיקו סיטי", "Mexico City");
            case 15: return Txt.t("בואנוס איירס", "Buenos Aires");
            default: return name(i);
        }
    }

    public static boolean ownable(int i) {
        return TYPE[i] == CITY || TYPE[i] == AIRPORT || TYPE[i] == UTILITY;
    }

    /** Price of one building level. */
    public static int buildCost(int i) {
        return 50 * (1 + GROUP[i] / 2);
    }

    /** City rent before the full-group bonus. */
    public static int cityRent(int i, int level) {
        return PRICE[i] / 10 * MULT[level];
    }
}
