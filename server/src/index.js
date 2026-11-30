'use strict';
const config = require('./config.js')();
const { createApp } = require('./app.js');
const payments = require('./payments.js');

createApp(config).then(({ server, db, close }) => {
  server.listen(config.port, () => {
    console.log(`WhiteVisuals-Server auf Port ${config.port} · Datenbank: ${db.kind} · Zahlungen: ${payments.mode(config)}`);
    if (config.production && db.kind !== 'postgres') console.warn('WARNUNG: Ohne DATABASE_URL gehen Daten bei jedem Neustart des Hosters verloren.');
    if (payments.mode(config) === 'beta') console.log('Beta: Tarife und Cosmetics werden kostenlos freigeschaltet, es fließt kein Geld.');
  });
  for (const signal of ['SIGINT', 'SIGTERM']) process.once(signal, () => close().finally(() => process.exit(0)));
}).catch((error) => {
  console.error('Start fehlgeschlagen:', error.message);
  process.exit(1);
});
