'use strict';
/* Kauf: Beta (PAYMENTS=beta: kostenlose Test-Freischaltung, es fließt kein Geld) oder Stripe Checkout (STRIPE_SECRET_KEY).
   Beta hat Vorrang, auch wenn Stripe-Schlüssel gesetzt sind. Ohne beides ist der Shop zu. Zahlungsdaten laufen nie über diesen Server. */
const crypto = require('node:crypto');
const { PLANS, SHOP, shopItem, ITEM_PRICE, planStatus, buyPlan } = require('./catalog.js');
const { randomId } = require('./security.js');

const mode = (config) => (config.beta ? 'beta' : config.stripeKey && config.stripeWebhookSecret ? 'stripe' : 'off');

/* Beta: alle Konten haben einen Tarif ohne Kauf. Cosmetics gibt es auch in der Beta nur nach (kostenloser) Freischaltung im Shop,
   damit im Spiel nur erscheint, was man wirklich gewählt hat. Gesetzt beim Start (createApp). */
let betaAll = false;
const configure = (config) => { betaAll = Boolean(config.betaAll) && mode(config) === 'beta'; };

async function ownedSet(db, userId) {
  return new Set((await db.query('SELECT item FROM owned WHERE user_id = $1', [userId])).map((r) => r.item));
}

const planOf = (user) => (user.plan ? { id: user.plan, start: user.plan_start, end: user.plan_end } : betaAll ? { id: 'life', start: user.created, end: null, beta: true } : null);

/* Rabatt eines Promo-Codes in Prozent, 0 = unbekannt */
const promoPercent = (config, code) => (typeof code === 'string' && config.promoCodes?.get(code.trim().toUpperCase())) || 0;

/* Rabattierter Preis; Stripe nimmt nicht unter 50 Cent (nie mehr als der volle Preis), 100 % ist kostenlos */
const discounted = (cents, percent) => {
  const rest = Math.round(cents * (100 - percent) / 100);
  return rest === 0 ? 0 : Math.min(cents, Math.max(50, rest));
};

/* Promo-Code prüfen (Website, vor dem Kauf): neuer Preis oder Fehler */
async function promo(db, config, user, body) {
  const { code, kind, id: ref } = body || {};
  const percent = promoPercent(config, code);
  if (!percent) return { status: 404, body: { error: 'invalid_code' } };
  const offer = await price(db, user, kind, ref);
  if (offer.error) return { status: 400, body: { error: offer.error } };
  const cents = mode(config) === 'beta' ? 0 : offer.cents;
  return { status: 200, body: { code: code.trim().toUpperCase(), percent, original: cents, cents: discounted(cents, percent) } };
}

/* Preis in Cent oder Fehlerschlüssel; prüft, ob der Kauf überhaupt möglich ist */
async function price(db, user, kind, ref) {
  if (kind === 'item') {
    if (!shopItem(ref)) return { error: 'unknown_item' };
    if ((await ownedSet(db, user.id)).has(ref)) return { error: 'already_owned' };
    return { cents: ITEM_PRICE.cents, title: `WhiteVisuals Cosmetic ${ref}` };
  }
  if (kind === 'plan') {
    if (!Object.hasOwn(PLANS, ref)) return { error: 'unknown_plan' };
    if (planStatus(planOf(user), Date.now()).lifetime) return { error: 'already_lifetime' };
    return { cents: PLANS[ref].cents, title: `WhiteVisuals Tarif ${ref}` };
  }
  return { error: 'unknown_kind' };
}

/* Gekauftes gutschreiben; id macht jede Zahlung genau einmal wirksam */
async function grant(db, { id, userId, kind, ref, cents, provider }) {
  const fresh = await db.query(
    'INSERT INTO purchases (id, user_id, kind, ref, cents, provider, created) VALUES ($1, $2, $3, $4, $5, $6, $7) ON CONFLICT (id) DO NOTHING RETURNING id',
    [id, userId, kind, ref, cents, provider, Date.now()]);
  if (!fresh.length) return false;
  if (kind === 'item') {
    await db.query('INSERT INTO owned (user_id, item) VALUES ($1, $2) ON CONFLICT (user_id, item) DO NOTHING', [userId, ref]);
  } else {
    const user = await db.one('SELECT plan, plan_start, plan_end FROM users WHERE id = $1', [userId]);
    const next = user && buyPlan(planOf(user), ref, Date.now());
    if (next) await db.query('UPDATE users SET plan = $1, plan_start = $2, plan_end = $3 WHERE id = $4', [next.id, next.start, next.end, userId]);
  }
  return true;
}

/* AGB immer Pflicht; bei echter Zahlung auch die Zustimmung zum sofortigen Beginn mit Verlust des Widerrufsrechts (§ 356 Abs. 5 BGB) */
async function checkout(db, config, user, body) {
  const { kind, id: ref, waiverAccepted, termsAccepted, promo: code } = body || {};
  if (termsAccepted !== true) return { status: 400, body: { error: 'terms_required' } };
  if (mode(config) === 'stripe' && waiverAccepted !== true) return { status: 400, body: { error: 'waiver_required' } };
  const offer = await price(db, user, kind, ref);
  if (offer.error) return { status: 400, body: { error: offer.error } };
  // ein angegebener, aber unbekannter Code bricht ab: sonst zahlt man unbemerkt den vollen Preis
  const percent = code ? promoPercent(config, code) : 0;
  if (code && !percent) return { status: 400, body: { error: 'invalid_code' } };
  if (percent) offer.cents = discounted(offer.cents, percent);
  const now = Date.now();
  if (mode(config) === 'off') return { status: 503, body: { error: 'payments_disabled' } };
  if (mode(config) === 'beta') {
    await grant(db, { id: `beta_${randomId()}`, userId: user.id, kind, ref, cents: 0, provider: 'beta' });
    return { status: 200, body: { done: true } };
  }
  if (offer.cents === 0) { // 100 %-Code: ohne Zahlung gutschreiben
    await grant(db, { id: `promo_${randomId()}`, userId: user.id, kind, ref, cents: 0, provider: 'promo' });
    return { status: 200, body: { done: true } };
  }
  if (!config.publicUrl) return { status: 503, body: { error: 'public_url_missing' } };
  const form = new URLSearchParams({
    mode: 'payment',
    success_url: `${config.publicUrl}/?paid=1#konto`,
    cancel_url: `${config.publicUrl}/?paid=0#tarife`,
    client_reference_id: user.id,
    customer_email: user.email,
    'line_items[0][quantity]': '1',
    'line_items[0][price_data][currency]': 'eur',
    'line_items[0][price_data][unit_amount]': String(offer.cents),
    'line_items[0][price_data][product_data][name]': offer.title,
    'metadata[user]': user.id,
    'metadata[waiver]': String(now),
  });
  let session;
  try {
    const response = await fetch(`${config.stripeApi}/v1/checkout/sessions`, {
      method: 'POST', body: form, signal: AbortSignal.timeout(10000),
      headers: { Authorization: `Bearer ${config.stripeKey}` },
    });
    session = await response.json();
    if (!response.ok || !session.id || !session.url) throw new Error(session.error?.message || `HTTP ${response.status}`);
  } catch (error) {
    console.error('Stripe:', error.message);
    return { status: 502, body: { error: 'payment_provider' } };
  }
  await db.query('INSERT INTO checkouts (session_id, user_id, kind, ref, cents, consent_at, created) VALUES ($1, $2, $3, $4, $5, $6, $7)',
    [session.id, user.id, kind, ref, offer.cents, now, now]);
  return { status: 200, body: { url: session.url } };
}

/* Stripe-Signatur: HMAC-SHA256 über „Zeit.Körper“, höchstens 5 Minuten alt */
function verifySignature(raw, header, secret, now = Date.now()) {
  const parts = String(header || '').split(',').map((p) => p.split('='));
  const time = Number(parts.find(([k]) => k === 't')?.[1]);
  if (!secret || !Number.isFinite(time) || Math.abs(now / 1000 - time) > 300) return false;
  const expected = crypto.createHmac('sha256', secret).update(`${time}.`).update(raw).digest();
  return parts.filter(([k]) => k === 'v1').some(([, v]) => {
    const given = Buffer.from(v || '', 'hex');
    return given.length === expected.length && crypto.timingSafeEqual(given, expected);
  });
}

async function webhook(db, event) {
  if (!['checkout.session.completed', 'checkout.session.async_payment_succeeded'].includes(event?.type)) return;
  const session = event.data?.object;
  if (!session?.id || session.payment_status !== 'paid') return;
  const order = await db.one('SELECT * FROM checkouts WHERE session_id = $1', [session.id]);
  if (!order) return;
  await grant(db, { id: order.session_id, userId: order.user_id, kind: order.kind, ref: order.ref, cents: order.cents, provider: 'stripe' });
  await db.query('UPDATE checkouts SET done = $1 WHERE session_id = $2 AND done IS NULL', [Date.now(), session.id]);
  return order.user_id;
}

module.exports = { mode, configure, checkout, promo, webhook, verifySignature, grant, ownedSet, planOf };
