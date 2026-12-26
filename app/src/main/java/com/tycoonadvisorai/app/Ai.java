package com.tycoonadvisorai.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Computer players and the Monte Carlo advisor. Runs on the device, with no network. */
public final class Ai {
    private static final Random RND = new Random();
    private static final int HORIZON_ROUNDS = 60;

    private Ai() { }

    /** One option with its estimated chance to win, 0..1. */
    public static final class Advice {
        public final Action action;
        public double chance;

        Advice(Action a) {
            action = a;
        }
    }

    /** Next action for the current player, by the game's difficulty. */
    public static Action decide(Game g) {
        if (g.difficulty == 0) {
            if (g.phase == Game.PH_BUY) {
                return new Action(g.can(new Action(Action.BUY)) && RND.nextInt(100) < 55 ? Action.BUY : Action.SKIP);
            }
            if (g.phase == Game.PH_END && RND.nextInt(100) < 60) return new Action(Action.END);
        }
        if (g.difficulty == 2 && (g.phase != Game.PH_ROLL || g.detained[g.cur] > 0)) {
            List<Advice> a = advise(g, 150);
            return a.get(0).action;
        }
        return g.difficulty == 2 ? policy(g) : simplePolicy(g);
    }

    /** Simple rules for the Easy and Medium computer players. */
    private static Action simplePolicy(Game g) {
        int p = g.cur, cash = g.cash[p];
        if (g.phase == Game.PH_BUY) {
            int t = g.pos[p];
            boolean key = Board.TYPE[t] == Board.CITY && g.groupCount(p, t) > 0;
            boolean buy = cash - Board.PRICE[t] >= (key ? 0 : 100);
            return new Action(buy ? Action.BUY : Action.SKIP);
        }
        if (g.phase == Game.PH_ROLL) {
            if (g.detained[p] > 0 && g.round < 25) {
                if (g.passes[p] > 0) return new Action(Action.USE_PASS);
                if (cash > 300) return new Action(Action.PAY_CUSTOMS);
            }
            return new Action(Action.ROLL);
        }
        int reserve = Math.min(400, 120 + g.round * 5);
        int build = bestBuild(g, cash - reserve);
        if (build >= 0) return new Action(Action.BUILD, build);
        for (int i = 0; i < Board.SIZE; i++) {
            if (g.owner[i] == p && g.mortgaged[i] && cash - g.redeemCost(i) >= reserve + 100) {
                return new Action(Action.REDEEM, i);
            }
        }
        return new Action(Action.END);
    }

    /** Legal build with the best rent gain per dollar, or -1. */
    private static int bestBuild(Game g, int budget) {
        int best = -1;
        double top = 0;
        for (int i = 0; i < Board.SIZE; i++) {
            if (g.owner[i] != g.cur || Board.TYPE[i] != Board.CITY || Board.buildCost(i) > budget
                    || !g.can(new Action(Action.BUILD, i))) continue;
            double v = (Board.cityRent(i, g.level[i] + 1) - Board.cityRent(i, g.level[i]))
                    / (double) Board.buildCost(i);
            if (v > top) {
                top = v;
                best = i;
            }
        }
        return best;
    }

    /**
     * Stronger rules for the Hard computer player and for every player inside simulations.
     * The numbers were tuned over many thousands of computer-only games.
     */
    static Action policy(Game g) {
        if (g.phase == Game.PH_BUY) return new Action(wantsToBuy(g) ? Action.BUY : Action.SKIP);
        if (g.phase == Game.PH_ROLL) {
            if (g.detained[g.cur] > 0 && freeTiles(g) > 6) {
                if (g.passes[g.cur] > 0) return new Action(Action.USE_PASS);
                if (g.cash[g.cur] > 500) return new Action(Action.PAY_CUSTOMS);
            }
            return new Action(Action.ROLL);
        }
        return manage(g);
    }

    /** Buys when enough cash is left; tiles that complete or block a group need less. */
    private static boolean wantsToBuy(Game g) {
        int p = g.cur, t = g.pos[p], keep = 425;
        if (Board.TYPE[t] == Board.CITY) {
            if (g.groupCount(p, t) > 0) keep = 0;
            else if (rivalHasTwo(g, t)) keep = 125;
        } else if (Board.TYPE[t] == Board.AIRPORT) {
            keep = g.typeCount(p, Board.AIRPORT) > 0 ? 0 : 550;
        }
        if (lastRounds(g)) keep = 0; // property counts in full toward the final net worth
        return g.cash[p] - Board.PRICE[t] >= keep;
    }

    private static boolean rivalHasTwo(Game g, int t) {
        int[] m = Board.MEMBERS[Board.GROUP[t]];
        int a = g.owner[m[0]], b = g.owner[m[1]], c = g.owner[m[2]];
        return a >= 0 && (a == b || a == c) || b >= 0 && b == c;
    }

    private static boolean lastRounds(Game g) {
        return g.maxRounds - g.round < 2;
    }

    private static int freeTiles(Game g) {
        int c = 0;
        for (int i = 0; i < Board.SIZE; i++) if (g.owner[i] < 0 && Board.ownable(i)) c++;
        return c;
    }

    /** End of turn: build, mortgage a lone property for a very good build, redeem, or finish. */
    private static Action manage(Game g) {
        int p = g.cur, cash = g.cash[p], build = -1, dream = -1;
        double top = 0, dreamTop = 3;
        for (int i = 0; i < Board.SIZE; i++) {
            if (g.owner[i] != p || !buildable(g, i)) continue;
            double v = (Board.cityRent(i, g.level[i] + 1) - Board.cityRent(i, g.level[i]))
                    / (double) Board.buildCost(i);
            if (Board.buildCost(i) <= cash) {
                if (v > top) {
                    top = v;
                    build = i;
                }
            } else if (v > dreamTop) {
                dreamTop = v;
                dream = i;
            }
        }
        if (build >= 0) return new Action(Action.BUILD, build);
        if (lastRounds(g)) return new Action(Action.END);
        if (dream >= 0) {
            int cheapest = -1, total = cash;
            for (int i = 0; i < Board.SIZE; i++) {
                if (g.owner[i] != p || g.mortgaged[i]
                        || Board.TYPE[i] == Board.CITY && g.groupCount(p, i) > 1) continue;
                total += Board.PRICE[i] / 2;
                if (cheapest < 0 || Board.PRICE[i] < Board.PRICE[cheapest]) cheapest = i;
            }
            if (cheapest >= 0 && total >= Board.buildCost(dream)) return new Action(Action.MORTGAGE, cheapest);
        }
        for (int i = 0; i < Board.SIZE; i++) {
            if (g.owner[i] == p && g.mortgaged[i] && cash - g.redeemCost(i) >= 100) return new Action(Action.REDEEM, i);
        }
        return new Action(Action.END);
    }

    /** True when the current player may build here, cash aside. */
    private static boolean buildable(Game g, int t) {
        if (Board.TYPE[t] != Board.CITY || g.level[t] >= g.maxLevel(g.cur, t)) return false;
        for (int m : Board.MEMBERS[Board.GROUP[t]]) {
            if (g.owner[m] == g.cur && (g.mortgaged[m] || g.level[m] < g.level[t])) return false;
        }
        return true;
    }

    /** Options worth comparing in the current phase. */
    private static List<Advice> options(Game g) {
        List<Advice> list = new ArrayList<>();
        for (int type : new int[]{Action.ROLL, Action.PAY_CUSTOMS, Action.USE_PASS, Action.BUY, Action.SKIP, Action.END}) {
            Action a = new Action(type, type == Action.BUY || type == Action.SKIP ? g.pos[g.cur] : -1);
            if (g.can(a)) list.add(new Advice(a));
        }
        if (g.phase == Game.PH_ROLL || g.phase == Game.PH_END) {
            for (int i = 0; i < Board.SIZE; i++) {
                if (g.owner[i] != g.cur) continue;
                Action b = new Action(Action.BUILD, i), r = new Action(Action.REDEEM, i);
                if (g.can(b)) list.add(new Advice(b));
                if (g.can(r)) list.add(new Advice(r));
            }
        }
        if (g.phase == Game.PH_END) {
            Action a = manage(g);
            if (a.type == Action.MORTGAGE) list.add(new Advice(a));
        }
        return list;
    }

    /**
     * Estimates every option and sorts them, best first. The total is sims games per option, but
     * after each stage the weaker half is dropped and its games go to the leading options.
     */
    public static List<Advice> advise(Game g, int sims) {
        List<Advice> list = options(g);
        int k = list.size();
        if (k < 2) {
            if (k == 1 && sims >= 300) list.get(0).chance = play(g, list.get(0).action, 0, sims) / sims;
            return list;
        }
        int stages = 32 - Integer.numberOfLeadingZeros(k - 1);
        double[][] mean = new double[stages][k]; // mean score of each option at the end of each stage
        double[] sum = new double[k];
        int[] last = new int[k];
        List<Integer> alive = new ArrayList<>();
        for (int i = 0; i < k; i++) alive.add(i);
        int done = 0;
        for (int s = 0; s < stages; s++) {
            int to = done + sims * k / stages / alive.size();
            for (int i : alive) {
                sum[i] += play(g, list.get(i).action, done, to);
                mean[s][i] = sum[i] / to;
                last[i] = s;
            }
            done = to;
            final double[] now = mean[s];
            Collections.sort(alive, (x, y) -> Double.compare(now[y], now[x]));
            if (s < stages - 1) alive = new ArrayList<>(alive.subList(0, (alive.size() + 1) / 2));
        }
        int best = alive.get(0);
        double top = mean[stages - 1][best], floor = mean[stages - 1][alive.get(alive.size() - 1)];
        for (int i = 0; i < k; i++) {
            // A dropped option is compared with the best one over the games that both played.
            list.get(i).chance = last[i] == stages - 1 ? mean[stages - 1][i]
                    : Math.max(0, Math.min(floor, top + mean[last[i]][i] - mean[last[i]][best]));
        }
        final Advice winner = list.get(best);
        Collections.sort(list, (x, y) -> x == winner ? (y == winner ? 0 : -1) : y == winner ? 1
                : Double.compare(y.chance, x.chance));
        return list;
    }

    /** Total score of the option in simulated games from..to-1: 1 for a win, 0 for a loss. */
    private static double play(Game g, Action first, int from, int to) {
        int me = g.cur;
        double sum = 0;
        for (int s = from; s < to; s++) {
            // The same seeds for every option make the comparison fairer.
            Game c = g.copy(7919L * s + 31L * g.round);
            c.apply(first);
            int stop = c.round + HORIZON_ROUNDS;
            while (c.phase != Game.PH_OVER && c.round < stop && !c.out[me]) c.apply(policy(c));
            if (c.out[me]) continue;
            if (c.phase == Game.PH_OVER) {
                if (c.winner == me) sum += 1;
                continue;
            }
            double mine = 0, all = 0;
            for (int p = 0; p < c.n; p++) {
                if (c.out[p]) continue;
                double w = Math.pow(c.netWorth(p), 2);
                all += w;
                if (p == me) mine = w;
            }
            sum += mine / all;
        }
        return sum;
    }
}
