package com.tycoonadvisorai.app;

/** One decision of the current player. */
public final class Action {
    public static final int ROLL = 0, PAY_CUSTOMS = 1, USE_PASS = 2, BUY = 3, SKIP = 4, BUILD = 5,
            SELL = 6, MORTGAGE = 7, REDEEM = 8, END = 9;

    public final int type;
    public final int tile;

    public Action(int type) {
        this(type, -1);
    }

    public Action(int type, int tile) {
        this.type = type;
        this.tile = tile;
    }

    public String label() {
        String n = tile >= 0 ? " " + Board.name(tile) : "";
        switch (type) {
            case ROLL: return Txt.t("להטיל קוביות", "Roll the dice");
            case PAY_CUSTOMS: return Txt.t("לשלם $50 ולצאת מהמכס", "Pay $50 to leave customs");
            case USE_PASS: return Txt.t("להשתמש באישור מעבר", "Use a customs pass");
            case BUY: return Txt.t("לקנות את", "Buy") + n;
            case SKIP: return Txt.t("לוותר על", "Skip") + n;
            case BUILD: return Txt.t("לבנות ב:", "Build in") + n;
            case SELL: return Txt.t("למכור בניין ב:", "Sell a building in") + n;
            case MORTGAGE: return Txt.t("למשכן את", "Mortgage") + n;
            case REDEEM: return Txt.t("לפדות משכנתה על", "Redeem") + n;
            default: return Txt.t("לסיים את התור", "End the turn");
        }
    }
}
