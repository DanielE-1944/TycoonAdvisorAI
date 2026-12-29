package com.tycoonadvisorai.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Complete rules engine. Has no Android dependency. Player 0 is the human. */
public final class Game {
    public static final int PH_ROLL = 0, PH_BUY = 1, PH_END = 2, PH_OVER = 3;
    public static final int START_CASH = 1500, SALARY = 200, FEE = 50;
    private static final int SAVE_VERSION = 1;

    public final int n;
    public int difficulty; // 0 easy, 1 medium, 2 hard
    /** After this round the richest player wins. */
    public int maxRounds = 200;
    public int[] cash, pos, detained, passes;
    public boolean[] out;
    public int[] owner = new int[Board.SIZE];
    public int[] level = new int[Board.SIZE];
    public boolean[] mortgaged = new boolean[Board.SIZE];
    public int cur, phase, d1 = 1, d2 = 1, doubles, round = 1, winner = -1;
    private boolean again;
    private final Random rnd;
    /** Event log, newest last. Null inside simulations. */
    public List<String> log;
    /** What happened to the human on a News tile in the last action, one line per event; otherwise null. */
    public List<String> news;

    public Game(int players, int difficulty, long seed) {
        this(players, new Random(seed));
        this.difficulty = difficulty;
        log = new ArrayList<>();
        Arrays.fill(owner, -1);
        Arrays.fill(cash, START_CASH);
    }

    private Game(int players, Random r) {
        n = players;
        rnd = r;
        cash = new int[n];
        pos = new int[n];
        detained = new int[n];
        passes = new int[n];
        out = new boolean[n];
    }

    /** Independent copy for simulations; it does not share the random generator. */
    public Game copy(long seed) {
        Game g = new Game(n, new Random(seed));
        g.difficulty = difficulty;
        g.maxRounds = maxRounds;
        g.cash = cash.clone();
        g.pos = pos.clone();
        g.detained = detained.clone();
        g.passes = passes.clone();
        g.out = out.clone();
        g.owner = owner.clone();
        g.level = level.clone();
        g.mortgaged = mortgaged.clone();
        g.cur = cur;
        g.phase = phase;
        g.d1 = d1;
        g.d2 = d2;
        g.doubles = doubles;
        g.round = round;
        g.winner = winner;
        g.again = again;
        return g;
    }

    // ---------- Queries ----------

    public int groupCount(int p, int tile) {
        int c = 0;
        for (int m : Board.MEMBERS[Board.GROUP[tile]]) if (owner[m] == p) c++;
        return c;
    }

    public int typeCount(int p, int type) {
        int c = 0;
        for (int i = 0; i < Board.SIZE; i++) if (Board.TYPE[i] == type && owner[i] == p) c++;
        return c;
    }

    /** Rent a visitor pays now. dice is used by utilities only. */
    public int rent(int t, int dice) {
        int o = owner[t];
        if (o < 0 || mortgaged[t]) return 0;
        if (Board.TYPE[t] == Board.AIRPORT) return 25 << (typeCount(o, Board.AIRPORT) - 1);
        if (Board.TYPE[t] == Board.UTILITY) return dice * (typeCount(o, Board.UTILITY) == 2 ? 10 : 4);
        int r = Board.cityRent(t, level[t]);
        return level[t] == 0 && groupCount(o, t) == 3 ? r * 2 : r;
    }

    /** Two cities of a group allow level 2; all three allow the maximum. */
    public int maxLevel(int p, int t) {
        int c = groupCount(p, t);
        return c == 3 ? Board.MAX_LEVEL : c == 2 ? 2 : 0;
    }

    public int redeemCost(int t) {
        return Board.PRICE[t] / 2 + Board.PRICE[t] / 20;
    }

    public int netWorth(int p) {
        int w = cash[p];
        for (int i = 0; i < Board.SIZE; i++) {
            if (owner[i] != p) continue;
            w += mortgaged[i] ? Board.PRICE[i] / 2 : Board.PRICE[i];
            if (level[i] > 0) w += level[i] * Board.buildCost(i);
        }
        return w;
    }

    private boolean groupHas(int p, int t, boolean buildings) {
        for (int m : Board.MEMBERS[Board.GROUP[t]]) {
            if (owner[m] == p && (buildings ? level[m] > 0 : mortgaged[m])) return true;
        }
        return false;
    }

    public boolean can(Action a) {
        int t = a.tile;
        boolean manage = phase == PH_ROLL || phase == PH_END;
        switch (a.type) {
            case Action.ROLL: return phase == PH_ROLL;
            case Action.PAY_CUSTOMS: return phase == PH_ROLL && detained[cur] > 0 && cash[cur] >= FEE;
            case Action.USE_PASS: return phase == PH_ROLL && detained[cur] > 0 && passes[cur] > 0;
            case Action.BUY: return phase == PH_BUY && cash[cur] >= Board.PRICE[pos[cur]];
            case Action.SKIP: return phase == PH_BUY;
            case Action.END: return phase == PH_END;
            default: break;
        }
        if (!manage || t < 0 || owner[t] != cur) return false;
        boolean isCity = Board.TYPE[t] == Board.CITY;
        switch (a.type) {
            case Action.BUILD:
                if (!isCity || groupHas(cur, t, false) || cash[cur] < Board.buildCost(t)
                        || level[t] >= maxLevel(cur, t)) return false;
                for (int m : Board.MEMBERS[Board.GROUP[t]]) {
                    if (owner[m] == cur && level[m] < level[t]) return false;
                }
                return true;
            case Action.SELL:
                if (!isCity || level[t] == 0) return false;
                for (int m : Board.MEMBERS[Board.GROUP[t]]) {
                    if (owner[m] == cur && level[m] > level[t]) return false;
                }
                return true;
            case Action.MORTGAGE:
                return !mortgaged[t] && !(isCity && groupHas(cur, t, true));
            case Action.REDEEM:
                return mortgaged[t] && cash[cur] >= redeemCost(t);
            default:
                return false;
        }
    }

    // ---------- Actions ----------

    public boolean apply(Action a) {
        if (!can(a)) return false;
        news = null;
        int p = cur, t = a.tile;
        switch (a.type) {
            case Action.ROLL:
                roll();
                break;
            case Action.PAY_CUSTOMS:
                cash[p] -= FEE;
                detained[p] = 0;
                say("שילם $50 ויצא מהמכס", "paid $50 and left customs");
                break;
            case Action.USE_PASS:
                passes[p]--;
                detained[p] = 0;
                say("השתמש באישור מעבר", "used a customs pass");
                break;
            case Action.BUY:
                t = pos[p];
                cash[p] -= Board.PRICE[t];
                owner[t] = p;
                say("קנה את " + Board.HE[t] + " ב-$" + Board.PRICE[t],
                        "bought " + Board.EN[t] + " for $" + Board.PRICE[t]);
                afterMove();
                break;
            case Action.SKIP:
                say("ויתר על " + Board.HE[pos[p]], "skipped " + Board.EN[pos[p]]);
                afterMove();
                break;
            case Action.BUILD:
                cash[p] -= Board.buildCost(t);
                level[t]++;
                say("בנה ב" + Board.HE[t] + ". בניינים בעיר: " + level[t], "built in " + Board.EN[t] + ". Buildings there: " + level[t]);
                break;
            case Action.SELL:
                level[t]--;
                cash[p] += Board.buildCost(t) / 2;
                say("מכר בניין ב" + Board.HE[t], "sold a building in " + Board.EN[t]);
                break;
            case Action.MORTGAGE:
                mortgaged[t] = true;
                cash[p] += Board.PRICE[t] / 2;
                say("מישכן את " + Board.HE[t], "mortgaged " + Board.EN[t]);
                break;
            case Action.REDEEM:
                cash[p] -= redeemCost(t);
                mortgaged[t] = false;
                say("פדה את " + Board.HE[t], "redeemed " + Board.EN[t]);
                break;
            case Action.END:
                next();
                break;
            default:
                return false;
        }
        return true;
    }

    private void next() {
        do {
            cur++;
            if (cur == n) {
                cur = 0;
                round++;
            }
        } while (out[cur]);
        if (round > maxRounds) {
            round = maxRounds;
            winner = cur;
            for (int p = 0; p < n; p++) if (!out[p] && netWorth(p) > netWorth(winner)) winner = p;
            phase = PH_OVER;
            say(winner, "ניצח בשווי הנכסים הגבוה ביותר!", "wins with the highest net worth!");
            return;
        }
        doubles = 0;
        again = false;
        phase = PH_ROLL;
    }

    private void roll() {
        int p = cur;
        d1 = 1 + rnd.nextInt(6);
        d2 = 1 + rnd.nextInt(6);
        boolean dbl = d1 == d2;
        again = false;
        if (detained[p] > 0) {
            if (dbl) {
                detained[p] = 0;
                say("הטיל דאבל ויצא מהמכס", "rolled a double and left customs");
            } else if (--detained[p] > 0) {
                say("נשאר במכס", "stays in customs");
                phase = PH_END;
                return;
            } else {
                say("משלם $50 ויוצא מהמכס", "pays $50 and leaves customs");
                pay(p, FEE, -1);
                if (out[p]) {
                    afterMove();
                    return;
                }
            }
        } else if (dbl) {
            if (++doubles == 3) {
                say("הטיל דאבל שלישי", "rolled a third double");
                detain(p);
                afterMove();
                return;
            }
            again = true;
        }
        move(p, d1 + d2);
        resolve(p);
        if (phase != PH_BUY) afterMove();
    }

    private void move(int p, int steps) {
        int to = pos[p] + steps;
        if (to >= Board.SIZE) {
            cash[p] += SALARY;
            say("עבר בהתחלה וקיבל $200", "passed Start and got $200");
        }
        pos[p] = (to + Board.SIZE) % Board.SIZE;
    }

    private void detain(int p) {
        pos[p] = Board.CUSTOMS_POS;
        detained[p] = 3;
        again = false;
        say("עוכב במכס", "is held at customs");
    }

    private void resolve(int p) {
        int t = pos[p];
        switch (Board.TYPE[t]) {
            case Board.TAX:
                say("שילם מס $" + Board.PRICE[t], "paid $" + Board.PRICE[t] + " tax");
                pay(p, Board.PRICE[t], -1);
                break;
            case Board.GO_CUSTOMS:
                detain(p);
                break;
            case Board.NEWS:
                news(p);
                break;
            case Board.CITY:
            case Board.AIRPORT:
            case Board.UTILITY:
                if (owner[t] < 0) {
                    say("הגיע ל" + Board.HE[t], "reached " + Board.EN[t]);
                    if (cash[p] >= Board.PRICE[t]) phase = PH_BUY;
                } else if (owner[t] != p) {
                    int r = rent(t, d1 + d2);
                    if (r > 0) {
                        if (log != null) say("שילם $" + r + (owner[t] == 0 ? " לשחקן" : " ל" + name(owner[t], true)) + " על " + Board.HE[t],
                                "paid $" + r + " to " + name(owner[t], false) + " for " + Board.EN[t]);
                        pay(p, r, owner[t]);
                    }
                }
                break;
            default:
                break;
        }
    }

    private void news(int p) {
        if (log != null && p == 0) news = new ArrayList<>();
        switch (rnd.nextInt(12)) {
            case 0: gain(p, 100, "סטארט-אפ שהשקעת בו הונפק", "your start-up went public"); break;
            case 1: gain(p, 50, "זכית בפרס תיירות", "you won a tourism award"); break;
            case 2: gain(p, 150, "עסקת ייצוא הצליחה", "an export deal paid off"); break;
            case 3: lose(p, 50, "תיקון מחשבים דחוף", "urgent computer repairs"); break;
            case 4: lose(p, 100, "סופה פגעה במשרדים", "a storm hit your offices"); break;
            case 5: {
                int b = 0;
                for (int i = 0; i < Board.SIZE; i++) if (owner[i] == p) b += level[i];
                lose(p, 25 * b, "שיפוץ חזיתות: $25 לכל בניין", "facade works: $25 per building");
                break;
            }
            case 6:
                say("חדשות: טיסה ישירה להתחלה, +$200", "News: direct flight to Start, +$200");
                pos[p] = 0;
                cash[p] += SALARY;
                break;
            case 7:
                say("חדשות: בעיה בדרכון", "News: passport trouble");
                detain(p);
                break;
            case 8:
                passes[p]++;
                say("חדשות: קיבל אישור מעבר מהמכס", "News: received a customs pass");
                break;
            case 9:
                say("חדשות: רוח נגדית, 3 צעדים אחורה", "News: headwind, 3 steps back");
                move(p, -3);
                resolve(p);
                break;
            case 10: {
                int t = pos[p];
                do t = (t + 1) % Board.SIZE; while (Board.TYPE[t] != Board.AIRPORT);
                say("חדשות: טיסה לשדה התעופה הבא", "News: fly to the next airport");
                move(p, (t - pos[p] + Board.SIZE) % Board.SIZE);
                resolve(p);
                break;
            }
            default:
                say("חדשות: יום הולדת, $25 מכל שחקן", "News: birthday, $25 from each player");
                for (int q = 0; q < n && !out[p]; q++) if (q != p && !out[q]) pay(q, 25, p);
                break;
        }
    }

    private void gain(int p, int amount, String he, String en) {
        say("חדשות: " + he + ", +$" + amount, "News: " + en + ", +$" + amount);
        cash[p] += amount;
    }

    private void lose(int p, int amount, String he, String en) {
        say("חדשות: " + he + ", -$" + amount, "News: " + en + ", -$" + amount);
        pay(p, amount, -1);
    }

    private void afterMove() {
        if (phase == PH_OVER) return;
        phase = again && !out[cur] ? PH_ROLL : PH_END;
        again = false;
    }

    /** Pays a debt. If cash is short, assets are mortgaged or sold automatically. */
    private void pay(int p, int amount, int to) {
        while (cash[p] < amount && raiseCash(p)) { /* keep raising */ }
        if (cash[p] >= amount) {
            cash[p] -= amount;
            if (to >= 0) cash[to] += amount;
            return;
        }
        if (to >= 0) cash[to] += cash[p];
        cash[p] = 0;
        out[p] = true;
        detained[p] = 0;
        for (int i = 0; i < Board.SIZE; i++) {
            if (owner[i] != p) continue;
            owner[i] = to;
            level[i] = 0;
            if (to < 0) mortgaged[i] = false;
        }
        if (to >= 0) passes[to] += passes[p];
        passes[p] = 0;
        say(p, "פשט רגל!", "is bankrupt!");
        int alive = 0, last = -1;
        for (int q = 0; q < n; q++) if (!out[q]) {
            alive++;
            last = q;
        }
        if (alive == 1) {
            winner = last;
            phase = PH_OVER;
            say(last, "ניצח במשחק!", "wins the game!");
        }
    }

    private boolean raiseCash(int p) {
        int best = -1, bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < Board.SIZE; i++) {
            if (owner[i] != p || mortgaged[i]) continue;
            boolean c = Board.TYPE[i] == Board.CITY;
            if (c && groupHas(p, i, true)) continue;
            int score = Board.PRICE[i] + (c && groupCount(p, i) > 1 ? 1000 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        if (best >= 0) {
            mortgaged[best] = true;
            cash[p] += Board.PRICE[best] / 2;
            say(p, "מישכן את " + Board.HE[best] + " כדי לשלם", "mortgaged " + Board.EN[best] + " to pay");
            return true;
        }
        for (int i = 0; i < Board.SIZE; i++) {
            if (owner[i] != p || level[i] == 0) continue;
            int score = Board.PRICE[i] - 1000 * level[i];
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        if (best < 0) return false;
        level[best]--;
        cash[p] += Board.buildCost(best) / 2;
        say(p, "מכר בניין ב" + Board.HE[best] + " כדי לשלם", "sold a building in " + Board.EN[best] + " to pay");
        return true;
    }

    // ---------- Text ----------

    private static String name(int p, boolean he) {
        return p == 0 ? (he ? "השחקן" : "Player") : (he ? "מחשב " : "Computer ") + p;
    }

    public static String playerName(int p) {
        return p == 0 ? Txt.t("אתה", "You") : name(p, Txt.hebrew);
    }

    private void say(String he, String en) {
        say(cur, he, en);
    }

    private void say(int p, String he, String en) {
        if (log == null) return;
        log.add(name(p, Txt.hebrew) + (Txt.hebrew ? ": " + he : ": " + en));
        if (log.size() > 60) log.remove(0);
        if (news != null) {
            String line = Txt.hebrew ? he : en, prefix = Txt.hebrew ? "חדשות: " : "News: ";
            if (line.startsWith(prefix)) line = line.substring(prefix.length());
            news.add(p == 0 ? Character.toUpperCase(line.charAt(0)) + line.substring(1) : name(p, Txt.hebrew) + ": " + line);
        }
    }

    // ---------- Save / load ----------

    public String save() {
        StringBuilder s = new StringBuilder();
        for (int v : new int[]{SAVE_VERSION, n, difficulty, maxRounds, cur, phase, d1, d2, doubles, round, winner, again ? 1 : 0}) {
            s.append(v).append(',');
        }
        for (int p = 0; p < n; p++) {
            s.append(cash[p]).append(',').append(pos[p]).append(',').append(detained[p]).append(',')
                    .append(passes[p]).append(',').append(out[p] ? 1 : 0).append(',');
        }
        for (int i = 0; i < Board.SIZE; i++) {
            s.append(owner[i]).append(',').append(level[i]).append(',').append(mortgaged[i] ? 1 : 0).append(',');
        }
        return s.toString();
    }

    /** Returns null when the text is missing or damaged. */
    public static Game load(String text) {
        if (text == null) return null;
        try {
            String[] a = text.split(",");
            int k = 0;
            if (Integer.parseInt(a[k++]) != SAVE_VERSION) return null;
            Game g = new Game(Integer.parseInt(a[k++]), Integer.parseInt(a[k++]), System.nanoTime());
            g.maxRounds = Integer.parseInt(a[k++]);
            g.cur = Integer.parseInt(a[k++]);
            g.phase = Integer.parseInt(a[k++]);
            g.d1 = Integer.parseInt(a[k++]);
            g.d2 = Integer.parseInt(a[k++]);
            g.doubles = Integer.parseInt(a[k++]);
            g.round = Integer.parseInt(a[k++]);
            g.winner = Integer.parseInt(a[k++]);
            g.again = "1".equals(a[k++]);
            for (int p = 0; p < g.n; p++) {
                g.cash[p] = Integer.parseInt(a[k++]);
                g.pos[p] = Integer.parseInt(a[k++]);
                g.detained[p] = Integer.parseInt(a[k++]);
                g.passes[p] = Integer.parseInt(a[k++]);
                g.out[p] = "1".equals(a[k++]);
            }
            for (int i = 0; i < Board.SIZE; i++) {
                g.owner[i] = Integer.parseInt(a[k++]);
                g.level[i] = Integer.parseInt(a[k++]);
                g.mortgaged[i] = "1".equals(a[k++]);
            }
            return g;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
