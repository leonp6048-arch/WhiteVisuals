/* Mod bauen und in launcher/bundle/ ablegen:  npm run bundle
   Nutzt den Gradle-Wrapper des Mods. */
'use strict';
const { spawnSync } = require('node:child_process');
const path = require('node:path');

const mod = path.join(__dirname, '..', '..', 'mod');
const windows = process.platform === 'win32';
const gradle = (args) => {
  // Windows: .bat über cmd.exe, mit vollem Pfad (der Arbeitsordner wird nicht immer durchsucht)
  const [command, list] = windows ? ['cmd.exe', ['/d', '/c', path.join(mod, 'gradlew.bat')]] : ['./gradlew', []];
  const result = spawnSync(command, [...list, ...args, '--console=plain', '-q'], { cwd: mod, stdio: 'inherit' });
  if (result.status !== 0) process.exit(result.status || 1);
};

const extra = process.argv.slice(2); // z. B. --offline
gradle(['bundle', ...extra]);
console.log('Mod liegt in launcher/bundle/ (Sodium, Iris und Complementary lädt der Launcher von Modrinth)');
