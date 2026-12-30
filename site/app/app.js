'use strict';
const COLORS = ['#FFC94D', '#4DD0E1', '#FF7A90', '#B79CFF'];
const GROUPS = ['#9C6B4E', '#56B6E9', '#D673B9', '#F08A3C', '#E0504F', '#E9C63A', '#44AF69', '#5B6EE1'];
const INK = '#17262E', AI_DELAY = 650;
const root = document.getElementById('root'), dlg = document.getElementById('dlg');
// Storage can be blocked (for example in private mode); the game then runs without saving.
const store = {
  get(k) { try { return localStorage.getItem('tycoon.' + k); } catch (e) { return null; } },
  set(k, v) { try { v === null ? localStorage.removeItem('tycoon.' + k) : localStorage.setItem('tycoon.' + k, v); } catch (e) { /* no storage */ } }
};
const num = (k, d, max) => { const v = store.get(k); return v !== null && +v >= 0 && +v <= max ? +v : d; };
const askedLang = new URLSearchParams(location.search).get('lang');
HE = (askedLang || store.get('lang') || (navigator.language.startsWith('he') ? 'he' : 'en')) === 'he';
let opponents = num('opponents', 2, 3) || 2, difficulty = num('difficulty', 1, 2), length = num('length', 0, 1);
let game = Game.load(store.get('game'), dice), canvas = null, job = 0, busy = false, endShown = false;
const worker = new Worker('worker.js');
let waiting = null;
worker.onmessage = e => { if (waiting && e.data.id === job) { const f = waiting; waiting = null; f(e.data.result); } };

function dice(n) { return Math.floor(Math.random() * n); }
function el(tag, cls, text, click) {
  const x = document.createElement(tag);
  if (cls) x.className = cls;
  if (text != null) x.textContent = text;
  if (click) x.onclick = click;
  return x;
}
const btn = (cls, text, click) => el('button', cls, text, click);
const over = () => game.phase === PH_OVER || game.out[0];
const active = () => game && !over();
const myTurn = () => active() && game.cur === 0;
function cancel() { job++; waiting = null; busy = false; }
function ask(advise, f) { busy = true; waiting = f; worker.postMessage({id: ++job, game: game.save(), advise}); }
function save() {
  store.set('lang', HE ? 'he' : 'en'); store.set('opponents', opponents); store.set('difficulty', difficulty); store.set('length', length);
  store.set('game', active() ? game.save() : null);
}
function setLang() { document.documentElement.lang = HE ? 'he' : 'en'; document.documentElement.dir = HE ? 'rtl' : 'ltr'; }

/** buttons: [text, class, action] */
function popup(title, text, buttons, items) {
  dlg.className = ''; dlg.oncancel = null;
  dlg.replaceChildren();
  if (title) dlg.append(el('h2', '', title));
  if (text) dlg.append(el('div', 'msg', text));
  if (items) { const l = el('div', 'list'); items.forEach(([t, f]) => l.append(btn('', t, () => { dlg.close(); f(); }))); dlg.append(l); }
  const r = el('div', 'row');
  buttons.forEach(([t, c, f]) => r.append(btn(c, t, () => { dlg.close(); if (f) f(); })));
  dlg.append(r);
  if (!dlg.open) dlg.showModal();
}
const closeBtn = () => [T('סגור', 'Close'), 'grey'];

// ---------- Menu ----------
function menu() {
  cancel(); canvas = null; setLang(); save();
  const m = el('div', 'menu'), b = el('div');
  b.append(el('h1', '', 'TycoonAdvisorAI'), el('p', '', T('משחק נדל"ן בערי העולם, עם יועץ AI', 'A world-cities property game with an AI advisor')));
  if (active()) b.append(btn('gold', T('המשך משחק', 'Continue'), play));
  b.append(btn('teal', T('משחק חדש', 'New game'), () => active()
    ? popup('', T('להתחיל משחק חדש? המשחק השמור יימחק.', 'Start a new game? The saved game will be lost.'), [[T('משחק חדש', 'New game'), 'gold', start], [T('ביטול', 'Cancel'), 'grey']])
    : start()));
  const choice = (title, names, sel, f) => {
    b.append(el('span', '', title));
    const r = el('div', 'row');
    names.forEach((n, i) => { const x = btn(i === sel ? 'gold' : '', n, () => { f(i); menu(); }); x.setAttribute('aria-pressed', i === sel); r.append(x); });
    b.append(r);
  };
  choice(T('יריבי מחשב', 'Computer opponents'), ['1', '2', '3'], opponents - 1, i => opponents = i + 1);
  choice(T('רמת קושי', 'Difficulty'), [T('קל', 'Easy'), T('בינוני', 'Medium'), T('קשה', 'Hard')], difficulty, i => difficulty = i);
  choice(T('אורך משחק', 'Game length'), [T('30 סיבובים', '30 rounds'), T('עד פשיטת רגל', 'Bankruptcy')], length, i => length = i);
  b.append(el('span'), btn('grey', T('איך משחקים?', 'How to play'), help), btn('grey', T('English', 'עברית'), () => { HE = !HE; menu(); }));
  m.append(b); root.replaceChildren(m);
}
function help() {
  popup(T('איך משחקים?', 'How to play'), T(
    '• מטילים קוביות, קונים ערים וגובים שכירות.\n• יש לכם 2 ערים באותו צבע? אפשר לבנות עד 2 בניינים בכל עיר.\n• יש לכם את כל 3 הערים באותו צבע? אפשר לבנות עד 4 בניינים בכל עיר, והשכירות בעיר בלי בניינים כפולה.\n• הקישו על משבצת כדי לראות פרטים, לבנות, למכור או למשכן.\n• דאבל נותן תור נוסף. דאבל שלישי ברצף שולח למכס.\n• כשחסר כסף לתשלום, נכסים ממושכנים או נמכרים אוטומטית.\n• במשחק של 30 סיבובים מנצח בעל השווי הגבוה ביותר.\n• היועץ מריץ מאות משחקים מדומים, ורובם על האפשרויות המובילות. האחוזים הם הערכה, לא הבטחה.\n\nהכסף במשחק הוא וירטואלי בלבד.',
    '• Roll, buy cities and collect rent.\n• Own 2 cities of the same color? You can build up to 2 buildings in each.\n• Own all 3 cities of the same color? You can build up to 4 buildings in each, and rent is doubled in a city with no buildings.\n• Tap a tile for details, or to build, sell or mortgage.\n• A double gives another turn. A third double in a row sends you to customs.\n• If you cannot pay, assets are mortgaged or sold automatically.\n• In a 30-round game the highest net worth wins.\n• The advisor plays hundreds of simulated games, most of them on the leading options. The percentages are estimates.\n\nAll money in the game is virtual.'),
    [[T('הבנתי', 'Got it'), 'gold']]);
}
function start() { game = new Game(opponents + 1, difficulty, dice); game.maxRounds = length === 0 ? 30 : 200; play(); }

// ---------- Game ----------
let players, actions, mover = -1; // mover: the player whose tile is enlarged, -1 before the first roll
const CARD_W = 4.4, CARD_H = 4; // in tiles
function applyAction(a) { if (a.type === ROLL) mover = game.cur; game.apply(a); }
// The last player who rolled, worked out from a saved game; -1 before the first roll.
function lastMover() {
  let p = game.cur;
  if (game.phase !== PH_ROLL || game.doubles > 0) return p;
  if (game.round === 1 && p === 0) return -1;
  do p = (p + game.n - 1) % game.n; while (game.out[p]);
  return p;
}
function hasCard() { return mover >= 0 && mover < game.n && !game.out[mover]; }
function cardTop(w, h) { return h * 3.35 + Math.min(w, h) * .95; }
function play() {
  cancel(); endShown = false; mover = lastMover();
  const g = el('div', 'game');
  players = el('div', 'row'); canvas = el('canvas'); actions = el('div', 'game'); actions.style.cssText = 'height:auto;padding:0;margin:0;max-width:none';
  canvas.setAttribute('role', 'img');
  canvas.onclick = e => {
    const r = canvas.getBoundingClientRect(), c = Math.floor((e.clientX - r.left) * 8 / r.width), w = Math.floor((e.clientY - r.top) * 14 / r.height);
    const tw = r.width / 8, th = r.height / 14, below = e.clientY - r.top - cardTop(tw, th);
    if (hasCard() && Math.abs(e.clientX - r.left - r.width / 2) <= tw * CARD_W / 2 && below >= 0 && below <= th * CARD_H) return tileInfo(game.pos[mover]);
    for (let i = 0; i < SIZE; i++) if (col(i) === c && row(i) === w) tileInfo(i);
  };
  g.append(players, canvas, actions); root.replaceChildren(g);
  refresh();
}
function refresh() {
  players.replaceChildren();
  for (let p = 0; p < game.n; p++) {
    const now = p === game.cur && !over(), d = el('div', 'player' + (now ? ' now' : ''));
    d.style.borderColor = COLORS[p]; if (now) d.style.background = COLORS[p];
    d.append((now ? '▶ ' : '') + playerName(p), el('br'), game.out[p] ? T('פשט רגל', 'Bankrupt') : '$' + game.cash[p]);
    players.append(d);
  }
  buttons(); draw(); save();
  if (over()) { if (!endShown) finish(); }
  else if (game.cur !== 0 && !busy && !document.hidden) {
    const t0 = performance.now();
    ask(false, a => {
      const id = job;
      setTimeout(() => { if (id !== job) return; busy = false; if (document.hidden) return; applyAction(a); refresh(); }, Math.max(0, AI_DELAY - (performance.now() - t0)));
    });
  }
}
function act(a) {
  if (!myTurn()) return;
  cancel(); applyAction(a); refresh();
  if (game.event && !over()) popup(T('חדשות', 'News'), game.event.join('\n\n'), [[T('הבנתי', 'Got it'), 'gold']]);
}
function buttons() {
  const main = el('div', 'row'), extra = el('div', 'row'), add = (t, c, type) => main.append(btn(c, t, () => act({type})));
  if (over()) main.append(btn('gold', T('משחק חדש', 'New game'), start));
  else if (!myTurn()) { const b = btn('grey', playerName(game.cur) + T(' משחק...', ' is playing...')); b.disabled = true; main.append(b); }
  else if (game.phase === PH_BUY) { const t = game.pos[0]; add(T('קנה ', 'Buy ') + tileName(t) + ' $' + PRICE[t], 'gold', BUY); add(T('ותר', 'Skip'), 'grey', SKIP); }
  else if (game.phase === PH_ROLL) {
    add(T('הטל קוביות', 'Roll dice'), 'gold', ROLL);
    if (game.can({type: PAY_CUSTOMS})) add(T('שלם $50', 'Pay $50'), 'grey', PAY_CUSTOMS);
    if (game.can({type: USE_PASS})) add(T('אישור מעבר', 'Use pass'), 'grey', USE_PASS);
  } else add(T('סיים תור', 'End turn'), 'gold', END);
  const adv = btn('teal', busy && myTurn() ? T('מחשב...', 'Thinking...') : T('יועץ AI', 'AI advisor'), advise);
  adv.disabled = !myTurn() || busy;
  extra.append(adv, btn('', T('הנכסים שלי', 'My assets'), assets), btn('', T('תפריט', 'Menu'), menu));
  actions.replaceChildren(main, extra);
}

// ---------- Advisor ----------
function advise() {
  if (!myTurn() || busy) return;
  ask(true, list => { busy = false; buttons(); if (list.length) advice(list); });
  buttons();
}
function advice(list) {
  const best = list[0];
  let s = reason(best.action) + '\n\n' + T('סיכוי ניצחון משוער:', 'Estimated chance to win:') + '\n'
    + list.slice(0, 5).map((a, i) => (i ? '• ' : '★ ') + label(a.action) + ' – ' + Math.round(a.chance * 100) + '%').join('\n');
  if (list.length > 1 && best.chance - list[1].chance < 0.03) s += '\n\n' + T('ההפרש קטן, ושתי האפשרויות הראשונות כמעט שקולות.', 'The gap is small: the top two options are nearly equal.');
  popup(T('ההמלצה: ', 'Advice: ') + label(best.action), s, [[T('בצע', 'Do it'), 'gold', () => act(best.action)], closeBtn()]);
}
function reason(a) {
  const t = a.tile, left = game.cash[0] - PRICE[t];
  switch (a.type) {
    case BUY: {
      const c = TYPE[t] === CITY ? game.groupCount(0, t) + 1 : 0;
      return T('אחרי הקנייה יישארו לך $', 'After buying you keep $') + left + '.' + (c ? ' ' + T(`יהיו לך ${c} מתוך 3 ערים בקבוצה.`, `You will own ${c} of 3 cities in the group.`) : '');
    }
    case SKIP: return T(`הקנייה תשאיר לך $${left}. לפי הסימולציות, עדיף לוותר.`, `Buying would leave you $${left}. In the simulations, skipping did better.`);
    case BUILD: {
      const g = game.copy(dice), r = game.rent(t, 7); g.apply(a);
      return T(`השכירות תעלה מ-$${r} ל-$${g.rent(t, 7)}, בעלות של $${buildCost(t)}.`, `Rent rises from $${r} to $${g.rent(t, 7)}, for $${buildCost(t)}.`);
    }
    case REDEEM: return T('הנכס יחזור להניב שכירות. עלות: $', 'The property earns rent again. Cost: $') + game.redeemCost(t) + '.';
    case MORTGAGE: return T(`תקבל $${PRICE[t] / 2}, שיעזרו לממן בנייה משתלמת יותר. הנכס לא יניב שכירות עד הפדיון.`, `You get $${PRICE[t] / 2} toward a better build. The property earns no rent until redeemed.`);
    case PAY_CUSTOMS: case USE_PASS: return T('כדאי לחזור ללוח ולהמשיך לקנות.', 'Getting back on the board is worth it.');
    case ROLL: return game.detained[0] > 0 ? T('אין צורך לשלם כדי לצאת עכשיו.', 'There is no need to pay to leave now.') : T('אין כרגע פעולה טובה יותר לפני ההטלה.', 'No better move is available before rolling.');
    default: return T('עדיף לשמור מזומן ולסיים את התור.', 'Keep your cash and end the turn.');
  }
}

// ---------- Properties ----------
const TOWERS = [14, 24, 19, 32], SITE = '#2F6F73';
/** Full-screen page inside the dialog. back runs on Esc; without it Esc just closes. */
function sheet(nodes, back) {
  const box = el('div', 'page');
  box.append(...nodes);
  dlg.className = 'sheet'; dlg.oncancel = back ? e => { e.preventDefault(); back(); } : null;
  dlg.replaceChildren(box);
  box.tabIndex = -1;
  if (!dlg.open) dlg.showModal();
  box.focus(); dlg.scrollTop = 0;
}
const color = t => TYPE[t] === CITY ? GROUPS[GROUP[t]] : SITE;
const siteTotal = t => TYPE[t] === AIRPORT ? 4 : 2;
/** Four buildings; the solid ones show the level. */
function skyline(level, fill, big) {
  const s = el('div', big ? 'sky big' : 'sky');
  s.setAttribute('aria-hidden', 'true');
  TOWERS.forEach((h, i) => { const x = el('i', i < level ? 'on' : ''); x.style.height = h / 32 * 100 + '%'; if (i < level) x.style.background = fill; s.append(x); });
  return s;
}
function rentText(t) {
  return TYPE[t] === UTILITY && !game.mortgaged[t] ? '×' + (game.typeCount(game.owner[t], UTILITY) === 2 ? 10 : 4) : '$' + game.rent(t, 7);
}
const buildings = n => n === 0 ? T('אין בניינים', 'No buildings') : n === 1 ? T('בניין אחד', '1 building') : n + T(' בניינים', ' buildings');
/** Who owns the property and what happens to a player who lands on it. */
function ownerText(t) {
  const o = game.owner[t], who = o < 0 ? '' : playerName(o);
  if (o < 0) return T('אין בעלים. מי שנוחת כאן יכול לקנות ב-$', 'No owner. Whoever lands here can buy it for $') + PRICE[t] + '.';
  if (game.mortgaged[t]) return o === 0 ? T('שלך, אבל ממושכן. כרגע לא משלמים לך כאן.', 'Yours, but mortgaged. Nobody pays you here now.')
    : T(`של ${who}, אבל ממושכן. כרגע לא משלמים כאן.`, `Owned by ${who}, but mortgaged. Nobody pays here now.`);
  return o === 0 ? T('שלך. מי שנוחת כאן משלם לך.', 'Yours. Whoever lands here pays you.') : T(`של ${who}. אם תנחת כאן, תשלם לו.`, `Owned by ${who}. If you land here, you pay.`);
}
function smallCard(t) {
  const o = game.owner[t], mort = game.mortgaged[t], city = TYPE[t] === CITY, mine = o === 0;
  const x = btn('pc' + (!mine ? ' off' : mort ? ' mort' : ''), null, () => tileInfo(t, true));
  const head = !mine ? T('מחיר', 'Price') : mort ? T('פדיון', 'Redeem for') : TYPE[t] === UTILITY ? T('סכום הקוביות', 'Dice total') : T('משלמים לך', 'Pays you');
  const value = !mine ? '$' + PRICE[t] : mort ? '$' + game.redeemCost(t) : rentText(t);
  const state = o < 0 ? T('אין בעלים', 'No owner') : !mine ? T('של ', '') + playerName(o) : mort ? T('ממושכן', 'Mortgaged')
    : city ? buildings(game.level[t]) : (TYPE[t] === AIRPORT ? T('שדות: ', 'Airports: ') : T('חברות: ', 'You own ')) + game.typeCount(0, TYPE[t]) + T(' מתוך ', ' of ') + siteTotal(t);
  const foot = el('div', 'foot');
  if (mine && city && !mort) foot.append(skyline(game.level[t], color(t)));
  x.append(el('b', '', fullName(t)), el('small', '', head), el('strong', '', value), el('small', '', state), foot);
  if (mine) { const band = el('div', 'band'); band.style.background = color(t); x.append(band); }
  return x;
}
function section(fill, title, note, tiles) {
  const s = el('section'), h = el('div', 'head'), dot = el('i'), g = el('div', 'cards');
  dot.style.background = fill;
  h.append(dot, el('b', '', title), el('span', '', note));
  g.append(...tiles.map(smallCard)); s.append(h, g);
  return s;
}
function buildNote(tiles) {
  const n = tiles.filter(t => game.owner[t] === 0).length;
  if (n < 2) return T('בונים רק מ-2 ערים', 'Own 2 to build');
  if (tiles.some(t => game.owner[t] === 0 && game.mortgaged[t])) return T('לפני בנייה צריך לפדות', 'Redeem before building');
  const max = n === 3 ? 4 : 2;
  return T(`אפשר עד ${max} בניינים בעיר`, `Up to ${max} buildings per city`);
}
function assets() {
  const top = el('div', 'top'), left = el('div'), right = el('div', 'worth'), worth = game.netWorth(0);
  left.append(el('h2', '', T('הנכסים שלי', 'My assets')), el('span', '', T('במזומן $', 'Cash $') + game.cash[0] + T(' · בנכסים $', ' · Assets $') + (worth - game.cash[0])));
  right.append(el('span', '', T('השווי שלך', 'Net worth')), el('strong', '', '$' + worth));
  top.append(left, right);
  const out = [top];
  MEMBERS.forEach((m, g) => {
    const n = m.filter(t => game.owner[t] === 0).length;
    if (n) out.push(section(GROUPS[g], T('יש לך ', 'You own ') + n + T(' מתוך 3 ערים', ' of 3 cities'), buildNote(m), m));
  });
  const sites = game.owner.flatMap((o, i) => o === 0 && TYPE[i] !== CITY ? [i] : []);
  if (sites.length) out.push(section(SITE, T('תעופה וחברות', 'Airports and companies'), '', sites));
  if (out.length === 1) out.push(el('p', '', T('עדיין אין לך נכסים.', 'You own nothing yet.')));
  out.push(btn('grey', T('סגור', 'Close'), () => dlg.close()));
  sheet(out);
}
/** fromAssets: the card was opened from the assets page, so it returns there. */
function tileInfo(t, fromAssets) {
  if (!ownable(t)) return popup(tileName(t), {
    [START]: T('מי שעובר כאן או נוחת כאן מקבל $200 מהבנק.', 'Whoever passes or lands here gets $200 from the bank.'),
    [NEWS]: T('הפתעה! מי שנוחת כאן מקבל אירוע אקראי: כסף, תשלום או מעבר למשבצת אחרת.', 'A surprise! Whoever lands here gets a random event: money, a payment or a move to another tile.'),
    [TAX]: T('מי שנוחת כאן משלם לבנק $', 'Whoever lands here pays the bank $') + PRICE[t] + '.',
    [CUSTOMS]: T('מי שנוחת כאן בהטלה רגילה ממשיך כרגיל. לא קורה כלום.\n\nמי שנשלח לכאן (למשל מהמשבצת ״עיכוב״) נעצר, ויוצא באחת מהדרכים:\n• דאבל בקוביות\n• תשלום של $50\n• אישור מעבר שקיבל ב״חדשות״\n\nאחרי 3 הטלות בלי דאבל משלמים $50 ויוצאים.', 'Landing here on a normal roll does nothing.\n\nA player who is sent here (for example from “Detained”) is held, and leaves in one of these ways:\n• rolling a double\n• paying $50\n• using a pass from “News”\n\nAfter 3 rolls without a double, the player pays $50 and leaves.'),
    [FESTIVAL]: T('משבצת מנוחה. לא משלמים ולא מקבלים כלום.', 'A rest tile. You pay nothing and get nothing.'),
    [GO_CUSTOMS]: T('מי שנוחת כאן עובר מיד למכס ונעצר שם, בלי לקבל $200.', 'Whoever lands here goes straight to customs and is held there, without getting $200.')
  }[TYPE[t]], [closeBtn()]);
  const o = game.owner[t], mort = game.mortgaged[t], city = TYPE[t] === CITY, count = o < 0 ? 0 : city ? game.groupCount(o, t) : game.typeCount(o, TYPE[t]);
  const card = el('div', 'bigcard'), top = el('div', 'top'), a = el('div'), b = el('div', 'worth'), rows = el('div', 'rows');
  a.append(el('h2', '', fullName(t)));
  if (o >= 0) b.append(el('span', '', !mort && TYPE[t] === UTILITY ? T('סכום הקוביות', 'Dice total') : T('התשלום עכשיו', 'Payment now')), el('strong', '', rentText(t)));
  top.append(a, b); card.append(top, el('p', 'status', ownerText(t)));
  if (city) card.append(skyline(game.level[t], color(t), true));
  const band = el('div', 'band'); band.style.background = color(t); card.append(band);
  if (city) card.append(el('p', 'built', T('בניינים בעיר הזאת: ', 'Buildings in this city: ') + game.level[t] + T(' מתוך ', ' of ') + 4));
  const row = (name, value, now) => { const r = el('div', now && !mort ? 'now' : ''); r.append(el('span', '', now && !mort ? T('עכשיו: ', 'Now: ') + name : name), el('span', '', value)); rows.append(r); };
  rows.append(el('b', '', city ? T('כמה משלם מי שנוחת כאן:', 'What a visitor pays the owner:')
    : TYPE[t] === AIRPORT ? T('התשלום תלוי בכמה שדות תעופה יש לבעלים:', 'The payment depends on how many airports the owner has:')
    : T('התשלום תלוי בקוביות ובמספר החברות של הבעלים:', 'The payment depends on the dice and on how many companies the owner has:')));
  if (city) for (let l = 0; l <= 4; l++) {
    const full = l === 0 && count === 3;
    row(full ? T('אין בניינים, כל הקבוצה (כפול)', 'No buildings, whole group (double)') : buildings(l), '$' + cityRent(t, l) * (full ? 2 : 1), o >= 0 && l === game.level[t]);
  } else if (TYPE[t] === AIRPORT) for (let k = 1; k <= 4; k++) row(k === 1 ? T('שדה תעופה אחד', '1 airport') : k + T(' שדות תעופה', ' airports'), '$' + (25 << k - 1), k === count);
  else {
    [4, 10].forEach((m, k) => row(k ? T('שתי החברות', 'Both companies') : T('חברה אחת', '1 company'), T('סכום הקוביות ×', 'Dice total ×') + m, k + 1 === count));
    rows.append(el('small', '', T('לדוגמה, אם יצא 7: $28 עם חברה אחת, $70 עם שתיהן.', 'For example, a roll of 7: $28 with one company, $70 with both.')));
  }
  card.append(rows);
  const out = [card];
  if (city) {
    const g = el('div', 'group');
    g.append(el('b', '', T('ערי הקבוצה: ', 'Cities in the group: ') + MEMBERS[GROUP[t]].map(fullName).join(', ')),
      el('b', '', T('ערים בבעלותך: ', 'Cities you own: ') + game.groupCount(0, t) + T(' מתוך 3', ' of 3')),
      el('span', 'how', T(`איך בונים: $${buildCost(t)} לכל בניין\n• עיר אחת מהקבוצה: עדיין אי אפשר\n• 2 ערים: עד 2 בניינים בכל עיר\n• כל ה-3: עד 4 בניינים בכל עיר\nבונים באופן שווה: בניין שני רק אחרי שיש אחד בכל עיר שלך בקבוצה.`,
        `How to build: $${buildCost(t)} per building\n• 1 city of the group: not yet\n• 2 cities: up to 2 buildings in each\n• All 3: up to 4 buildings in each\nBuild evenly: a second building only after each of your cities in the group has one.`)));
    out.push(g);
  }
  if (mort && o === 0) out.push(el('p', '', T('ממושכן: קיבלת על הנכס כסף מהבנק. כדי ששוב ישלמו לך כאן, צריך לפדות אותו ב-$', 'Mortgaged: the bank gave you money for it. To get paid here again, redeem it for $') + game.redeemCost(t) + '.'));
  const end = el('div', 'end');
  const add = (type, cls, text) => { if (myTurn() && game.can({type, tile: t})) end.append(btn(cls, text, () => { dlg.close(); act({type, tile: t}); if (fromAssets && myTurn()) tileInfo(t, true); })); };
  add(BUILD, 'gold', T('בנה עוד בניין ב-$', 'Add a building for $') + buildCost(t));
  add(REDEEM, 'gold', T('פדה ב-$', 'Redeem for $') + game.redeemCost(t));
  add(SELL, '', T('מכור בניין וקבל $', 'Sell a building and get $') + buildCost(t) / 2);
  add(MORTGAGE, '', T('משכן וקבל $', 'Mortgage and get $') + PRICE[t] / 2);
  end.append(fromAssets ? btn('grey', T('חזרה לנכסים שלי', 'Back to my assets'), assets) : btn('grey', T('סגור', 'Close'), () => dlg.close()));
  out.push(end);
  sheet(out, fromAssets ? assets : null);
}
function finish() {
  endShown = true;
  const s = game.out.map((o, p) => playerName(p) + ': ' + (o ? T('פשט רגל', 'bankrupt') : '$' + game.netWorth(p))).join('\n');
  popup(game.winner === 0 ? T('ניצחת!', 'You won!') : T('הפסדת הפעם', 'You lost this time'), s, [[T('משחק חדש', 'New game'), 'gold', start], closeBtn()]);
}

// ---------- Board drawing ----------
function col(i) { return i <= 7 ? i : i <= 20 ? 7 : i <= 27 ? 27 - i : 0; }
function row(i) { return i <= 7 ? 0 : i <= 20 ? i - 7 : i <= 27 ? 13 : 40 - i; }
function draw() {
  if (!canvas || !game) return;
  const W = canvas.clientWidth, H = canvas.clientHeight, k = window.devicePixelRatio || 1;
  if (!W || !H) return;
  canvas.width = W * k; canvas.height = H * k;
  const c = canvas.getContext('2d'), w = W / 8, h = H / 14;
  c.scale(k, k); c.textAlign = 'center'; c.direction = HE ? 'rtl' : 'ltr';
  const rect = (x, y, a, b, f) => { c.fillStyle = f; c.fillRect(x, y, a, b); };
  const round = (x, y, a, b, r, f) => { c.fillStyle = f; c.beginPath(); c.moveTo(x + r, y); c.arcTo(x + a, y, x + a, y + b, r); c.arcTo(x + a, y + b, x, y + b, r); c.arcTo(x, y + b, x, y, r); c.arcTo(x, y, x + a, y, r); c.fill(); };
  const circle = (x, y, r, f) => { c.fillStyle = f; c.beginPath(); c.arc(x, y, r, 0, 7); c.fill(); };
  const text = (s, x, y, size, max, f) => {
    const font = z => `500 ${z}px system-ui,-apple-system,"Segoe UI",Roboto,Arial,sans-serif`;
    c.fillStyle = f; c.font = font(size);
    const m = c.measureText(s).width; if (m > max) c.font = font(size * max / m);
    c.fillText(s, x, y);
  };
  const tile = (i, x, y, w, h) => {
    const g = w * .03, r = Math.min(w, h) * .1, type = TYPE[i], o = game.owner[i];
    const corner = [START, CUSTOMS, FESTIVAL, GO_CUSTOMS].includes(type), mort = game.mortgaged[i], ink = corner || mort ? '#fff' : INK;
    round(x + g, y + g, w - 2 * g, h - 2 * g, r, corner ? '#2F6F73' : mort ? '#59636B' : '#F4F1E8');
    if (type === CITY) {
      round(x + g, y + g, w - 2 * g, h * .24 - g, r, GROUPS[GROUP[i]]);
      const lv = game.level[i], bw = w * .13;
      for (let q = 0; q < lv; q++) rect(x + w / 2 + (q - lv / 2) * bw * 1.35 + bw * .17, y + h * .08, bw, h * .13, '#fff');
    }
    text(tileName(i), x + w / 2, y + h * .48, Math.min(h * .24, w * .25), w * .9, ink);
    const sub = ownable(i) ? '$' + (o < 0 || type === UTILITY ? PRICE[i] : game.rent(i, 7)) : type === TAX ? '$' + PRICE[i] : type === START ? '$200' : type === NEWS ? '?' : '';
    text(sub, x + w / 2, y + h * .72, h * .2, w * .9, ink);
    if (o >= 0) { rect(x + w * .1, y + h * .8, w * .8, h * .14, INK); rect(x + w * .12, y + h * .82, w * .76, h * .1, COLORS[o]); }
  };
  const frame = (x, y, a, b, z) => { c.strokeStyle = COLORS[mover]; c.lineWidth = z; c.lineJoin = 'round'; c.strokeRect(x + z / 2, y + z / 2, a - z, b - z); };
  for (let i = 0; i < SIZE; i++) tile(i, col(i) * w, row(i) * h, w, h);
  if (hasCard()) frame(col(game.pos[mover]) * w, row(game.pos[mover]) * h, w, h, Math.min(w, h) * .08);
  for (let p = game.n - 1; p >= 0; p--) if (!game.out[p]) {
    const t = game.pos[p], r = Math.min(w, h) * .17, x = col(t) * w + w * (p % 2 ? .73 : .27), y = Math.max(r * 1.25, Math.min(H - r * 1.25, row(t) * h + h * (p < 2 ? .15 : .85)));
    circle(x, y, r * 1.25, '#10202A'); circle(x, y, r, COLORS[p]); text(p ? String(p) : '★', x, y + r * .5, r * 1.4, r * 2, '#10202A');
  }
  const cx = W / 2, s = Math.min(w, h) * .95, y = h * 2.6;
  text('TycoonAdvisorAI', cx, h * 1.75, h * .42, w * 5.4, '#FFC94D');
  text(T('סיבוב ', 'Round ') + game.round + ' / ' + game.maxRounds, cx, h * 2.25, h * .28, w * 5.4, '#A9BDC6');
  [[cx - s * 1.1, game.d1], [cx + s * .1, game.d2]].forEach(([x, v]) => {
    round(x, y, s, s, s * .18, '#fff');
    const a = s * .25, r = s * .085, dot = (X, Y) => circle(x + X, y + Y, r, INK);
    if (v % 2) dot(s / 2, s / 2);
    if (v > 1) { dot(a, a); dot(s - a, s - a); }
    if (v > 3) { dot(s - a, a); dot(a, s - a); }
    if (v === 6) { dot(a, s / 2); dot(s - a, s / 2); }
  });
  let top = y + s + h * .7;
  if (hasCard()) {
    const cw = w * CARD_W, ch = h * CARD_H, cy = cardTop(w, h);
    text(playerName(mover) + ' ▼', cx, cy - h * .15, h * .36, cw, COLORS[mover]);
    tile(game.pos[mover], cx - cw / 2, cy, cw, ch);
    frame(cx - cw / 2, cy, cw, ch, Math.min(w, h) * .1);
    top = cy + ch + h * .55;
  }
  const line = h * .52, lines = game.log.slice(-Math.max(1, Math.floor((h * 12.7 - top) / line) + 1));
  lines.forEach((l, i) => text(l, cx, top + i * line, h * .29, w * 5.75, i === lines.length - 1 ? '#fff' : '#A9BDC6'));
  canvas.setAttribute('aria-label', T('לוח המשחק. ', 'Game board. ') + (game.log[game.log.length - 1] || ''));
}
window.addEventListener('resize', draw);
document.addEventListener('visibilitychange', () => {
  if (document.hidden) save();
  else if (canvas) { if (!myTurn()) cancel(); refresh(); }
});
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => { /* online play still works */ });
menu();
