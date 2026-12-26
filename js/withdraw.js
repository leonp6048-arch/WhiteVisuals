/* „Vertrag widerrufen“: zwei Schritte (Angaben, dann „Widerruf bestätigen“), danach eine Eingangsbestätigung. */
(function () {
  'use strict';
  const $ = (s) => document.querySelector(s);
  const form = $('#withdrawForm');
  const base = (document.querySelector('meta[name="wv-api"]')?.content || '').replace(/\/+$/, '');
  let data = null;

  const show = (id) => ['withdrawForm', 'withdrawConfirm', 'withdrawDone'].forEach((x) => ($(`#${x}`).hidden = x !== id));
  const fail = (text) => { $('#withdrawError').textContent = text; $('#withdrawError').hidden = false; };
  const line = (parent, text) => { const p = document.createElement('p'); p.textContent = text; parent.append(p); return p; };
  const summary = (d) => `Name: ${d.name}\nE-Mail: ${d.email}\nVertrag: ${d.contract}`;

  form.addEventListener('submit', (e) => {
    e.preventDefault();
    data = { name: form.elements.name.value.trim(), email: form.elements.email.value.trim(), contract: form.elements.contract.value.trim() };
    if (!data.name || !data.contract || !form.elements.email.validity.valid || !data.email) return fail('Bitte fülle alle Felder mit gültigen Angaben aus.');
    $('#withdrawError').hidden = true;
    $('#withdrawSummary').textContent = '';
    summary(data).split('\n').forEach((t) => line($('#withdrawSummary'), t));
    show('withdrawConfirm');
  });
  $('#withdrawBack').addEventListener('click', () => show('withdrawForm'));

  $('#withdrawSend').addEventListener('click', async () => {
    const button = $('#withdrawSend');
    button.disabled = true;
    let receipt = null;
    try {
      const response = await fetch(`${base}/api/withdrawal`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data), signal: AbortSignal.timeout(10000) });
      if (response.ok) receipt = await response.json();
    } catch (error) { /* siehe unten */ }
    button.disabled = false;
    const done = $('#withdrawDone');
    done.textContent = '';
    if (receipt?.id) {
      const text = `Eingangsbestätigung\nNummer: ${receipt.id}\nEingegangen: ${new Date(receipt.received).toLocaleString('de-DE')}\nErklärung: Ich widerrufe den Vertrag.\n${summary(data)}\n`;
      line(done, 'Dein Widerruf ist eingegangen. Speichere diese Bestätigung:');
      const quote = document.createElement('blockquote');
      text.trim().split('\n').forEach((t) => line(quote, t));
      done.append(quote);
      const link = document.createElement('a');
      link.className = 'btn btn-solid';
      link.download = `widerruf-${receipt.id}.txt`;
      link.href = URL.createObjectURL(new Blob([text], { type: 'text/plain' }));
      link.textContent = 'Bestätigung speichern';
      done.append(link);
    } else {
      line(done, 'Der Widerruf konnte nicht online übermittelt werden. Bitte sende diese Angaben per E-Mail oder Post an die oben genannte Adresse:');
      const quote = document.createElement('blockquote');
      ['Hiermit widerrufe ich den Vertrag.', ...summary(data).split('\n')].forEach((t) => line(quote, t));
      done.append(quote);
    }
    show('withdrawDone');
  });
})();
