/* Microsoft-Anmeldung über den Device-Code-Flow, danach Xbox Live und Minecraft.
   Reines Node, damit test/check.js es prüfen kann. Es wird ausschließlich das eigene Konto des Nutzers
   angemeldet: kein Offline-Login, keine fremden Anmeldedaten, keine Weitergabe der Tokens. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');

/* Weiße Client-ID der offiziellen App; darf getauscht werden, ohne Code zu ändern */
const DEFAULT_CLIENT_ID = '00000000402b5328';
const SCOPE = 'XboxLive.signin offline_access';
const DEVICE_URL = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode';
const TOKEN_URL = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token';
const XBL_URL = 'https://user.auth.xboxlive.com/user/authenticate';
const XSTS_URL = 'https://xsts.auth.xboxlive.com/xsts/authorize';
const MC_LOGIN = 'https://api.minecraftservices.com/authentication/login_with_xbox';
const MC_PROFILE = 'https://api.minecraftservices.com/minecraft/profile';

const failure = (code, detail) => Object.assign(new Error(detail || code), { code });

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function postJson(url, body, fetchImpl = fetch) {
  const response = await fetchImpl(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json', 'User-Agent': 'whitevisuals-launcher' },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(30000),
  });
  let data = null;
  try { data = await response.json(); } catch { /* leer oder kein JSON */ }
  return { ok: response.ok, status: response.status, data };
}

async function postForm(url, form, fetchImpl = fetch) {
  const response = await fetchImpl(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded', Accept: 'application/json', 'User-Agent': 'whitevisuals-launcher' },
    body: new URLSearchParams(form).toString(),
    signal: AbortSignal.timeout(30000),
  });
  let data = null;
  try { data = await response.json(); } catch { /* leer oder kein JSON */ }
  return { ok: response.ok, status: response.status, data };
}

/* 1. Code anfordern: der Nutzer öffnet eine Seite und tippt den Code ein */
async function requestDeviceCode(clientId = DEFAULT_CLIENT_ID, fetchImpl = fetch) {
  const { ok, data } = await postForm(DEVICE_URL, { client_id: clientId, scope: SCOPE }, fetchImpl);
  if (!ok || !data?.device_code) throw failure('auth', data?.error_description || 'devicecode');
  return {
    deviceCode: data.device_code,
    userCode: data.user_code,
    verificationUri: data.verification_uri,
    interval: Math.max(1, data.interval || 5),
    expiresIn: data.expires_in || 900,
  };
}

/* 2. Warten, bis der Nutzer den Code bestätigt hat */
async function pollForToken(device, clientId = DEFAULT_CLIENT_ID, fetchImpl = fetch, wait = sleep) {
  const deadline = Date.now() + device.expiresIn * 1000;
  let interval = device.interval;
  while (Date.now() < deadline) {
    await wait(interval * 1000);
    const { data } = await postForm(TOKEN_URL, {
      client_id: clientId, grant_type: 'urn:ietf:params:oauth:grant-type:device_code', device_code: device.deviceCode,
    }, fetchImpl);
    if (data?.access_token) return data;
    if (data?.error === 'authorization_pending') continue;
    if (data?.error === 'slow_down') { interval += 5; continue; }
    throw failure('auth', data?.error_description || data?.error || 'token');
  }
  throw failure('authExpired');
}

/* Microsoft-Token erneuern (offline_access) */
async function refreshToken(refresh, clientId = DEFAULT_CLIENT_ID, fetchImpl = fetch) {
  const { ok, data } = await postForm(TOKEN_URL, { client_id: clientId, grant_type: 'refresh_token', refresh_token: refresh, scope: SCOPE }, fetchImpl);
  if (!ok || !data?.access_token) throw failure('auth', data?.error_description || 'refresh');
  return data;
}

/* 3. Kette: Microsoft -> Xbox Live -> XSTS -> Minecraft */
async function toXboxLive(msaToken, fetchImpl = fetch) {
  const { ok, data } = await postJson(XBL_URL, {
    Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${msaToken}` },
    RelyingParty: 'http://auth.xboxlive.com', TokenType: 'JWT',
  }, fetchImpl);
  if (!ok || !data?.Token) throw failure('authXbox');
  return data.Token;
}

async function toXsts(xblToken, fetchImpl = fetch) {
  const { ok, data } = await postJson(XSTS_URL, {
    Properties: { SandboxId: 'RETAIL', UserTokens: [xblToken] },
    RelyingParty: 'rp://api.minecraftservices.com/', TokenType: 'JWT',
  }, fetchImpl);
  if (!ok || !data?.Token) {
    // 2148916233 = kein Xbox-Konto, 2148916238 = Kind-Konto, 2148916236/7 = Land
    const xerr = String(data?.XErr || '');
    if (xerr === '2148916233') throw failure('noXboxAccount');
    if (xerr === '2148916238') throw failure('childAccount');
    throw failure('authXsts');
  }
  const uhs = data?.DisplayClaims?.xui?.[0]?.uhs;
  if (!uhs) throw failure('authXsts');
  return { token: data.Token, uhs };
}

async function toMinecraft({ token, uhs }, fetchImpl = fetch) {
  const { ok, data } = await postJson(MC_LOGIN, { identityToken: `XBL3.0 x=${uhs};${token}` }, fetchImpl);
  if (!ok || !data?.access_token) throw failure('authMinecraft');
  return { accessToken: data.access_token, expiresIn: data.expires_in || 86400 };
}

async function fetchProfile(accessToken, fetchImpl = fetch) {
  const response = await fetchImpl(MC_PROFILE, {
    headers: { Authorization: `Bearer ${accessToken}`, Accept: 'application/json', 'User-Agent': 'whitevisuals-launcher' },
    signal: AbortSignal.timeout(20000),
  });
  if (response.status === 404) throw failure('noMinecraftOwnership');
  if (!response.ok) throw failure('authProfile');
  const profile = await response.json();
  if (!profile?.id || !profile?.name) throw failure('noMinecraftOwnership');
  return { uuid: profile.id, name: profile.name };
}

/* Vollständige Anmeldung ab dem zweiten Token: gibt Zugangsdaten für den Spielstart zurück */
async function loginWithMicrosoftTokens(msToken, { fetchImpl = fetch } = {}) {
  const xbl = await toXboxLive(msToken, fetchImpl);
  const xsts = await toXsts(xbl, fetchImpl);
  const mc = await toMinecraft(xsts, fetchImpl);
  const profile = await fetchProfile(mc.accessToken, fetchImpl);
  return {
    accessToken: mc.accessToken,
    uuid: profile.uuid,
    name: profile.name,
    xuid: '',
    expiresAt: Date.now() + mc.expiresIn * 1000,
  };
}

/* Sofortiger Login: Code zeigen, auf Bestätigung warten, fertige Kontodaten liefern */
async function login(clientId = DEFAULT_CLIENT_ID, { fetchImpl = fetch, wait = sleep, onCode = () => {} } = {}) {
  const device = await requestDeviceCode(clientId, fetchImpl);
  onCode(device);
  const token = await pollForToken(device, clientId, fetchImpl, wait);
  const account = await loginWithMicrosoftTokens(token.access_token, { fetchImpl });
  return { ...account, refresh: token.refresh_token || '' };
}

/* ---------- Speichern ---------- */

function readAccount(file) {
  try {
    const raw = JSON.parse(fs.readFileSync(file, 'utf8'));
    if (!raw || typeof raw.accessToken !== 'string' || typeof raw.uuid !== 'string') return null;
    return raw;
  } catch { return null; }
}

function writeAccount(file, account) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const temp = `${file}.tmp`;
  fs.writeFileSync(temp, JSON.stringify(account, null, 2));
  fs.renameSync(temp, file);
}

function clearAccount(file) {
  try { fs.rmSync(file); } catch { /* war schon weg */ }
}

/* Gespeichertes Konto, notfalls per Refresh-Token erneuern */
async function loadAccount(file, clientId = DEFAULT_CLIENT_ID, { fetchImpl = fetch, refreshIfOlderThan = 30 * 60000 } = {}) {
  const saved = readAccount(file);
  if (!saved) return null;
  if (saved.expiresAt && saved.expiresAt - Date.now() > refreshIfOlderThan) return saved;
  if (!saved.refresh) return saved.expiresAt && saved.expiresAt > Date.now() ? saved : null;
  try {
    const token = await refreshToken(saved.refresh, clientId, fetchImpl);
    const account = await loginWithMicrosoftTokens(token.access_token, { fetchImpl });
    const next = { ...account, refresh: token.refresh_token || saved.refresh };
    writeAccount(file, next);
    return next;
  } catch {
    return saved.expiresAt && saved.expiresAt > Date.now() ? saved : null;
  }
}

module.exports = {
  DEFAULT_CLIENT_ID, requestDeviceCode, pollForToken, refreshToken,
  toXboxLive, toXsts, toMinecraft, fetchProfile, loginWithMicrosoftTokens, login,
  readAccount, writeAccount, clearAccount, loadAccount,
};
