'use strict';
importScripts('game.js');
onmessage = e => {
  const g = Game.load(e.data.game, makeRnd(Date.now()));
  g.log = null;
  postMessage({id: e.data.id, result: e.data.advise ? Ai.advise(g, 400) : Ai.decide(g)});
};
