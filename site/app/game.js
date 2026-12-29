'use strict';
/* Rules engine and advisor: the browser twin of Board/Game/Ai.java. Used by the page and the worker. */
let HE = true;
const T = (he, en) => HE ? he : en;
const START = 0, CITY = 1, AIRPORT = 2, UTILITY = 3, NEWS = 4, TAX = 5, CUSTOMS = 6, FESTIVAL = 7, GO_CUSTOMS = 8;
const ROLL = 0, PAY_CUSTOMS = 1, USE_PASS = 2, BUY = 3, SKIP = 4, BUILD = 5, SELL = 6, MORTGAGE = 7, REDEEM = 8, END = 9;
const PH_ROLL = 0, PH_BUY = 1, PH_END = 2, PH_OVER = 3, SIZE = 40, MULT = [1, 5, 14, 30, 45];
// type, price, Hebrew, English, group
const TILES = [
  [0, 0, 'התחלה', 'Start'], [1, 80, 'קהיר', 'Cairo', 0], [4, 0, 'חדשות', 'News'], [1, 80, 'ניירובי', 'Nairobi', 0],
  [1, 100, 'האנוי', 'Hanoi', 0], [2, 200, 'תעופה צפון', 'North Air'], [5, 150, 'מס הכנסה', 'Income tax'], [6, 0, 'מכס', 'Customs'],
  [1, 120, 'אתונה', 'Athens', 1], [1, 120, 'לימה', 'Lima', 1], [3, 160, 'אנרגיה', 'Energy'], [1, 140, 'בנגקוק', 'Bangkok', 1],
  [1, 160, 'איסטנבול', 'Istanbul', 2], [4, 0, 'חדשות', 'News'], [1, 160, 'מקסיקו', 'Mexico C.', 2], [1, 180, 'ב. איירס', 'B. Aires', 2],
  [2, 200, 'תעופה מזרח', 'East Air'], [1, 200, 'ליסבון', 'Lisbon', 3], [1, 200, 'פראג', 'Prague', 3], [1, 220, 'ורשה', 'Warsaw', 3],
  [7, 0, 'פסטיבל', 'Festival'], [1, 240, 'מדריד', 'Madrid', 4], [1, 240, 'רומא', 'Rome', 4], [4, 0, 'חדשות', 'News'],
  [1, 260, 'ברלין', 'Berlin', 4], [2, 200, 'תעופה דרום', 'South Air'], [1, 280, 'סיאול', 'Seoul', 5], [8, 0, 'עיכוב', 'Detained'],
  [1, 280, 'סידני', 'Sydney', 5], [1, 300, 'תל אביב', 'Tel Aviv', 5], [3, 160, 'תקשורת', 'Telecom'], [1, 320, 'דובאי', 'Dubai', 6],
  [1, 320, 'סינגפור', 'Singapore', 6], [4, 0, 'חדשות', 'News'], [1, 340, 'פריז', 'Paris', 6], [2, 200, 'תעופה מערב', 'West Air'],
  [1, 360, 'טוקיו', 'Tokyo', 7], [1, 380, 'לונדון', 'London', 7], [5, 100, 'מס יוקרה', 'Luxury tax'], [1, 400, 'ניו יורק', 'New York', 7]];
const TYPE = TILES.map(t => t[0]), PRICE = TILES.map(t => t[1]), GROUP = TILES.map(t => t[4] ?? -1);
const MEMBERS = Array.from({length: 8}, (_, g) => GROUP.flatMap((x, i) => x === g ? [i] : []));
const tileName = i => TILES[i][HE ? 2 : 3];
// The full name, for places with room for it; tileName is the short one that fits a tile.
const fullName = i => i === 14 ? T('מקסיקו סיטי', 'Mexico City') : i === 15 ? T('בואנוס איירס', 'Buenos Aires') : tileName(i);
const ownable = i => TYPE[i] === CITY || TYPE[i] === AIRPORT || TYPE[i] === UTILITY;
const buildCost = i => 50 * (1 + (GROUP[i] >> 1));
const cityRent = (i, l) => PRICE[i] / 10 * MULT[l];
const pName = (p, he) => p === 0 ? (he ? 'השחקן' : 'Player') : (he ? 'מחשב ' : 'Computer ') + p;
const playerName = p => p === 0 ? T('אתה', 'You') : pName(p, HE);

/** Small seeded generator: returns an integer in 0..n-1. */
function makeRnd(seed) {
  let a = seed | 0;
  return n => {
    a = a + 0x6D2B79F5 | 0;
    let t = Math.imul(a ^ a >>> 15, 1 | a);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return Math.floor(((t ^ t >>> 14) >>> 0) / 4294967296 * n);
  };
}

function label(a) {
  const n = a.tile >= 0 ? ' ' + tileName(a.tile) : '';
  switch (a.type) {
    case ROLL: return T('להטיל קוביות', 'Roll the dice');
    case PAY_CUSTOMS: return T('לשלם $50 ולצאת מהמכס', 'Pay $50 to leave customs');
    case USE_PASS: return T('להשתמש באישור מעבר', 'Use a customs pass');
    case BUY: return T('לקנות את', 'Buy') + n;
    case SKIP: return T('לוותר על', 'Skip') + n;
    case BUILD: return T('לבנות ב:', 'Build in') + n;
    case SELL: return T('למכור בניין ב:', 'Sell a building in') + n;
    case MORTGAGE: return T('למשכן את', 'Mortgage') + n;
    case REDEEM: return T('לפדות משכנתה על', 'Redeem') + n;
    default: return T('לסיים את התור', 'End the turn');
  }
}

class Game {
  constructor(n, difficulty, rnd) {
    this.n = n; this.difficulty = difficulty; this.rnd = rnd; this.maxRounds = 200;
    const z = v => new Array(n).fill(v);
    this.cash = z(1500); this.pos = z(0); this.detained = z(0); this.passes = z(0); this.out = z(false);
    this.owner = new Array(SIZE).fill(-1); this.level = new Array(SIZE).fill(0); this.mortgaged = new Array(SIZE).fill(false);
    this.cur = 0; this.phase = PH_ROLL; this.d1 = this.d2 = 1; this.doubles = 0; this.round = 1; this.winner = -1;
    this.again = false; this.log = [];
    this.event = null; // what happened to the human on a News tile in the last action, one line per event
  }
  copy(rnd) {
    const g = Object.assign(Object.create(Game.prototype), this);
    for (const k of ['cash', 'pos', 'detained', 'passes', 'out', 'owner', 'level', 'mortgaged']) g[k] = this[k].slice();
    g.rnd = rnd; g.log = null;
    return g;
  }
  groupCount(p, t) { let c = 0; for (const m of MEMBERS[GROUP[t]]) if (this.owner[m] === p) c++; return c; }
  typeCount(p, type) { let c = 0; for (let i = 0; i < SIZE; i++) if (TYPE[i] === type && this.owner[i] === p) c++; return c; }
  rent(t, dice) {
    const o = this.owner[t];
    if (o < 0 || this.mortgaged[t]) return 0;
    if (TYPE[t] === AIRPORT) return 25 << (this.typeCount(o, AIRPORT) - 1);
    if (TYPE[t] === UTILITY) return dice * (this.typeCount(o, UTILITY) === 2 ? 10 : 4);
    const r = cityRent(t, this.level[t]);
    return this.level[t] === 0 && this.groupCount(o, t) === 3 ? r * 2 : r;
  }
  maxLevel(p, t) { const c = this.groupCount(p, t); return c === 3 ? 4 : c === 2 ? 2 : 0; }
  redeemCost(t) { return PRICE[t] / 2 + PRICE[t] / 20; }
  netWorth(p) {
    let w = this.cash[p];
    for (let i = 0; i < SIZE; i++) if (this.owner[i] === p) {
      w += this.mortgaged[i] ? PRICE[i] / 2 : PRICE[i];
      if (this.level[i] > 0) w += this.level[i] * buildCost(i);
    }
    return w;
  }
  groupHas(p, t, buildings) {
    return MEMBERS[GROUP[t]].some(m => this.owner[m] === p && (buildings ? this.level[m] > 0 : this.mortgaged[m]));
  }
  can(a) {
    const t = a.tile, p = this.cur, ph = this.phase;
    switch (a.type) {
      case ROLL: return ph === PH_ROLL;
      case PAY_CUSTOMS: return ph === PH_ROLL && this.detained[p] > 0 && this.cash[p] >= 50;
      case USE_PASS: return ph === PH_ROLL && this.detained[p] > 0 && this.passes[p] > 0;
      case BUY: return ph === PH_BUY && this.cash[p] >= PRICE[this.pos[p]];
      case SKIP: return ph === PH_BUY;
      case END: return ph === PH_END;
    }
    if ((ph !== PH_ROLL && ph !== PH_END) || !(t >= 0) || this.owner[t] !== p) return false;
    const c = TYPE[t] === CITY;
    switch (a.type) {
      case BUILD:
        if (!c || this.groupHas(p, t, false) || this.cash[p] < buildCost(t) || this.level[t] >= this.maxLevel(p, t)) return false;
        return !MEMBERS[GROUP[t]].some(m => this.owner[m] === p && this.level[m] < this.level[t]);
      case SELL:
        return c && this.level[t] > 0 && !MEMBERS[GROUP[t]].some(m => this.owner[m] === p && this.level[m] > this.level[t]);
      case MORTGAGE: return !this.mortgaged[t] && !(c && this.groupHas(p, t, true));
      case REDEEM: return this.mortgaged[t] && this.cash[p] >= this.redeemCost(t);
    }
    return false;
  }
  apply(a) {
    if (!this.can(a)) return false;
    this.event = null;
    const p = this.cur;
    let t = a.tile;
    const N = t >= 0 ? TILES[t] : null;
    switch (a.type) {
      case ROLL: this.roll(); break;
      case PAY_CUSTOMS: this.cash[p] -= 50; this.detained[p] = 0; this.say('שילם $50 ויצא מהמכס', 'paid $50 and left customs'); break;
      case USE_PASS: this.passes[p]--; this.detained[p] = 0; this.say('השתמש באישור מעבר', 'used a customs pass'); break;
      case BUY:
        t = this.pos[p]; this.cash[p] -= PRICE[t]; this.owner[t] = p;
        this.say(`קנה את ${TILES[t][2]} ב-$${PRICE[t]}`, `bought ${TILES[t][3]} for $${PRICE[t]}`); this.afterMove(); break;
      case SKIP: t = this.pos[p]; this.say(`ויתר על ${TILES[t][2]}`, `skipped ${TILES[t][3]}`); this.afterMove(); break;
      case BUILD: this.cash[p] -= buildCost(t); this.level[t]++; this.say(`בנה ב${N[2]}. בניינים בעיר: ${this.level[t]}`, `built in ${N[3]}. Buildings there: ${this.level[t]}`); break;
      case SELL: this.level[t]--; this.cash[p] += buildCost(t) / 2; this.say(`מכר בניין ב${N[2]}`, `sold a building in ${N[3]}`); break;
      case MORTGAGE: this.mortgaged[t] = true; this.cash[p] += PRICE[t] / 2; this.say(`מישכן את ${N[2]}`, `mortgaged ${N[3]}`); break;
      case REDEEM: this.cash[p] -= this.redeemCost(t); this.mortgaged[t] = false; this.say(`פדה את ${N[2]}`, `redeemed ${N[3]}`); break;
      case END: this.next(); break;
    }
    return true;
  }
  next() {
    do { if (++this.cur === this.n) { this.cur = 0; this.round++; } } while (this.out[this.cur]);
    if (this.round > this.maxRounds) {
      this.round = this.maxRounds; this.winner = this.cur;
      for (let p = 0; p < this.n; p++) if (!this.out[p] && this.netWorth(p) > this.netWorth(this.winner)) this.winner = p;
      this.phase = PH_OVER;
      this.say('ניצח בשווי הנכסים הגבוה ביותר!', 'wins with the highest net worth!', this.winner);
      return;
    }
    this.doubles = 0; this.again = false; this.phase = PH_ROLL;
  }
  roll() {
    const p = this.cur;
    this.d1 = 1 + this.rnd(6); this.d2 = 1 + this.rnd(6);
    const dbl = this.d1 === this.d2;
    this.again = false;
    if (this.detained[p] > 0) {
      if (dbl) { this.detained[p] = 0; this.say('הטיל דאבל ויצא מהמכס', 'rolled a double and left customs'); }
      else if (--this.detained[p] > 0) { this.say('נשאר במכס', 'stays in customs'); this.phase = PH_END; return; }
      else {
        this.say('משלם $50 ויוצא מהמכס', 'pays $50 and leaves customs');
        this.pay(p, 50, -1);
        if (this.out[p]) { this.afterMove(); return; }
      }
    } else if (dbl) {
      if (++this.doubles === 3) { this.say('הטיל דאבל שלישי', 'rolled a third double'); this.detain(p); this.afterMove(); return; }
      this.again = true;
    }
    this.move(p, this.d1 + this.d2);
    this.resolve(p);
    if (this.phase !== PH_BUY) this.afterMove();
  }
  move(p, steps) {
    const to = this.pos[p] + steps;
    if (to >= SIZE) { this.cash[p] += 200; this.say('עבר בהתחלה וקיבל $200', 'passed Start and got $200'); }
    this.pos[p] = (to + SIZE) % SIZE;
  }
  detain(p) { this.pos[p] = 7; this.detained[p] = 3; this.again = false; this.say('עוכב במכס', 'is held at customs'); }
  resolve(p) {
    const t = this.pos[p], o = this.owner[t], N = TILES[t];
    switch (TYPE[t]) {
      case TAX: this.say(`שילם מס $${PRICE[t]}`, `paid $${PRICE[t]} tax`); this.pay(p, PRICE[t], -1); break;
      case GO_CUSTOMS: this.detain(p); break;
      case NEWS: this.news(p); break;
      case CITY: case AIRPORT: case UTILITY:
        if (o < 0) { this.say(`הגיע ל${N[2]}`, `reached ${N[3]}`); if (this.cash[p] >= PRICE[t]) this.phase = PH_BUY; }
        else if (o !== p) {
          const r = this.rent(t, this.d1 + this.d2);
          if (r > 0) {
            this.say(`שילם $${r}${o === 0 ? ' לשחקן' : ' ל' + pName(o, true)} על ${N[2]}`, `paid $${r} to ${pName(o, false)} for ${N[3]}`);
            this.pay(p, r, o);
          }
        }
    }
  }
  news(p) {
    if (this.log && p === 0) this.event = [];
    const gain = (v, he, en) => { this.say(`חדשות: ${he}, +$${v}`, `News: ${en}, +$${v}`); this.cash[p] += v; };
    const lose = (v, he, en) => { this.say(`חדשות: ${he}, -$${v}`, `News: ${en}, -$${v}`); this.pay(p, v, -1); };
    switch (this.rnd(12)) {
      case 0: gain(100, 'סטארט-אפ שהשקעת בו הונפק', 'your start-up went public'); break;
      case 1: gain(50, 'זכית בפרס תיירות', 'you won a tourism award'); break;
      case 2: gain(150, 'עסקת ייצוא הצליחה', 'an export deal paid off'); break;
      case 3: lose(50, 'תיקון מחשבים דחוף', 'urgent computer repairs'); break;
      case 4: lose(100, 'סופה פגעה במשרדים', 'a storm hit your offices'); break;
      case 5: { let b = 0; for (let i = 0; i < SIZE; i++) if (this.owner[i] === p) b += this.level[i];
        lose(25 * b, 'שיפוץ חזיתות: $25 לכל בניין', 'facade works: $25 per building'); break; }
      case 6: this.say('חדשות: טיסה ישירה להתחלה, +$200', 'News: direct flight to Start, +$200'); this.pos[p] = 0; this.cash[p] += 200; break;
      case 7: this.say('חדשות: בעיה בדרכון', 'News: passport trouble'); this.detain(p); break;
      case 8: this.passes[p]++; this.say('חדשות: קיבל אישור מעבר מהמכס', 'News: received a customs pass'); break;
      case 9: this.say('חדשות: רוח נגדית, 3 צעדים אחורה', 'News: headwind, 3 steps back'); this.move(p, -3); this.resolve(p); break;
      case 10: { let t = this.pos[p]; do t = (t + 1) % SIZE; while (TYPE[t] !== AIRPORT);
        this.say('חדשות: טיסה לשדה התעופה הבא', 'News: fly to the next airport'); this.move(p, (t - this.pos[p] + SIZE) % SIZE); this.resolve(p); break; }
      default: this.say('חדשות: יום הולדת, $25 מכל שחקן', 'News: birthday, $25 from each player');
        for (let q = 0; q < this.n && !this.out[p]; q++) if (q !== p && !this.out[q]) this.pay(q, 25, p);
    }
  }
  afterMove() { if (this.phase === PH_OVER) return; this.phase = this.again && !this.out[this.cur] ? PH_ROLL : PH_END; this.again = false; }
  pay(p, amount, to) {
    while (this.cash[p] < amount && this.raiseCash(p)) { /* keep raising */ }
    if (this.cash[p] >= amount) { this.cash[p] -= amount; if (to >= 0) this.cash[to] += amount; return; }
    if (to >= 0) this.cash[to] += this.cash[p];
    this.cash[p] = 0; this.out[p] = true; this.detained[p] = 0;
    for (let i = 0; i < SIZE; i++) if (this.owner[i] === p) { this.owner[i] = to; this.level[i] = 0; if (to < 0) this.mortgaged[i] = false; }
    if (to >= 0) this.passes[to] += this.passes[p];
    this.passes[p] = 0;
    this.say('פשט רגל!', 'is bankrupt!', p);
    const alive = this.out.flatMap((o, q) => o ? [] : [q]);
    if (alive.length === 1) { this.winner = alive[0]; this.phase = PH_OVER; this.say('ניצח במשחק!', 'wins the game!', alive[0]); }
  }
  raiseCash(p) {
    let best = -1, top = Infinity;
    for (let i = 0; i < SIZE; i++) {
      if (this.owner[i] !== p || this.mortgaged[i]) continue;
      const c = TYPE[i] === CITY;
      if (c && this.groupHas(p, i, true)) continue;
      const s = PRICE[i] + (c && this.groupCount(p, i) > 1 ? 1000 : 0);
      if (s < top) { top = s; best = i; }
    }
    if (best >= 0) {
      this.mortgaged[best] = true; this.cash[p] += PRICE[best] / 2;
      this.say(`מישכן את ${TILES[best][2]} כדי לשלם`, `mortgaged ${TILES[best][3]} to pay`, p);
      return true;
    }
    for (let i = 0; i < SIZE; i++) {
      if (this.owner[i] !== p || this.level[i] === 0) continue;
      const s = PRICE[i] - 1000 * this.level[i];
      if (s < top) { top = s; best = i; }
    }
    if (best < 0) return false;
    this.level[best]--; this.cash[p] += buildCost(best) / 2;
    this.say(`מכר בניין ב${TILES[best][2]} כדי לשלם`, `sold a building in ${TILES[best][3]} to pay`, p);
    return true;
  }
  say(he, en, p = this.cur) {
    if (!this.log) return;
    this.log.push(pName(p, HE) + ': ' + T(he, en));
    if (this.log.length > 60) this.log.shift();
    if (this.event) {
      const line = T(he, en).replace(T('חדשות: ', 'News: '), '');
      this.event.push(p === 0 ? line[0].toUpperCase() + line.slice(1) : pName(p, HE) + ': ' + line);
    }
  }
  save() {
    const b = v => v ? 1 : 0;
    let s = [1, this.n, this.difficulty, this.maxRounds, this.cur, this.phase, this.d1, this.d2, this.doubles, this.round, this.winner, b(this.again)];
    for (let p = 0; p < this.n; p++) s.push(this.cash[p], this.pos[p], this.detained[p], this.passes[p], b(this.out[p]));
    for (let i = 0; i < SIZE; i++) s.push(this.owner[i], this.level[i], b(this.mortgaged[i]));
    return s.join(',') + ',';
  }
  static load(text, rnd) {
    const a = String(text || '').split(',').slice(0, -1).map(Number);
    if (a[0] !== 1 || !(a[1] >= 2 && a[1] <= 4) || a.length !== 12 + 5 * a[1] + 3 * SIZE || a.some(v => !Number.isInteger(v))) return null;
    const g = new Game(a[1], a[2], rnd);
    let k = 3;
    for (const f of ['maxRounds', 'cur', 'phase', 'd1', 'd2', 'doubles', 'round', 'winner']) g[f] = a[k++];
    g.again = a[k++] === 1;
    for (let p = 0; p < g.n; p++) { g.cash[p] = a[k++]; g.pos[p] = a[k++]; g.detained[p] = a[k++]; g.passes[p] = a[k++]; g.out[p] = a[k++] === 1; }
    for (let i = 0; i < SIZE; i++) { g.owner[i] = a[k++]; g.level[i] = a[k++]; g.mortgaged[i] = a[k++] === 1; }
    return g;
  }
}

const Ai = {
  decide(g) {
    if (g.difficulty === 0) {
      if (g.phase === PH_BUY) return {type: g.can({type: BUY}) && Math.random() < 0.55 ? BUY : SKIP};
      if (g.phase === PH_END && Math.random() < 0.6) return {type: END};
    }
    if (g.difficulty === 2 && (g.phase !== PH_ROLL || g.detained[g.cur] > 0)) return Ai.advise(g, 150)[0].action;
    return g.difficulty === 2 ? Ai.policy(g) : Ai.simplePolicy(g);
  },
  // Simple rules for the Easy and Medium computer players.
  simplePolicy(g) {
    const p = g.cur, cash = g.cash[p];
    if (g.phase === PH_BUY) {
      const t = g.pos[p], key = TYPE[t] === CITY && g.groupCount(p, t) > 0;
      return {type: cash - PRICE[t] >= (key ? 0 : 100) ? BUY : SKIP};
    }
    if (g.phase === PH_ROLL) {
      if (g.detained[p] > 0 && g.round < 25) {
        if (g.passes[p] > 0) return {type: USE_PASS};
        if (cash > 300) return {type: PAY_CUSTOMS};
      }
      return {type: ROLL};
    }
    const reserve = Math.min(400, 120 + g.round * 5);
    let best = -1, top = 0;
    for (let i = 0; i < SIZE; i++) {
      if (g.owner[i] !== p || TYPE[i] !== CITY || buildCost(i) > cash - reserve || !g.can({type: BUILD, tile: i})) continue;
      const v = (cityRent(i, g.level[i] + 1) - cityRent(i, g.level[i])) / buildCost(i);
      if (v > top) { top = v; best = i; }
    }
    if (best >= 0) return {type: BUILD, tile: best};
    for (let i = 0; i < SIZE; i++) if (g.owner[i] === p && g.mortgaged[i] && cash - g.redeemCost(i) >= reserve + 100) return {type: REDEEM, tile: i};
    return {type: END};
  },
  // Stronger rules for the Hard computer player and for every player inside simulations.
  // The numbers were tuned over many thousands of computer-only games.
  policy(g) {
    const p = g.cur;
    if (g.phase === PH_BUY) return {type: Ai.wantsToBuy(g) ? BUY : SKIP};
    if (g.phase === PH_ROLL) {
      if (g.detained[p] > 0 && g.owner.filter((o, i) => o < 0 && ownable(i)).length > 6) {
        if (g.passes[p] > 0) return {type: USE_PASS};
        if (g.cash[p] > 500) return {type: PAY_CUSTOMS};
      }
      return {type: ROLL};
    }
    return Ai.manage(g);
  },
  lastRounds: g => g.maxRounds - g.round < 2,
  wantsToBuy(g) {
    const p = g.cur, t = g.pos[p];
    let keep = 425;
    if (TYPE[t] === CITY) {
      const [a, b, c] = MEMBERS[GROUP[t]].map(m => g.owner[m]);
      if (g.groupCount(p, t) > 0) keep = 0;
      else if (a >= 0 && (a === b || a === c) || b >= 0 && b === c) keep = 125;
    } else if (TYPE[t] === AIRPORT) keep = g.typeCount(p, AIRPORT) > 0 ? 0 : 550;
    if (Ai.lastRounds(g)) keep = 0;
    return g.cash[p] - PRICE[t] >= keep;
  },
  // End of turn: build, mortgage a lone property for a very good build, redeem, or finish.
  manage(g) {
    const p = g.cur, cash = g.cash[p];
    let build = -1, top = 0, dream = -1, dreamTop = 3;
    for (let i = 0; i < SIZE; i++) {
      if (g.owner[i] !== p || TYPE[i] !== CITY || g.level[i] >= g.maxLevel(p, i)
        || MEMBERS[GROUP[i]].some(m => g.owner[m] === p && (g.mortgaged[m] || g.level[m] < g.level[i]))) continue;
      const v = (cityRent(i, g.level[i] + 1) - cityRent(i, g.level[i])) / buildCost(i);
      if (buildCost(i) <= cash) { if (v > top) { top = v; build = i; } }
      else if (v > dreamTop) { dreamTop = v; dream = i; }
    }
    if (build >= 0) return {type: BUILD, tile: build};
    if (Ai.lastRounds(g)) return {type: END};
    if (dream >= 0) {
      let cheapest = -1, total = cash;
      for (let i = 0; i < SIZE; i++) {
        if (g.owner[i] !== p || g.mortgaged[i] || TYPE[i] === CITY && g.groupCount(p, i) > 1) continue;
        total += PRICE[i] / 2;
        if (cheapest < 0 || PRICE[i] < PRICE[cheapest]) cheapest = i;
      }
      if (cheapest >= 0 && total >= buildCost(dream)) return {type: MORTGAGE, tile: cheapest};
    }
    for (let i = 0; i < SIZE; i++) if (g.owner[i] === p && g.mortgaged[i] && cash - g.redeemCost(i) >= 100) return {type: REDEEM, tile: i};
    return {type: END};
  },
  // sims games per option in total; after each stage the weaker half is dropped and its games go to the leaders.
  advise(g, sims) {
    const list = [];
    for (const type of [ROLL, PAY_CUSTOMS, USE_PASS, BUY, SKIP, END]) {
      const a = {type, tile: type === BUY || type === SKIP ? g.pos[g.cur] : -1};
      if (g.can(a)) list.push({action: a, chance: 0});
    }
    if (g.phase === PH_ROLL || g.phase === PH_END) for (let i = 0; i < SIZE; i++) for (const type of [BUILD, REDEEM]) {
      if (g.can({type, tile: i})) list.push({action: {type, tile: i}, chance: 0});
    }
    if (g.phase === PH_END) { const a = Ai.manage(g); if (a.type === MORTGAGE) list.push({action: a, chance: 0}); }
    const k = list.length;
    if (k < 2) { if (k && sims >= 300) list[0].chance = Ai.play(g, list[0].action, 0, sims) / sims; return list; }
    const stages = 32 - Math.clz32(k - 1), mean = [], sum = new Array(k).fill(0), last = new Array(k).fill(0);
    let alive = list.map((_, i) => i), done = 0;
    for (let s = 0; s < stages; s++) {
      const to = done + Math.floor(Math.floor(sims * k / stages) / alive.length);
      mean[s] = [];
      for (const i of alive) { sum[i] += Ai.play(g, list[i].action, done, to); mean[s][i] = sum[i] / to; last[i] = s; }
      done = to;
      alive.sort((x, y) => mean[s][y] - mean[s][x]);
      if (s < stages - 1) alive = alive.slice(0, (alive.length + 1) >> 1);
    }
    const end = mean[stages - 1], best = alive[0], floor = end[alive[alive.length - 1]], winner = list[best];
    // A dropped option is compared with the best one over the games that both played.
    list.forEach((a, i) => { a.chance = last[i] === stages - 1 ? end[i] : Math.max(0, Math.min(floor, end[best] + mean[last[i]][i] - mean[last[i]][best])); });
    return [winner, ...list.filter(a => a !== winner).sort((x, y) => y.chance - x.chance)];
  },
  // Total score of the option in simulated games from..to-1: 1 for a win, 0 for a loss.
  play(g, first, from, to) {
    const me = g.cur;
    let sum = 0;
    for (let s = from; s < to; s++) {
      const c = g.copy(makeRnd(7919 * s + 31 * g.round));
      c.apply(first);
      const stop = c.round + 60;
      while (c.phase !== PH_OVER && c.round < stop && !c.out[me]) c.apply(Ai.policy(c));
      if (c.out[me]) continue;
      if (c.phase === PH_OVER) { if (c.winner === me) sum++; continue; }
      let mine = 0, all = 0;
      for (let p = 0; p < c.n; p++) if (!c.out[p]) { const w = c.netWorth(p) ** 2; all += w; if (p === me) mine = w; }
      sum += mine / all;
    }
    return sum;
  }
};
