package com.tycoonadvisorai.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = 0xFF10202A, PANEL = 0xFF1D333F, GOLD = 0xFFFFC94D,
            TEAL = 0xFF2F8F8B, GREY = 0xFF3A515E, WHITE = 0xFFFFFFFF, DARK = 0xFF10202A,
            SOFT = 0xFFA9BDC6, PAPER = 0xFFF4F1E8, INK = 0xFF17262E, INK_SOFT = 0xFF55636B, SITE = 0xFF2F6F73;
    private static final long AI_DELAY_MS = 650;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private Game game;
    private boolean inGame, resumed, thinking, endShown;
    private int ticket; // cancels results that belong to an older state
    private int opponents = 2, difficulty = 1, length = 0;
    private Dialog dialog;

    private BoardView board;
    private LinearLayout players, actions;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("tycoon", MODE_PRIVATE);
        Txt.hebrew = prefs.getBoolean("hebrew", true);
        opponents = prefs.getInt("opponents", 2);
        difficulty = prefs.getInt("difficulty", 1);
        length = prefs.getInt("length", 0);
        game = Game.load(prefs.getString("game", null));
        showMenu();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (inGame) refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        cancelWork();
        save();
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        worker.shutdownNow();
        super.onDestroy();
    }

    private void save() {
        boolean keep = game != null && game.phase != Game.PH_OVER && !game.out[0];
        prefs.edit().putBoolean("hebrew", Txt.hebrew).putInt("opponents", opponents)
                .putInt("difficulty", difficulty).putInt("length", length)
                .putString("game", keep ? game.save() : null).apply();
    }

    private void cancelWork() {
        ticket++;
        thinking = false;
        ui.removeCallbacksAndMessages(null);
    }

    // ---------- Menu ----------

    private void showMenu() {
        cancelWork();
        inGame = false;
        LinearLayout box = column();
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        TextView title = label("TycoonAdvisorAI", 32, GOLD);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);
        box.addView(label(Txt.t("משחק נדל\"ן בערי העולם, עם יועץ AI", "A world-cities property game with an AI advisor"), 16, WHITE));
        space(box, 24);
        if (game != null && game.phase != Game.PH_OVER && !game.out[0]) {
            box.addView(button(Txt.t("המשך משחק", "Continue"), GOLD, DARK, v -> showGame()));
        }
        box.addView(button(Txt.t("משחק חדש", "New game"), TEAL, WHITE, v -> newGame()));
        space(box, 16);
        choice(box, Txt.t("יריבי מחשב", "Computer opponents"), new String[]{"1", "2", "3"}, opponents - 1,
                i -> opponents = i + 1);
        choice(box, Txt.t("רמת קושי", "Difficulty"), new String[]{Txt.t("קל", "Easy"),
                Txt.t("בינוני", "Medium"), Txt.t("קשה", "Hard")}, difficulty, i -> difficulty = i);
        choice(box, Txt.t("אורך משחק", "Game length"), new String[]{Txt.t("30 סיבובים", "30 rounds"),
                Txt.t("עד פשיטת רגל", "Bankruptcy")}, length, i -> length = i);
        space(box, 16);
        box.addView(button(Txt.t("איך משחקים?", "How to play"), GREY, WHITE, v -> help()));
        box.addView(button(Txt.t("English", "עברית"), GREY, WHITE, v -> {
            Txt.hebrew = !Txt.hebrew;
            save();
            showMenu();
        }));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        show(scroll);
    }

    private interface Pick {
        void pick(int index);
    }

    private void choice(LinearLayout box, String title, String[] names, int selected, Pick pick) {
        box.addView(label(title, 15, 0xFFA9BDC6));
        LinearLayout row = row();
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            Button b = button(names[i], i == selected ? GOLD : PANEL, i == selected ? DARK : WHITE, v -> {
                pick.pick(k);
                save();
                showMenu();
            });
            row.addView(b, weight());
        }
        box.addView(row);
    }

    private void newGame() {
        if (game != null && game.phase != Game.PH_OVER && !game.out[0]) {
            open(new AlertDialog.Builder(this)
                    .setMessage(Txt.t("להתחיל משחק חדש? המשחק השמור יימחק.", "Start a new game? The saved game will be lost."))
                    .setPositiveButton(Txt.t("משחק חדש", "New game"), (d, w) -> startGame())
                    .setNegativeButton(Txt.t("ביטול", "Cancel"), null));
        } else {
            startGame();
        }
    }

    private void startGame() {
        game = new Game(opponents + 1, difficulty, System.nanoTime());
        game.maxRounds = length == 0 ? 30 : 200;
        save();
        showGame();
    }

    private void help() {
        open(new AlertDialog.Builder(this).setTitle(Txt.t("איך משחקים?", "How to play")).setMessage(Txt.t(
                "• מטילים קוביות, קונים ערים וגובים שכירות.\n"
                        + "• יש לכם 2 ערים באותו צבע? אפשר לבנות עד 2 בניינים בכל עיר.\n• יש לכם את כל 3 הערים באותו צבע? אפשר לבנות עד 4 בניינים בכל עיר, והשכירות בעיר בלי בניינים כפולה.\n"
                        + "• הקישו על משבצת כדי לראות פרטים, לבנות, למכור או למשכן.\n"
                        + "• דאבל נותן תור נוסף. דאבל שלישי ברצף שולח למכס.\n"
                        + "• כשחסר כסף לתשלום, נכסים ממושכנים או נמכרים אוטומטית.\n"
                        + "• במשחק של 30 סיבובים מנצח בעל השווי הגבוה ביותר.\n"
                        + "• היועץ מריץ מאות משחקים מדומים, ורובם על האפשרויות המובילות. האחוזים הם הערכה, לא הבטחה.\n\n"
                        + "הכסף במשחק הוא וירטואלי בלבד.",
                "• Roll, buy cities and collect rent.\n"
                        + "• Own 2 cities of the same color? You can build up to 2 buildings in each.\n• Own all 3 cities of the same color? You can build up to 4 buildings in each, and rent is doubled in a city with no buildings.\n"
                        + "• Tap a tile for details, or to build, sell or mortgage.\n"
                        + "• A double gives another turn. A third double in a row sends you to customs.\n"
                        + "• If you cannot pay, assets are mortgaged or sold automatically.\n"
                        + "• In a 30-round game the highest net worth wins.\n"
                        + "• The advisor plays hundreds of simulated games, most of them on the leading options. The percentages are estimates.\n\n"
                        + "All money in the game is virtual."))
                .setPositiveButton(Txt.t("הבנתי", "Got it"), null));
    }

    // ---------- Game screen ----------

    private void showGame() {
        cancelWork();
        inGame = true;
        endShown = false;
        LinearLayout box = column();
        box.setPadding(dp(6), dp(6), dp(6), dp(6));
        players = row();
        box.addView(players);
        board = new BoardView(this);
        board.setOnTile(this::tileDialog);
        board.setMover(lastMover());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        lp.setMargins(0, dp(6), 0, dp(4));
        box.addView(board, lp);
        actions = column();
        box.addView(actions);
        show(box);
        refresh();
    }

    /** The last player who rolled, worked out from a saved game; -1 before the first roll. */
    private int lastMover() {
        int p = game.cur;
        if (game.phase != Game.PH_ROLL || game.doubles > 0) return p;
        if (game.round == 1 && p == 0) return -1;
        do {
            p = (p + game.n - 1) % game.n;
        } while (game.out[p]);
        return p;
    }

    private boolean over() {
        return game.phase == Game.PH_OVER || game.out[0];
    }

    private boolean myTurn() {
        return !over() && game.cur == 0;
    }

    private void refresh() {
        board.setGame(game);
        players.removeAllViews();
        for (int p = 0; p < game.n; p++) {
            boolean now = p == game.cur && !over();
            TextView t = label((now ? "▶ " : "") + Game.playerName(p) + "\n"
                    + (game.out[p] ? Txt.t("פשט רגל", "Bankrupt") : "$" + game.cash[p]), 14, now ? DARK : WHITE);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(dp(4), dp(6), dp(4), dp(6));
            GradientDrawable g = shape(now ? BoardView.PLAYER[p] : PANEL);
            g.setStroke(dp(2), BoardView.PLAYER[p]);
            t.setBackground(g);
            players.addView(t, weight());
        }
        buttons();
        if (over()) {
            if (!endShown) endDialog();
        } else if (game.cur != 0 && resumed && !thinking) {
            computerTurn();
        }
    }

    private void buttons() {
        actions.removeAllViews();
        LinearLayout main = row(), extra = row();
        actions.addView(main);
        actions.addView(extra);
        if (over()) {
            main.addView(button(Txt.t("משחק חדש", "New game"), GOLD, DARK, v -> startGame()), weight());
        } else if (!myTurn()) {
            Button b = button(Game.playerName(game.cur) + Txt.t(" משחק...", " is playing..."), GREY, WHITE, null);
            b.setEnabled(false);
            main.addView(b, weight());
        } else if (game.phase == Game.PH_BUY) {
            int t = game.pos[0];
            main.addView(act(Txt.t("קנה ", "Buy ") + Board.name(t) + " $" + Board.PRICE[t], GOLD, DARK, Action.BUY), weight());
            main.addView(act(Txt.t("ותר", "Skip"), GREY, WHITE, Action.SKIP), weight());
        } else if (game.phase == Game.PH_ROLL) {
            main.addView(act(Txt.t("הטל קוביות", "Roll dice"), GOLD, DARK, Action.ROLL), weight());
            if (game.can(new Action(Action.PAY_CUSTOMS))) {
                main.addView(act(Txt.t("שלם $50", "Pay $50"), GREY, WHITE, Action.PAY_CUSTOMS), weight());
            }
            if (game.can(new Action(Action.USE_PASS))) {
                main.addView(act(Txt.t("אישור מעבר", "Use pass"), GREY, WHITE, Action.USE_PASS), weight());
            }
        } else {
            main.addView(act(Txt.t("סיים תור", "End turn"), GOLD, DARK, Action.END), weight());
        }
        Button advisor = button(thinking && myTurn() ? Txt.t("מחשב...", "Thinking...") : Txt.t("יועץ AI", "AI advisor"),
                TEAL, WHITE, v -> askAdvisor());
        advisor.setEnabled(myTurn() && !thinking);
        advisor.setAlpha(advisor.isEnabled() ? 1f : 0.5f);
        extra.addView(advisor, weight());
        Button manage = button(Txt.t("הנכסים שלי", "My assets"), PANEL, WHITE, v -> assets());
        extra.addView(manage, weight());
        extra.addView(button(Txt.t("תפריט", "Menu"), PANEL, WHITE, v -> {
            save();
            showMenu();
        }), weight());
    }

    private Button act(String text, int bg, int fg, int type) {
        return button(text, bg, fg, v -> play(new Action(type)));
    }

    private void play(Action a) {
        if (!myTurn()) return;
        cancelWork();
        applyAction(a);
        refresh();
        if (game.news != null && !over()) newsDialog();
    }

    /** Shows the event that the human just got on a News tile. */
    private void newsDialog() {
        open(new AlertDialog.Builder(this)
                .setTitle(Txt.t("חדשות", "News"))
                .setMessage(TextUtils.join("\n\n", game.news))
                .setPositiveButton(Txt.t("הבנתי", "Got it"), null));
    }

    private void applyAction(Action a) {
        if (a.type == Action.ROLL) board.setMover(game.cur);
        game.apply(a);
    }

    private void computerTurn() {
        thinking = true;
        final int my = ++ticket;
        final Game snapshot = game.copy(System.nanoTime());
        final long started = System.currentTimeMillis();
        worker.execute(() -> {
            final Action a = Ai.decide(snapshot);
            long wait = Math.max(0, AI_DELAY_MS - (System.currentTimeMillis() - started));
            ui.postDelayed(() -> {
                if (my != ticket || !resumed) return;
                thinking = false;
                applyAction(a);
                refresh();
            }, wait);
        });
    }

    // ---------- Advisor ----------

    private void askAdvisor() {
        if (!myTurn() || thinking) return;
        thinking = true;
        final int my = ++ticket;
        final Game snapshot = game.copy(System.nanoTime());
        buttons();
        worker.execute(() -> {
            final List<Ai.Advice> list = Ai.advise(snapshot, 400);
            ui.post(() -> {
                if (my != ticket || !resumed) return;
                thinking = false;
                buttons();
                if (!list.isEmpty()) adviceDialog(list);
            });
        });
    }

    private void adviceDialog(List<Ai.Advice> list) {
        final Ai.Advice best = list.get(0);
        StringBuilder s = new StringBuilder(reason(best.action)).append("\n\n")
                .append(Txt.t("סיכוי ניצחון משוער:", "Estimated chance to win:")).append('\n');
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            Ai.Advice a = list.get(i);
            s.append(i == 0 ? "★ " : "• ").append(a.action.label()).append(" – ")
                    .append(String.format(Locale.US, "%.0f%%", a.chance * 100)).append('\n');
        }
        if (list.size() > 1 && best.chance - list.get(1).chance < 0.03) {
            s.append('\n').append(Txt.t("ההפרש קטן, ושתי האפשרויות הראשונות כמעט שקולות.",
                    "The gap is small: the top two options are nearly equal."));
        }
        open(new AlertDialog.Builder(this)
                .setTitle(Txt.t("ההמלצה: ", "Advice: ") + best.action.label())
                .setMessage(s.toString())
                .setPositiveButton(Txt.t("בצע", "Do it"), (d, w) -> play(best.action))
                .setNegativeButton(Txt.t("סגור", "Close"), null));
    }

    private String reason(Action a) {
        int t = a.tile, cash = game.cash[0];
        switch (a.type) {
            case Action.BUY: {
                String s = Txt.t("אחרי הקנייה יישארו לך $", "After buying you keep $") + (cash - Board.PRICE[t]) + ".";
                if (Board.TYPE[t] == Board.CITY) {
                    int c = game.groupCount(0, t) + 1;
                    s += " " + Txt.t("יהיו לך " + c + " מתוך 3 ערים בקבוצה.", "You will own " + c + " of 3 cities in the group.");
                }
                return s;
            }
            case Action.SKIP:
                return Txt.t("הקנייה תשאיר לך $" + (cash - Board.PRICE[t]) + ". לפי הסימולציות, עדיף לוותר.",
                        "Buying would leave you $" + (cash - Board.PRICE[t]) + ". In the simulations, skipping did better.");
            case Action.BUILD: {
                Game after = game.copy(0);
                after.apply(a);
                return Txt.t("השכירות תעלה מ-$" + game.rent(t, 7) + " ל-$" + after.rent(t, 7),
                        "Rent rises from $" + game.rent(t, 7) + " to $" + after.rent(t, 7))
                        + Txt.t(", בעלות של $", ", for $") + Board.buildCost(t) + ".";
            }
            case Action.REDEEM:
                return Txt.t("הנכס יחזור להניב שכירות. עלות: $", "The property earns rent again. Cost: $") + game.redeemCost(t) + ".";
            case Action.MORTGAGE:
                return Txt.t("תקבל $" + Board.PRICE[t] / 2 + ", שיעזרו לממן בנייה משתלמת יותר. הנכס לא יניב שכירות עד הפדיון.",
                        "You get $" + Board.PRICE[t] / 2 + " toward a better build. The property earns no rent until redeemed.");
            case Action.PAY_CUSTOMS:
            case Action.USE_PASS:
                return Txt.t("כדאי לחזור ללוח ולהמשיך לקנות.", "Getting back on the board is worth it.");
            case Action.ROLL:
                return game.detained[0] > 0
                        ? Txt.t("אין צורך לשלם כדי לצאת עכשיו.", "There is no need to pay to leave now.")
                        : Txt.t("אין כרגע פעולה טובה יותר לפני ההטלה.", "No better move is available before rolling.");
            default:
                return Txt.t("עדיף לשמור מזומן ולסיים את התור.", "Keep your cash and end the turn.");
        }
    }

    // ---------- Properties ----------

    /** The assets page: one card per property, grouped by color. */
    private void assets() {
        int worth = game.netWorth(0);
        LinearLayout box = column();
        LinearLayout top = row(), left = column(), right = column();
        left.addView(text(Txt.t("הנכסים שלי", "My assets"), 26, GOLD, true));
        left.addView(text(Txt.t("במזומן $", "Cash $") + game.cash[0]
                + Txt.t(" · בנכסים $", " · Assets $") + (worth - game.cash[0]), 14, SOFT, false));
        right.addView(text(Txt.t("השווי שלך", "Net worth"), 14, SOFT, false));
        right.addView(text("$" + worth, 28, WHITE, true));
        top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(right);
        box.addView(top);

        boolean any = false;
        for (int g = 0; g < Board.MEMBERS.length; g++) {
            int[] m = Board.MEMBERS[g];
            int n = game.groupCount(0, m[0]);
            if (n == 0) continue;
            any = true;
            section(box, BoardView.GROUP[g], Txt.t("יש לך ", "You own ") + n + Txt.t(" מתוך 3 ערים", " of 3 cities"), buildNote(m, n), m);
        }
        int[] sites = new int[game.typeCount(0, Board.AIRPORT) + game.typeCount(0, Board.UTILITY)];
        int k = 0;
        for (int i = 0; i < Board.SIZE; i++) if (game.owner[i] == 0 && Board.TYPE[i] != Board.CITY) sites[k++] = i;
        if (k > 0) section(box, SITE, Txt.t("תעופה וחברות", "Airports and companies"), "", sites);
        if (!any && k == 0) {
            space(box, 18);
            box.addView(text(Txt.t("עדיין אין לך נכסים.", "You own nothing yet."), 16, SOFT, false));
        }
        LinearLayout end = column();
        end.addView(button(Txt.t("סגור", "Close"), GREY, WHITE, v -> dialog.dismiss()));
        sheet(box, end, null);
    }

    private String buildNote(int[] tiles, int owned) {
        if (owned < 2) return Txt.t("בונים רק מ-2 ערים", "Own 2 to build");
        for (int t : tiles) {
            if (game.owner[t] == 0 && game.mortgaged[t]) return Txt.t("לפני בנייה צריך לפדות", "Redeem before building");
        }
        int max = game.maxLevel(0, tiles[0]);
        return Txt.t("אפשר עד " + max + " בניינים בעיר", "Up to " + max + " buildings per city");
    }

    private void section(LinearLayout box, int color, String title, String note, int[] tiles) {
        space(box, 18);
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        GradientDrawable g = shape(color);
        g.setCornerRadius(dp(3));
        dot.setBackground(g);
        head.addView(dot, new LinearLayout.LayoutParams(dp(12), dp(12)));
        TextView name = text(title, 14, WHITE, true), more = text(note, 14, SOFT, false);
        name.setPaddingRelative(dp(8), 0, dp(8), 0);
        head.addView(name);
        head.addView(more);
        box.addView(head);
        space(box, 4);
        for (int i = 0; i < tiles.length; i += 3) {
            LinearLayout line = row();
            for (int k = i; k < i + 3; k++) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                p.setMargins(dp(4), dp(4), dp(4), dp(4));
                line.addView(k < tiles.length ? smallCard(tiles[k]) : new View(this), p);
            }
            box.addView(line);
        }
    }

    private View smallCard(final int t) {
        int o = game.owner[t], type = Board.TYPE[t];
        boolean mine = o == 0, mort = game.mortgaged[t], city = type == Board.CITY;
        int ink = !mine ? SOFT : mort ? WHITE : INK, soft = !mine ? SOFT : mort ? WHITE : INK_SOFT;
        String head, value, state;
        if (!mine) {
            head = Txt.t("מחיר", "Price");
            value = "$" + Board.PRICE[t];
            state = o < 0 ? Txt.t("אין בעלים", "No owner") : Txt.t("של ", "") + Game.playerName(o);
        } else if (mort) {
            head = Txt.t("פדיון", "Redeem for");
            value = "$" + game.redeemCost(t);
            state = Txt.t("ממושכן", "Mortgaged");
        } else {
            head = type == Board.UTILITY ? Txt.t("סכום הקוביות", "Dice total") : Txt.t("משלמים לך", "Pays you");
            value = rentText(t);
            state = city ? buildings(game.level[t])
                    : (type == Board.AIRPORT ? Txt.t("שדות: ", "Airports: ") : Txt.t("חברות: ", "You own ")) + game.typeCount(0, type) + Txt.t(" מתוך ", " of ") + (type == Board.AIRPORT ? 4 : 2);
        }
        LinearLayout card = column(), body = column(), foot = row();
        GradientDrawable bg = shape(!mine ? 0 : mort ? 0xFF59636B : PAPER);
        if (!mine) bg.setStroke(dp(1), 0xFF4D6673, dp(4), dp(3));
        card.setBackground(bg);
        card.setClipToOutline(mine);
        card.setMinimumHeight(dp(146));
        body.setPadding(dp(10), dp(8), dp(10), 0);
        // A long name shrinks to fit the narrow card instead of being cut.
        TextView name = text(Board.fullName(t), 15, ink, true);
        name.setMaxLines(1);
        name.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        int nameHeight = name.getLineHeight() + dp(4);
        name.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_SP);
        body.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, nameHeight));
        body.addView(line(text(head, 12, soft, false)));
        body.addView(line(text(value, 21, ink, true)));
        body.addView(line(text(state, 12, soft, false)));
        foot.setGravity(Gravity.BOTTOM | Gravity.END);
        if (mine && city && !mort) {
            foot.addView(new Skyline(this, game.level[t], tileColor(t)), new LinearLayout.LayoutParams(dp(45), dp(32)));
        }
        body.addView(foot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        card.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (mine) card.addView(band(t), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(9)));
        card.setContentDescription(Board.fullName(t) + ", " + head + " " + value + ", " + state);
        card.setOnClickListener(v -> propertyCard(t, true));
        return card;
    }

    private void tileDialog(int t) {
        if (Board.ownable(t)) {
            propertyCard(t, false);
        } else {
            open(new AlertDialog.Builder(this).setTitle(Board.name(t)).setMessage(tileHelp(t))
                    .setNegativeButton(Txt.t("סגור", "Close"), null));
        }
    }

    /** fromAssets: the card was opened from the assets page, so it returns there. */
    private void propertyCard(final int t, final boolean fromAssets) {
        int o = game.owner[t], type = Board.TYPE[t];
        boolean mort = game.mortgaged[t], city = type == Board.CITY;
        int count = o < 0 ? 0 : city ? game.groupCount(o, t) : game.typeCount(o, type);

        LinearLayout box = column(), card = column(), top = row(), left = column(), right = column();
        GradientDrawable bg = shape(PAPER);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        card.setClipToOutline(true);
        top.setPadding(dp(20), dp(16), dp(20), 0);
        left.addView(text(Board.fullName(t), 32, INK, true));
        top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (o >= 0) {
            right.addView(text(!mort && type == Board.UTILITY
                    ? Txt.t("סכום הקוביות", "Dice total") : Txt.t("התשלום עכשיו", "Payment now"), 14, INK_SOFT, false));
            right.addView(text(rentText(t), 32, INK, true));
            top.addView(right);
        }
        card.addView(top);
        TextView status = text(ownerText(t), 16, INK, false);
        status.setPadding(dp(20), dp(4), dp(20), dp(12));
        card.addView(status);
        if (city) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(150), dp(70));
            p.gravity = Gravity.CENTER_HORIZONTAL;
            p.topMargin = dp(8);
            card.addView(new Skyline(this, game.level[t], tileColor(t)), p);
        }
        card.addView(band(t), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16)));
        if (city) {
            TextView built = text(Txt.t("בניינים בעיר הזאת: ", "Buildings in this city: ") + game.level[t]
                    + Txt.t(" מתוך ", " of ") + Board.MAX_LEVEL, 14, INK_SOFT, false);
            built.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            built.setPadding(dp(20), dp(8), dp(20), 0);
            card.addView(built);
        }
        LinearLayout rows = column();
        rows.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView title = text(city ? Txt.t("כמה משלם מי שנוחת כאן:", "What a visitor pays the owner:")
                : type == Board.AIRPORT ? Txt.t("התשלום תלוי בכמה שדות תעופה יש לבעלים:", "The payment depends on how many airports the owner has:")
                : Txt.t("התשלום תלוי בקוביות ובמספר החברות של הבעלים:", "The payment depends on the dice and on how many companies the owner has:"),
                15, INK, true);
        title.setPadding(dp(10), 0, dp(10), dp(4));
        rows.addView(title);
        if (city) {
            for (int l = 0; l <= Board.MAX_LEVEL; l++) {
                boolean full = l == 0 && count == 3;
                rentRow(rows, full ? Txt.t("אין בניינים, כל הקבוצה (כפול)", "No buildings, whole group (double)")
                                : buildings(l), "$" + Board.cityRent(t, l) * (full ? 2 : 1),
                        o >= 0 && !mort && l == game.level[t]);
            }
        } else if (type == Board.AIRPORT) {
            for (int k = 1; k <= 4; k++) {
                rentRow(rows, k == 1 ? Txt.t("שדה תעופה אחד", "1 airport") : k + Txt.t(" שדות תעופה", " airports"),
                        "$" + (25 << (k - 1)), !mort && k == count);
            }
        } else {
            rentRow(rows, Txt.t("חברה אחת", "1 company"), Txt.t("סכום הקוביות ×", "Dice total ×") + 4, !mort && count == 1);
            rentRow(rows, Txt.t("שתי החברות", "Both companies"), Txt.t("סכום הקוביות ×", "Dice total ×") + 10, !mort && count == 2);
            TextView example = text(Txt.t("לדוגמה, אם יצא 7: $28 עם חברה אחת, $70 עם שתיהן.",
                    "For example, a roll of 7: $28 with one company, $70 with both."), 14, INK_SOFT, false);
            example.setPadding(dp(10), dp(4), dp(10), 0);
            rows.addView(example);
        }
        card.addView(rows);
        box.addView(card);
        if (city) {
            int[] m = Board.MEMBERS[Board.GROUP[t]];
            space(box, 12);
            box.addView(text(Txt.t("ערי הקבוצה: ", "Cities in the group: ") + Board.fullName(m[0]) + ", " + Board.fullName(m[1]) + ", "
                    + Board.fullName(m[2]) + Txt.t("\nערים בבעלותך: ", "\nCities you own: ") + game.groupCount(0, t) + Txt.t(" מתוך 3", " of 3"),
                    15, WHITE, false));
            space(box, 8);
            box.addView(text(Txt.t("איך בונים: $" + Board.buildCost(t) + " לכל בניין\n"
                            + "• עיר אחת מהקבוצה: עדיין אי אפשר\n• 2 ערים: עד 2 בניינים בכל עיר\n• כל ה-3: עד 4 בניינים בכל עיר\n"
                            + "בונים באופן שווה: בניין שני רק אחרי שיש אחד בכל עיר שלך בקבוצה.",
                    "How to build: $" + Board.buildCost(t) + " per building\n"
                            + "• 1 city of the group: not yet\n• 2 cities: up to 2 buildings in each\n• All 3: up to 4 buildings in each\n"
                            + "Build evenly: a second building only after each of your cities in the group has one."),
                    15, SOFT, false));
        }
        if (mort && o == 0) {
            space(box, 12);
            box.addView(text(Txt.t("ממושכן: קיבלת על הנכס כסף מהבנק. כדי ששוב ישלמו לך כאן, צריך לפדות אותו ב-$",
                    "Mortgaged: the bank gave you money for it. To get paid here again, redeem it for $") + game.redeemCost(t) + ".",
                    15, SOFT, false));
        }

        LinearLayout end = column();
        manage(end, Action.BUILD, t, fromAssets, GOLD, DARK, Txt.t("בנה עוד בניין ב-$", "Add a building for $")
                + (city ? Board.buildCost(t) : 0));
        manage(end, Action.REDEEM, t, fromAssets, GOLD, DARK, Txt.t("פדה ב-$", "Redeem for $") + game.redeemCost(t));
        manage(end, Action.SELL, t, fromAssets, PANEL, WHITE, Txt.t("מכור בניין וקבל $", "Sell a building and get $")
                + (city ? Board.buildCost(t) / 2 : 0));
        manage(end, Action.MORTGAGE, t, fromAssets, PANEL, WHITE, Txt.t("משכן וקבל $", "Mortgage and get $") + Board.PRICE[t] / 2);
        end.addView(fromAssets ? button(Txt.t("חזרה לנכסים שלי", "Back to my assets"), GREY, WHITE, v -> assets())
                : button(Txt.t("סגור", "Close"), GREY, WHITE, v -> dialog.dismiss()));
        sheet(box, end, fromAssets ? this::assets : null);
    }

    /** Adds the button only when the action is allowed now. */
    private void manage(LinearLayout end, int type, final int t, final boolean fromAssets, int bg, int fg, String name) {
        final Action a = new Action(type, t);
        if (!myTurn() || !game.can(a)) return;
        end.addView(button(name, bg, fg, v -> {
            dialog.dismiss();
            play(a);
            if (fromAssets && myTurn()) propertyCard(t, true);
        }));
    }

    private static String buildings(int n) {
        return n == 0 ? Txt.t("אין בניינים", "No buildings") : n == 1 ? Txt.t("בניין אחד", "1 building")
                : n + Txt.t(" בניינים", " buildings");
    }

    /** Who owns the property and what happens to a player who lands on it. */
    private String ownerText(int t) {
        int o = game.owner[t];
        if (o < 0) {
            return Txt.t("אין בעלים. מי שנוחת כאן יכול לקנות ב-$", "No owner. Whoever lands here can buy it for $")
                    + Board.PRICE[t] + ".";
        }
        String who = Game.playerName(o);
        if (game.mortgaged[t]) {
            return o == 0 ? Txt.t("שלך, אבל ממושכן. כרגע לא משלמים לך כאן.", "Yours, but mortgaged. Nobody pays you here now.")
                    : Txt.t("של " + who + ", אבל ממושכן. כרגע לא משלמים כאן.", "Owned by " + who + ", but mortgaged. Nobody pays here now.");
        }
        return o == 0 ? Txt.t("שלך. מי שנוחת כאן משלם לך.", "Yours. Whoever lands here pays you.")
                : Txt.t("של " + who + ". אם תנחת כאן, תשלם לו.", "Owned by " + who + ". If you land here, you pay.");
    }

    @SuppressWarnings("RtlHardcoded")
    private void rentRow(LinearLayout rows, String name, String value, boolean now) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(40));
        r.setPadding(dp(10), 0, dp(10), 0);
        if (now) r.setBackground(shape(GOLD));
        r.addView(text(now ? Txt.t("עכשיו: ", "Now: ") + name : name, 16, INK, now), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView amount = text(value, 16, INK, now);
        amount.setMinEms(3);
        amount.setGravity(Gravity.RIGHT); // digits line up in Hebrew too
        r.addView(amount);
        rows.addView(r);
    }

    private String rentText(int t) {
        if (Board.TYPE[t] == Board.UTILITY && !game.mortgaged[t]) {
            return "×" + (game.typeCount(game.owner[t], Board.UTILITY) == 2 ? 10 : 4);
        }
        return "$" + game.rent(t, 7);
    }

    private static int tileColor(int t) {
        return Board.TYPE[t] == Board.CITY ? BoardView.GROUP[Board.GROUP[t]] : SITE;
    }

    private View band(int t) {
        View v = new View(this);
        v.setBackgroundColor(tileColor(t));
        return v;
    }

    /** Four buildings; the solid ones show the level. */
    private static final class Skyline extends View {
        private static final float[] HEIGHTS = {0.44f, 0.75f, 0.59f, 1f};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int level, color;

        Skyline(Context c, int level, int color) {
            super(c);
            this.level = level;
            this.color = color;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth() / 4.9f, h = getHeight(), line = Math.max(1, w * 0.05f), r = w * 0.12f;
            for (int i = 0; i < 4; i++) {
                float x = i * w * 1.3f, top = h * (1 - HEIGHTS[i]);
                boolean on = i < level;
                float in = on ? 0 : line / 2;
                path.reset();
                path.moveTo(x + in, h);
                path.lineTo(x + in, top + r);
                path.quadTo(x + in, top + in, x + r, top + in);
                path.lineTo(x + w - r, top + in);
                path.quadTo(x + w - in, top + in, x + w - in, top + r);
                path.lineTo(x + w - in, h);
                paint.setColor(on ? color : 0xFF9A9789);
                paint.setStyle(on ? Paint.Style.FILL : Paint.Style.STROKE);
                paint.setStrokeWidth(line);
                paint.setPathEffect(on ? null : new DashPathEffect(new float[]{line * 3, line * 2}, 0));
                c.drawPath(path, paint);
            }
        }
    }

    private static String tileHelp(int t) {
        switch (Board.TYPE[t]) {
            case Board.START: return Txt.t("מי שעובר כאן או נוחת כאן מקבל $200 מהבנק.", "Whoever passes or lands here gets $200 from the bank.");
            case Board.NEWS: return Txt.t("הפתעה! מי שנוחת כאן מקבל אירוע אקראי: כסף, תשלום או מעבר למשבצת אחרת.", "A surprise! Whoever lands here gets a random event: money, a payment or a move to another tile.");
            case Board.TAX: return Txt.t("מי שנוחת כאן משלם לבנק $", "Whoever lands here pays the bank $") + Board.PRICE[t] + ".";
            case Board.CUSTOMS: return Txt.t("מי שנוחת כאן בהטלה רגילה ממשיך כרגיל. לא קורה כלום.\n\nמי שנשלח לכאן (למשל מהמשבצת ״עיכוב״) נעצר, ויוצא באחת מהדרכים:\n• דאבל בקוביות\n• תשלום של $50\n• אישור מעבר שקיבל ב״חדשות״\n\nאחרי 3 הטלות בלי דאבל משלמים $50 ויוצאים.",
                    "Landing here on a normal roll does nothing.\n\nA player who is sent here (for example from “Detained”) is held, and leaves in one of these ways:\n• rolling a double\n• paying $50\n• using a pass from “News”\n\nAfter 3 rolls without a double, the player pays $50 and leaves.");
            case Board.FESTIVAL: return Txt.t("משבצת מנוחה. לא משלמים ולא מקבלים כלום.", "A rest tile. You pay nothing and get nothing.");
            default: return Txt.t("מי שנוחת כאן עובר מיד למכס ונעצר שם, בלי לקבל $200.", "Whoever lands here goes straight to customs and is held there, without getting $200.");
        }
    }

    private void endDialog() {
        endShown = true;
        cancelWork();
        save();
        StringBuilder s = new StringBuilder();
        for (int p = 0; p < game.n; p++) {
            s.append(Game.playerName(p)).append(": ").append(game.out[p] ? Txt.t("פשט רגל", "bankrupt")
                    : "$" + game.netWorth(p)).append('\n');
        }
        boolean won = game.winner == 0;
        open(new AlertDialog.Builder(this)
                .setTitle(won ? Txt.t("ניצחת!", "You won!") : Txt.t("הפסדת הפעם", "You lost this time"))
                .setMessage(s.toString())
                .setPositiveButton(Txt.t("משחק חדש", "New game"), (d, w) -> startGame())
                .setNegativeButton(Txt.t("סגור", "Close"), null));
    }

    // ---------- View helpers ----------

    private void open(AlertDialog.Builder b) {
        if (isFinishing()) return;
        if (dialog != null) dialog.dismiss();
        dialog = b.create();
        dialog.show();
    }

    /** Full-screen page above the game. back runs on the system back button; null just closes. */
    private void sheet(View content, View buttons, Runnable back) {
        if (isFinishing()) return;
        if (dialog != null) dialog.dismiss();
        ScrollView scroll = new ScrollView(this);
        // A fade at the edge shows that there is more to scroll to.
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(dp(40));
        LinearLayout inner = column();
        inner.setPadding(0, dp(12), 0, dp(12));
        inner.addView(content);
        scroll.addView(inner);
        LinearLayout box = column();
        box.setPadding(dp(12), 0, dp(12), dp(8));
        box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        box.addView(buttons);
        dialog = new Dialog(this, R.style.AppTheme);
        View root = frame(box);
        dialog.setContentView(root);
        if (back != null) dialog.setOnCancelListener(d -> back.run());
        dialog.show();
        root.requestApplyInsets();
    }

    private void show(View v) {
        View root = frame(v);
        setContentView(root);
        root.requestApplyInsets();
    }

    @SuppressWarnings("deprecation")
    private View frame(View v) {
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        root.setLayoutDirection(Txt.hebrew ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // Keeps the content clear of the status and navigation bars on Android 15 and later.
        root.setOnApplyWindowInsetsListener((view, in) -> {
            view.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });
        return root;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        return p;
    }

    private void space(LinearLayout box, int height) {
        box.addView(new View(this), new LinearLayout.LayoutParams(1, dp(height)));
    }

    private TextView label(String text, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    /** Start-aligned text without padding, for the property cards. */
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView line(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private GradientDrawable shape(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(10));
        return g;
    }

    private Button button(String text, int bg, int fg, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(fg);
        b.setBackground(shape(bg));
        b.setMinHeight(dp(48));
        b.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        b.setLayoutParams(p);
        b.setOnClickListener(click);
        return b;
    }
}
