/* Minecraft-Konto über Microsoft verknüpfen (Gerätecode-Anmeldung, Xbox Live, Minecraft).
   Braucht eine eigene, bei Microsoft registrierte App (msClientId in release.json) mit Freigabe für die Minecraft-API.
   Das Minecraft-Token wird nur einmal an den WhiteVisuals-Server geschickt, der damit den Besitz prüft; gespeichert wird es nirgends.
   Reines Node, damit test/check.js es prüfen kann. */
'use strict';

const SCOPE = 'XboxLive.signin offline_access';
const URLS = {
  device: 'https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode',
  token: 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token',
  xbl: 'https://user.auth.xboxlive.com/user/authenticate',
  xsts: 'https://xsts.auth.xboxlive.com/xsts/authorize',
  minecraft: 'https://api.minecraftservices.com/authentication/login_with_xbox',
};

const failure = (code) => Object.assign(new Error(code), { code });

async function post(url, body, form, fetchImpl) {
  let response;
  try {
    response = await fetchImpl(url, {
      method: 'POST',
      headers: { Accept: 'application/json', 'Content-Type': form ? 'application/x-www-form-urlencoded' : 'application/json', 'User-Agent': 'whitevisuals-launcher' },
      body: form ? new URLSearchParams(body).toString() : JSON.stringify(body),
      signal: AbortSignal.timeout(30000),
    });
  } catch {
    throw failure('msOffline');
  }
  let data = null;
  try { data = await response.json(); } catch { /* leer */ }
  return { ok: response.ok, data };
}

/* 1. Code holen: der Nutzer öffnet die Seite und gibt ihn ein */
async function start(clientId, fetchImpl = fetch) {
  if (!clientId) throw failure('msNotSetUp');
  const { ok, data } = await post(URLS.device, { client_id: clientId, scope: SCOPE }, true, fetchImpl);
  if (!ok || !data?.device_code) throw failure('msNotSetUp');
  return { deviceCode: data.device_code, userCode: data.user_code, url: data.verification_uri, interval: Math.max(1, data.interval || 5), expires: Date.now() + (data.expires_in || 900) * 1000 };
}

/* 2. Warten auf die Bestätigung, dann Xbox Live → XSTS → Minecraft-Token */
async function finish(clientId, device, { fetchImpl = fetch, wait = (ms) => new Promise((r) => setTimeout(r, ms)), cancelled = () => false } = {}) {
  let interval = device.interval;
  let msToken = null;
  while (!msToken) {
    if (cancelled()) throw failure('msCancelled');
    if (Date.now() > device.expires) throw failure('msExpired');
    await wait(interval * 1000);
    const { data } = await post(URLS.token, { client_id: clientId, grant_type: 'urn:ietf:params:oauth:grant-type:device_code', device_code: device.deviceCode }, true, fetchImpl);
    if (data?.access_token) msToken = data.access_token;
    else if (data?.error === 'slow_down') interval += 5;
    else if (data?.error !== 'authorization_pending') throw failure(data?.error === 'expired_token' ? 'msExpired' : 'msDenied');
  }
  const xbl = await post(URLS.xbl, { Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${msToken}` }, RelyingParty: 'http://auth.xboxlive.com', TokenType: 'JWT' }, false, fetchImpl);
  if (!xbl.ok || !xbl.data?.Token) throw failure('msXbox');
  const xsts = await post(URLS.xsts, { Properties: { SandboxId: 'RETAIL', UserTokens: [xbl.data.Token] }, RelyingParty: 'rp://api.minecraftservices.com/', TokenType: 'JWT' }, false, fetchImpl);
  const uhs = xsts.data?.DisplayClaims?.xui?.[0]?.uhs;
  if (!xsts.ok || !xsts.data?.Token || !uhs) {
    // 2148916233: kein Xbox-Profil, 2148916238: Kinderkonto ohne Freigabe
    throw failure({ 2148916233: 'msNoXbox', 2148916238: 'msChild' }[xsts.data?.XErr] || 'msXbox');
  }
  const mc = await post(URLS.minecraft, { identityToken: `XBL3.0 x=${uhs};${xsts.data.Token}` }, false, fetchImpl);
  // 403: die App ist für die Minecraft-API (noch) nicht freigegeben
  if (!mc.ok || !mc.data?.access_token) throw failure('msNotApproved');
  return mc.data.access_token;
}

module.exports = { start, finish, URLS };
