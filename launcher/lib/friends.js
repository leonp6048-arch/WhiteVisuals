/* Freundesliste des Spiels (whitevisuals/friends.json in der Instanz): Launcher und Mod (Friends.java) lesen und schreiben dieselbe Datei. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');

const LIMIT = 50; // wie Friends.LIMIT im Mod
const NAME = /^[A-Za-z0-9_]{3,16}$/;
const fileOf = (instance) => path.join(instance, 'whitevisuals', 'friends.json');
const same = (a, b) => a.toLowerCase() === b.toLowerCase();

function list(instance) {
  try {
    return JSON.parse(fs.readFileSync(fileOf(instance), 'utf8')).filter((f) => typeof f?.name === 'string' && NAME.test(f.name)).map((f) => ({ name: f.name, nick: typeof f.nick === 'string' ? f.nick : '' }));
  } catch { return []; } // keine oder kaputte Datei: leer, wie im Mod
}

function save(instance, friends) {
  const file = fileOf(instance);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(`${file}.new`, JSON.stringify(friends));
  fs.renameSync(`${file}.new`, file); // das laufende Spiel sieht nie eine halbe Datei
}

/** Fehlercode oder null */
function add(instance, name) {
  if (!NAME.test(name)) return 'badName';
  const friends = list(instance);
  if (friends.some((f) => same(f.name, name))) return null;
  if (friends.length >= LIMIT) return 'limit';
  save(instance, [...friends, { name, nick: '' }]);
  return null;
}

function remove(instance, name) {
  const friends = list(instance), rest = friends.filter((f) => !same(f.name, String(name)));
  if (rest.length !== friends.length) save(instance, rest);
}

module.exports = { list, add, remove, LIMIT };
