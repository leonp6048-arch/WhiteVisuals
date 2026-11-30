'use strict';
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const mc = require('./minecraft.js');

/* Wandelt Maven-Koordinaten "groupId:artifactId:version" in einen Pfad um:
   "org.ow2.asm:asm:9.9" -> "org/ow2/asm/asm/9.9/asm-9.9.jar" */
function libPathToRel(name) {
  const [group, artifact, version] = name.split(':');
  return path.join(...group.split('.'), artifact, version, `${artifact}-${version}.jar`);
}

/* Baut den Classpath für die JVM aus den Bibliotheken in .minecraft/libraries und dem Client-JAR */
function buildClasspath(gameDir, json, clientJarPath) {
  const libDir = path.join(gameDir, 'libraries');
  const paths = [clientJarPath];
  for (const lib of (json.libraries || [])) {
    // Falls die Bibliothek einen eigenen Pfad hat oder nach Maven-Schema gebaut ist
    const rel = lib.downloads?.artifact?.path || libPathToRel(lib.name);
    const full = path.join(libDir, rel);
    if (fs.existsSync(full)) paths.push(full);
  }
  return paths.join(os.platform() === 'win32' ? ';' : ':');
}

/* Ersetzt ${...} Variablen in den Argumenten */
function resolveArg(val, vars) {
  return val.replace(/\${([^}]+)}/g, (_, key) => vars[key] ?? '');
}

function resolveList(list, vars) {
  const out = [];
  for (const entry of list) {
    if (entry.rules) {
      let allowed = true;
      for (const rule of entry.rules) {
        const osMatch = !rule.os || rule.os.name === (os.platform() === 'win32' ? 'windows' : os.platform() === 'darwin' ? 'osx' : 'linux');
        if (rule.action === 'allow') allowed = osMatch;
        if (rule.action === 'disallow') allowed = !osMatch;
      }
      if (!allowed) continue;
    }
    const vals = Array.isArray(entry.values) ? entry.values : [entry.values];
    for (const v of vals) out.push(resolveArg(String(v), vars));
  }
  return out;
}

/* Startet Minecraft direkt über die JVM mit echtem Microsoft/Minecraft-Auth-Token */
async function launchDirect({ gameDir, instanceDir, settings, account, javaPath = 'java' }) {
  const versionId = 'Fabric 1.21.11';
  const versionDir = path.join(gameDir, 'versions', versionId);
  const jsonPath = path.join(versionDir, `${versionId}.json`);
  const clientJarPath = path.join(versionDir, `${versionId}.jar`);

  if (!fs.existsSync(jsonPath)) throw new Error('noVersionJson');
  const json = JSON.parse(fs.readFileSync(jsonPath, 'utf8'));

  const nativesDir = path.join(versionDir, 'natives');
  fs.mkdirSync(nativesDir, { recursive: true });

  const classpath = buildClasspath(gameDir, json, clientJarPath);

  const vars = {
    auth_player_name: account.name,
    version_name: versionId,
    game_directory: instanceDir,
    assets_root: path.join(gameDir, 'assets'),
    assets_index_name: json.assetIndex?.id || '29',
    auth_uuid: account.uuid,
    auth_access_token: account.accessToken,
    clientid: '00000000402b5328',
    auth_xuid: account.xuid || '0',
    user_type: 'msa',
    version_type: 'release',
    resolution_width: '854',
    resolution_height: '480',
    natives_directory: nativesDir,
    launcher_name: 'WhiteVisuals',
    launcher_version: '0.1.0',
    classpath,
  };

  const jvmArgs = resolveList(json.arguments?.jvm || [], vars);
  const gameArgs = resolveList(json.arguments?.game || [], vars);

  const fullArgs = [
    ...jvmArgs,
    json.mainClass || 'net.minecraft.client.main.Main',
    ...gameArgs,
  ];

  return new Promise((resolve) => {
    const child = spawn(javaPath, fullArgs, { detached: true, stdio: 'ignore', cwd: instanceDir });
    child.once('error', (err) => resolve({ error: 'noJava', detail: err.message }));
    child.once('spawn', () => { child.unref(); resolve({ ok: true }); });
  });
}

module.exports = { launchDirect };
