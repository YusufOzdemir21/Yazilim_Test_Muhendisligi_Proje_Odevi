'use strict';
const byId = id => document.getElementById(id);
const form = document.querySelector('form');
const kg = byId('kg');
const fields = byId('fields');
const money = value => `${value} TL`;
let rates;

function connection(online) {
  byId('status').className = online ? 'online' : 'offline';
  byId('status').textContent = online ? 'Servis bağlı' : 'Bağlantı yok';
  byId('retry').hidden = online;
}

function block(title, data) {
  const box = document.createElement('div');
  box.textContent = title;
  const pre = document.createElement('pre');
  pre.textContent = JSON.stringify(data, null, 2);
  box.append(pre);
  return box;
}

async function call(path, body) {
  const method = body ? 'POST' : 'GET';
  const row = byId(method.toLowerCase());
  const result = row.querySelector('.result');
  const time = row.querySelector('time');
  const payload = row.querySelector('.payload');
  payload.replaceChildren();
  if (body) payload.append(block('İstek gövdesi', body));
  result.className = 'result';
  result.textContent = 'Gönderiliyor';
  time.textContent = '';
  const start = performance.now();
  let response, data;
  try {
    response = await fetch(path, {
      method, signal: AbortSignal.timeout(8000),
      headers: body ? {'Content-Type': 'application/json'} : {},
      body: JSON.stringify(body)
    });
    data = await response.json();
  } catch {
    connection(false);
    result.classList.add('fail');
    result.textContent = 'Yanıt yok';
    throw new Error('Servise ulaşılamadı. Bağlantıyı kontrol edip tekrar deneyin.');
  }
  time.textContent = `${Math.round(performance.now() - start)} ms`;
  result.classList.add(response.ok ? 'ok' : 'fail');
  result.textContent = `${response.status} ${response.statusText}`;
  payload.append(block('Yanıt gövdesi', data));
  connection(true);
  if (!response.ok) throw new Error(data.hata);
  return data;
}

function clearQuote(message) {
  for (const id of ['total', 'base', 'weight', 'service']) byId(id).textContent = '—';
  byId('weightLabel').textContent = 'Ek ağırlık';
  byId('description').textContent = message;
  byId('error').textContent = '';
  kg.removeAttribute('aria-invalid');
}

function updateButtons() {
  byId('minus').disabled = kg.valueAsNumber <= rates.minKg;
  byId('plus').disabled = kg.valueAsNumber >= rates.maxKg;
}

async function calculate() {
  if (!kg.validity.valid) {
    clearQuote('Ağırlığı kontrol edin.');
    byId('error').textContent = `${rates.minKg}–${rates.maxKg} kg arasında bir tam sayı girin.`;
    kg.setAttribute('aria-invalid', 'true');
    kg.focus();
    return;
  }
  fields.disabled = true;
  clearQuote('Ücret hesaplanıyor…');
  try {
    const quote = await call('/api/teklif', {kg: kg.valueAsNumber, hizmet: form.elements.hizmet.value});
    byId('total').textContent = money(quote.toplam);
    const type = quote.hizmet === 'ekspres' ? 'Ekspres' : 'Standart';
    byId('description').textContent = `${quote.kg} kg · ${type} teslimat`;
    byId('base').textContent = money(quote.temelUcret);
    byId('weightLabel').textContent = `Ek ağırlık (${quote.kg - 1} kg)`;
    byId('weight').textContent = money(quote.ekAgirlikUcreti);
    byId('service').textContent = money(quote.hizmetFarki);
  } catch (error) {
    clearQuote('Ücret hesaplanamadı.');
    byId('error').textContent = error.message;
  } finally {
    fields.disabled = false;
  }
}

async function load() {
  fields.disabled = true;
  byId('retry').hidden = true;
  clearQuote('Tarife alınıyor…');
  try {
    rates = await call('/api/tarife');
  } catch (error) {
    clearQuote('Tarife alınamadı.');
    byId('error').textContent = error.message;
    byId('retry').hidden = false;
    return;
  }
  kg.min = rates.minKg;
  kg.max = rates.maxKg;
  byId('range').textContent = `${rates.minKg}–${rates.maxKg} kg · Tam sayı`;
  byId('extra').textContent = `+${money(rates.ekspresFarki)}`;
  byId('rate').textContent = `İlk kg ${money(rates.ilkKg)}, sonraki her kg ${money(rates.ekKg)}.`;
  updateButtons();
  fields.disabled = false;
  await calculate();
}

form.addEventListener('input', () => {
  clearQuote('Yeni ücret için hesaplayın.');
  updateButtons();
});
form.addEventListener('submit', event => {
  event.preventDefault();
  calculate();
});
for (const id of ['minus', 'plus']) {
  byId(id).addEventListener('click', () => {
    if (id === 'plus') kg.stepUp(); else kg.stepDown();
    kg.dispatchEvent(new Event('input', {bubbles:true}));
  });
}
byId('retry').addEventListener('click', load);
load();
