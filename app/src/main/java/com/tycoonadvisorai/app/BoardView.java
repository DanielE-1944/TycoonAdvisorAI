package com.tycoonadvisorai.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;

/** Draws the 8 x 14 rectangular board, the pawns, the dice and the recent events. */
public final class BoardView extends View {
    public interface OnTile {
        void onTile(int tile);
    }

    public static final int[] PLAYER = {0xFFFFC94D, 0xFF4DD0E1, 0xFFFF7A90, 0xFFB79CFF};
    private static final int[] GROUP = {0xFF9C6B4E, 0xFF56B6E9, 0xFFD673B9, 0xFFF08A3C,
            0xFFE0504F, 0xFFE9C63A, 0xFF44AF69, 0xFF5B6EE1};
    private static final int COLS = 8, ROWS = 14;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Game game;
    private OnTile listener;
    private int touched = -1;
    private int mover = -1; // the player whose tile is enlarged, -1 before the first roll
    private static final float CARD_W = 4.4f, CARD_H = 4f; // in tiles

    public BoardView(Context c) {
        super(c);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    public void setGame(Game g) {
        game = g;
        invalidate();
    }

    /** Enlarges the tile this player stands on in the middle of the board. */
    public void setMover(int p) {
        mover = p;
        invalidate();
    }

    private boolean hasCard() {
        return mover >= 0 && mover < game.n && !game.out[mover];
    }

    private float cardTop() {
        return getHeight() / (float) ROWS * 3.35f + getWidth() / (float) COLS * 0.95f;
    }

    public void setOnTile(OnTile l) {
        listener = l;
    }

    private static int col(int i) {
        return i <= 7 ? i : i <= 20 ? 7 : i <= 27 ? 27 - i : 0;
    }

    private static int row(int i) {
        return i <= 7 ? 0 : i <= 20 ? i - 7 : i <= 27 ? 13 : 40 - i;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (game == null) return;
        float w = getWidth() / (float) COLS, h = getHeight() / (float) ROWS;
        for (int i = 0; i < Board.SIZE; i++) tile(c, i, col(i) * w, row(i) * h, w, h);
        if (hasCard()) {
            int t = game.pos[mover];
            frame(c, col(t) * w, row(t) * h, w, h, w * 0.07f);
        }
        for (int p = game.n - 1; p >= 0; p--) if (!game.out[p]) pawn(c, p, w, h);
        center(c, w, h);
    }

    private void tile(Canvas c, int i, float x, float y, float w, float h) {
        float g = w * 0.03f, r = w * 0.1f;
        int type = Board.TYPE[i];
        boolean corner = type == Board.START || type == Board.CUSTOMS || type == Board.FESTIVAL
                || type == Board.GO_CUSTOMS;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(corner ? 0xFF2F6F73 : game.mortgaged[i] ? 0xFF59636B : 0xFFF4F1E8);
        c.drawRoundRect(x + g, y + g, x + w - g, y + h - g, r, r, paint);
        int ink = corner || game.mortgaged[i] ? 0xFFFFFFFF : 0xFF17262E;
        if (type == Board.CITY) {
            paint.setColor(GROUP[Board.GROUP[i]]);
            c.drawRoundRect(x + g, y + g, x + w - g, y + h * 0.24f, r, r, paint);
            paint.setColor(0xFFFFFFFF);
            int lv = game.level[i];
            for (int k = 0; k < lv; k++) {
                float bw = w * 0.13f, bx = x + w / 2 + (k - lv / 2f) * bw * 1.35f + bw * 0.17f;
                c.drawRect(bx, y + h * 0.08f, bx + bw, y + h * 0.21f, paint);
            }
        }
        text(c, Board.name(i), x + w / 2, y + h * 0.48f, Math.min(h * 0.24f, w * 0.25f), w * 0.9f, ink);
        String sub = "";
        if (Board.ownable(i)) {
            sub = "$" + (game.owner[i] < 0 || type == Board.UTILITY ? Board.PRICE[i] : game.rent(i, 7));
        } else if (type == Board.TAX) {
            sub = "$" + Board.PRICE[i];
        } else if (type == Board.START) {
            sub = "+$200";
        } else if (type == Board.NEWS) {
            sub = "?";
        }
        text(c, sub, x + w / 2, y + h * 0.72f, h * 0.2f, w * 0.9f, ink);
        if (game.owner[i] >= 0) {
            paint.setColor(0xFF17262E);
            c.drawRect(x + w * 0.1f, y + h * 0.80f, x + w * 0.9f, y + h * 0.94f, paint);
            paint.setColor(PLAYER[game.owner[i]]);
            c.drawRect(x + w * 0.12f, y + h * 0.82f, x + w * 0.88f, y + h * 0.92f, paint);
        }
    }

    private void frame(Canvas c, float x, float y, float w, float h, float stroke) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(PLAYER[mover]);
        float r = Math.min(w, h) * 0.1f;
        c.drawRoundRect(x + stroke / 2, y + stroke / 2, x + w - stroke / 2, y + h - stroke / 2, r, r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void pawn(Canvas c, int p, float w, float h) {
        int t = game.pos[p];
        float r = Math.min(w, h) * 0.17f;
        float x = col(t) * w + w * (p % 2 == 0 ? 0.27f : 0.73f);
        float y = row(t) * h + h * (p < 2 ? 0.15f : 0.85f);
        paint.setColor(0xFF10202A);
        c.drawCircle(x, y, r * 1.25f, paint);
        paint.setColor(PLAYER[p]);
        c.drawCircle(x, y, r, paint);
        text(c, p == 0 ? "★" : String.valueOf(p), x, y + r * 0.5f, r * 1.4f, r * 2, 0xFF10202A);
    }

    private void center(Canvas c, float w, float h) {
        float cx = getWidth() / 2f, size = w * 0.95f, y = h * 2.6f;
        text(c, "TycoonAdvisorAI", cx, h * 1.75f, h * 0.42f, w * 5.4f, 0xFFFFC94D);
        text(c, Txt.t("סיבוב ", "Round ") + game.round + " / " + game.maxRounds,
                cx, h * 2.25f, h * 0.28f, w * 5.4f, 0xFFA9BDC6);
        die(c, cx - size * 1.1f, y, size, game.d1);
        die(c, cx + size * 0.1f, y, size, game.d2);
        float top = y + size + h * 0.7f;
        if (hasCard()) {
            float cw = w * CARD_W, ch = h * CARD_H, x = cx - cw / 2, cardY = cardTop();
            text(c, Game.playerName(mover) + " ▼", cx, cardY - h * 0.15f, h * 0.36f, cw, PLAYER[mover]);
            tile(c, game.pos[mover], x, cardY, cw, ch);
            frame(c, x, cardY, cw, ch, w * 0.09f);
            top = cardY + ch + h * 0.55f;
        }
        List<String> log = game.log;
        if (log == null) return;
        float line = h * 0.52f;
        int max = Math.max(1, (int) ((h * 12.7f - top) / line) + 1);
        int from = Math.max(0, log.size() - max);
        for (int i = from; i < log.size(); i++) {
            boolean last = i == log.size() - 1;
            text(c, log.get(i), cx, top + (i - from) * line, h * 0.29f, w * 5.75f,
                    last ? 0xFFFFFFFF : 0xFFA9BDC6);
        }
    }

    private void die(Canvas c, float x, float y, float s, int v) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        c.drawRoundRect(x, y, x + s, y + s, s * 0.18f, s * 0.18f, paint);
        paint.setColor(0xFF17262E);
        float a = s * 0.25f, r = s * 0.085f;
        if (v % 2 == 1) c.drawCircle(x + s / 2, y + s / 2, r, paint);
        if (v > 1) {
            c.drawCircle(x + a, y + a, r, paint);
            c.drawCircle(x + s - a, y + s - a, r, paint);
        }
        if (v > 3) {
            c.drawCircle(x + s - a, y + a, r, paint);
            c.drawCircle(x + a, y + s - a, r, paint);
        }
        if (v == 6) {
            c.drawCircle(x + a, y + s / 2, r, paint);
            c.drawCircle(x + s - a, y + s / 2, r, paint);
        }
    }

    /** Centered text that shrinks to fit the given width. */
    private void text(Canvas c, String s, float x, float base, float size, float maxWidth, int color) {
        if (s.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        float m = paint.measureText(s);
        if (m > maxWidth) paint.setTextSize(size * maxWidth / m);
        c.drawText(s, x, base, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (game == null || getWidth() == 0 || getHeight() == 0) return false;
        int cx = (int) (e.getX() * COLS / getWidth()), cy = (int) (e.getY() * ROWS / getHeight());
        int hit = -1;
        for (int i = 0; i < Board.SIZE; i++) if (col(i) == cx && row(i) == cy) hit = i;
        float half = getWidth() / (float) COLS * CARD_W / 2, below = e.getY() - cardTop();
        if (hasCard() && Math.abs(e.getX() - getWidth() / 2f) <= half
                && below >= 0 && below <= getHeight() / (float) ROWS * CARD_H) hit = game.pos[mover];
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            touched = hit;
            return hit >= 0;
        }
        if (e.getAction() == MotionEvent.ACTION_UP && hit >= 0 && hit == touched) {
            performClick();
            if (listener != null) listener.onTile(hit);
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
