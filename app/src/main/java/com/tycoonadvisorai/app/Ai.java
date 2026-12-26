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
        if (g.difficulty == 2 && (g.phase == Game.PH_BUY || g.phase == Game.PH_END)) {
            List<Advice> a = advise(g, 150);
            return a.get(0).action;
        }
        return policy(g);
    }

    /** Fast rule-based play, also used for every player inside simulations. */
    static Action policy(Game g) {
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
        return list;
    }

    /** Plays each option to the end many times and sorts by estimated chance, best first. */
    public static List<Advice> advise(Game g, int sims) {
        List<Advice> list = options(g);
        if (list.size() < 2) {
            if (!list.isEmpty() && sims >= 300) list.get(0).chance = evaluate(g, list.get(0).action, sims);
            return list;
        }
        for (Advice a : list) a.chance = evaluate(g, a.action, sims);
        Collections.sort(list, (x, y) -> Double.compare(y.chance, x.chance));
        return list;
    }

    private static double evaluate(Game g, Action first, int sims) {
        int me = g.cur;
        double sum = 0;
        for (int s = 0; s < sims; s++) {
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
        return sum / sims;
    }
}
