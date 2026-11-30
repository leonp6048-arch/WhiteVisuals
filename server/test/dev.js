'use strict';
/* Lokaler Testbetrieb: Käufe sind gratis (Demo), eigene Datenbankdatei */
process.env.PAYMENTS = 'beta';
process.env.DB_FILE = process.env.DB_FILE || require('node:path').join(require('node:os').tmpdir(), 'whitevisuals-dev.db');
require('../src/index.js');
