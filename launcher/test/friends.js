/* Freundesliste, die sich Launcher und Spiel teilen (lib/friends.js) */
'use strict';
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const friends = require('../lib/friends.js');

module.exports = (dir) => {
  const instance = path.join(dir, 'friends'), file = path.join(instance, 'whitevisuals', 'friends.json');
  assert.deepStrictEqual(friends.list(instance), []);
  assert.strictEqual(friends.add(instance, 'a b'), 'badName');
  assert.strictEqual(friends.add(instance, 'Alex_1'), null);
  // so schreibt das Spiel: Kleinbuchstaben und Spitzname; der Spitzname überlebt Änderungen im Launcher
  fs.writeFileSync(file, JSON.stringify([{ name: 'alex_1', nick: 'Lexi' }, { name: '../x' }, null]));
  assert.strictEqual(friends.add(instance, 'ALEX_1'), null);
  assert.strictEqual(friends.add(instance, 'Steve'), null);
  assert.deepStrictEqual(friends.list(instance), [{ name: 'alex_1', nick: 'Lexi' }, { name: 'Steve', nick: '' }]);
  friends.remove(instance, 'steve');
  assert.deepStrictEqual(friends.list(instance).map((f) => f.name), ['alex_1']);
  for (let i = 1; i < friends.LIMIT; i++) assert.strictEqual(friends.add(instance, `Player_${i}`), null);
  assert.strictEqual(friends.add(instance, 'One_More'), 'limit');
  fs.writeFileSync(file, '{kaputt');
  assert.deepStrictEqual(friends.list(instance), []);
};
