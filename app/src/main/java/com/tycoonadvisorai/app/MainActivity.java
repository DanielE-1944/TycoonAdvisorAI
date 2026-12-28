package com.tycoonadvisorai.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = 0xFF10202A, PANEL = 0xFF1D333F, GOLD = 0xFFFFC94D,
            TEAL = 0xFF2F8F8B, GREY = 0xFF3A515E, WHITE = 0xFFFFFFFF, DARK = 0xFF10202A;
    private static final long AI_DELAY_MS = 650;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private Game game;
    private boolean inGame, resumed, thinking, endShown;
    private int ticket; // cancels results that belong to an older state
    private int opponents = 2, difficulty = 1, length = 0;
    private AlertDialog dialog;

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
                        + "• שתי ערים באותו צבע מאפשרות בנייה עד רמה 2. שלוש ערים מכפילות שכירות בסיסית ומאפשרות רמה 4.\n"
                        + "• הקישו על משבצת כדי לראות פרטים, לבנות, למכור או למשכן.\n"
                        + "• דאבל נותן תור נוסף. דאבל שלישי ברצף שולח למכס.\n"
                        + "• כשחסר כסף לתשלום, נכסים ממושכנים או נמכרים אוטומטית.\n"
                        + "• במשחק של 30 סיבובים מנצח בעל השווי הגבוה ביותר.\n"
                        + "• היועץ מריץ מאות משחקים מדומים, ורובם על האפשרויות המובילות. האחוזים הם הערכה, לא הבטחה.\n\n"
                        + "הכסף במשחק הוא וירטואלי בלבד.",
                "• Roll, buy cities and collect rent.\n"
                        + "• Two cities of a color allow building to level 2. All three double the base rent and allow level 4.\n"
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        lp.setMargins(0, dp(6), 0, dp(4));
        box.addView(board, lp);
        actions = column();
        box.addView(actions);
        show(box);
        refresh();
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

    private void assets() {
        final List<Integer> tiles = new ArrayList<>();
        for (int i = 0; i < Board.SIZE; i++) if (game.owner[i] == 0) tiles.add(i);
        String[] names = new String[tiles.size()];
        for (int k = 0; k < names.length; k++) {
            int t = tiles.get(k);
            names[k] = Board.name(t) + (game.mortgaged[t] ? Txt.t(" – ממושכן", " – mortgaged")
                    : game.level[t] > 0 ? Txt.t(" – רמה ", " – level ") + game.level[t] : "");
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(Txt.t("השווי שלך: $", "Your net worth: $") + game.netWorth(0))
                .setNegativeButton(Txt.t("סגור", "Close"), null);
        if (names.length == 0) b.setMessage(Txt.t("עדיין אין לך נכסים.", "You own nothing yet."));
        else b.setItems(names, (d, w) -> tileDialog(tiles.get(w)));
        open(b);
    }

    private void tileDialog(final int t) {
        StringBuilder s = new StringBuilder();
        if (Board.ownable(t)) {
            int o = game.owner[t];
            s.append(Txt.t("בעלים: ", "Owner: ")).append(o < 0 ? Txt.t("אין", "none") : Game.playerName(o)).append('\n');
            s.append(Txt.t("מחיר: $", "Price: $")).append(Board.PRICE[t]).append('\n');
            if (game.mortgaged[t]) s.append(Txt.t("ממושכן, לא גובה שכירות", "Mortgaged, earns no rent")).append('\n');
            if (Board.TYPE[t] == Board.CITY) {
                s.append(Txt.t("עלות בנייה לרמה: $", "Cost per level: $")).append(Board.buildCost(t)).append("\n\n");
                for (int l = 0; l <= Board.MAX_LEVEL; l++) {
                    s.append(Txt.t("שכירות ברמה ", "Rent at level ")).append(l).append(": $").append(Board.cityRent(t, l))
                            .append(o >= 0 && l == game.level[t] ? "  ◀" : "").append('\n');
                }
                s.append('\n').append(Txt.t("בקבוצה: ", "Group: "));
                for (int k = 0; k < 3; k++) {
                    s.append(k > 0 ? ", " : "").append(Board.name(Board.MEMBERS[Board.GROUP[t]][k]));
                }
            } else if (Board.TYPE[t] == Board.AIRPORT) {
                s.append(Txt.t("שכירות: $25, $50, $100 או $200 לפי מספר שדות התעופה של הבעלים.",
                        "Rent: $25, $50, $100 or $200 by the number of airports owned."));
            } else {
                s.append(Txt.t("שכירות: פי 4 מסכום הקוביות, או פי 10 לבעל שתי החברות.",
                        "Rent: 4 times the dice, or 10 times for the owner of both."));
            }
        } else {
            s.append(tileHelp(t));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(Board.name(t)).setMessage(s.toString())
                .setNegativeButton(Txt.t("סגור", "Close"), null);
        if (myTurn()) {
            final Action build = new Action(Action.BUILD, t), sell = new Action(Action.SELL, t),
                    mortgage = new Action(Action.MORTGAGE, t), redeem = new Action(Action.REDEEM, t);
            if (game.can(build)) {
                b.setPositiveButton(Txt.t("בנה $", "Build $") + Board.buildCost(t), (d, w) -> play(build));
            } else if (game.can(redeem)) {
                b.setPositiveButton(Txt.t("פדה $", "Redeem $") + game.redeemCost(t), (d, w) -> play(redeem));
            }
            if (game.can(sell)) {
                b.setNeutralButton(Txt.t("מכור +$", "Sell +$") + Board.buildCost(t) / 2, (d, w) -> play(sell));
            } else if (game.can(mortgage)) {
                b.setNeutralButton(Txt.t("משכן +$", "Mortgage +$") + Board.PRICE[t] / 2, (d, w) -> play(mortgage));
            }
        }
        open(b);
    }

    private static String tileHelp(int t) {
        switch (Board.TYPE[t]) {
            case Board.START: return Txt.t("בכל מעבר כאן מקבלים $200.", "Collect $200 each time you pass.");
            case Board.NEWS: return Txt.t("אירוע אקראי: בונוס, הוצאה או תנועה.", "A random event: bonus, expense or movement.");
            case Board.TAX: return Txt.t("תשלום לבנק: $", "Pay the bank: $") + Board.PRICE[t];
            case Board.CUSTOMS: return Txt.t("מי שעוכב יוצא בדאבל, בתשלום $50 או עם אישור מעבר. מי שרק הגיע לכאן ממשיך כרגיל.",
                    "If held, leave with a double, $50 or a pass. Landing here normally does nothing.");
            case Board.FESTIVAL: return Txt.t("מנוחה. לא קורה כלום.", "A break. Nothing happens.");
            default: return Txt.t("עוברים ישר למכס, בלי לקבל $200.", "Go straight to customs without collecting $200.");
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

    @SuppressWarnings("deprecation")
    private void show(View v) {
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
        setContentView(root);
        root.requestApplyInsets();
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
