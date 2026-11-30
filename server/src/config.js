'use strict';
const path = require('node:path');

/* Alle Einstellungen kommen aus Umgebungsvariablen (siehe .env.example) */
module.exports = function config(env = process.env) {
  return {
    port: Number(env.PORT || 8787),
    production: env.NODE_ENV === 'production',
    databaseUrl: env.DATABASE_URL || '',
    dbFile: env.DB_FILE || path.join(__dirname, '..', 'data', 'whitevisuals.db'),
    publicUrl: (env.PUBLIC_URL || env.RENDER_EXTERNAL_URL || '').replace(/\/+$/, ''),
    corsOrigins: (env.CORS_ORIGINS || '').split(',').map((s) => s.trim()).filter(Boolean),
    sessionServer: (env.SESSION_SERVER || 'https://sessionserver.mojang.com').replace(/\/+$/, ''),
    stripeKey: env.STRIPE_SECRET_KEY || '',
    stripeWebhookSecret: env.STRIPE_WEBHOOK_SECRET || '',
    stripeApi: (env.STRIPE_API || 'https://api.stripe.com').replace(/\/+$/, ''),
    // Beta: alles kostenlos freischalten, kein Geld; hat Vorrang vor Stripe (DEMO_PAYMENTS=1 ist der alte Name)
    beta: env.PAYMENTS === 'beta' || env.DEMO_PAYMENTS === '1',
    adminToken: env.ADMIN_TOKEN || '',
    // Update-Verzeichnis: liegt bei den Downloads (releases/), erzeugt von launcher/tools/release.js
    manifestFile: env.UPDATE_MANIFEST || path.join(env.SITE_DIR || path.join(__dirname, '..', '..'), 'releases', 'manifest.json'),
    siteDir: env.SITE_DIR || path.join(__dirname, '..', '..'),
  };
};
