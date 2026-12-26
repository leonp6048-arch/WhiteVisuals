/* Kontaktformular im Impressum; ohne Server bleibt der Weg per E-Mail. */
(function () {
  'use strict';
  const $ = (s) => document.querySelector(s);
  const form = $('#contactForm');
  const base = (document.querySelector('meta[name="wv-api"]')?.content || '').replace(/\/+$/, '');
  const fail = (text) => { $('#contactError').textContent = text; $('#contactError').hidden = false; };

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = Object.fromEntries(['name', 'email', 'message'].map((n) => [n, form.elements[n].value.trim()]));
    if (!data.name || !data.message || !data.email || !form.elements.email.validity.valid) return fail('Bitte fülle alle Felder mit gültigen Angaben aus.');
    $('#contactError').hidden = true;
    const button = form.querySelector('button');
    button.disabled = true;
    let ok = false;
    try {
      const response = await fetch(`${base}/api/contact`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data), signal: AbortSignal.timeout(60000) });
      ok = response.ok;
    } catch (error) { /* siehe unten */ }
    button.disabled = false;
    if (!ok) return fail('Die Nachricht konnte nicht gesendet werden. Bitte schreib an die oben genannte E-Mail-Adresse.');
    form.hidden = true;
    $('#contactDone').textContent = 'Danke, deine Nachricht ist angekommen. Wir antworten an deine E-Mail-Adresse.';
    $('#contactDone').hidden = false;
  });
})();
