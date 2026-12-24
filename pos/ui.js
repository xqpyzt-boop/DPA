// أدوات العرض: قوالب آمنة وأيقونات ونوافذ ورسائل. كل نص يدخل إلى الصفحة عبر h يُنظَّف تلقائياً.

class Html {
  constructor(text) { this.text = text }
  toString() { return this.text }
}
const clean = s => String(s).replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`)
const show = v => {
  if (v instanceof Html) return v.text
  if (Array.isArray(v)) return v.map(show).join('')
  return v === null || v === undefined || v === false ? '' : clean(v)
}
export const h = (parts, ...values) => new Html(parts.reduce((out, part, i) => out + show(values[i - 1]) + part))
export const $ = (selector, root = document) => root.querySelector(selector)
export const fill = (selector, html) => { const el = $(selector); if (el) el.innerHTML = show(html) }

/** يعيد رسم جزء من الصفحة ويبقي المؤشر في مكانه. الحقول والأزرار تُعرف بـ data-k. */
export function redraw(selector, html) {
  const active = document.activeElement, key = active?.dataset?.k, inside = active?.closest?.(selector)
  fill(selector, html)
  if (key && inside) $(`${selector} [data-k="${CSS.escape(key)}"]`)?.focus()
}

const ICONS = {
  logo: 'M12 6v12M6 12h12', scan: 'M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2M7 8v8M10.5 8v8M13.5 8v8M17 8v8',
  cart: 'M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4zM3 6h18M16 10a4 4 0 0 1-8 0',
  script: 'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8zM14 2v6h6M16 13H8M16 17H8',
  box: 'M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16zM3.27 6.96L12 12.01l8.73-5.05M12 22.08V12',
  chart: 'M3 21h18M6 17v-5M11 17V7M16 17v-8M21 17V4', settings: 'M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6',
  plus: 'M12 5v14M5 12h14', minus: 'M5 12h14', close: 'M18 6L6 18M6 6l12 12', check: 'M20 6L9 17l-5-5',
  trash: 'M3 6h18M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2',
  print: 'M6 9V2h12v7M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2M6 14h12v8H6z',
  search: 'M21 21l-4.3-4.3M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0z', download: 'M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3',
  upload: 'M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M17 8l-5-5-5 5M12 3v12', copy: 'M9 9h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V11a2 2 0 0 1 2-2zM5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1',
  alert: 'M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0zM12 9v4M12 17h.01', pause: 'M8 5v14M16 5v14',
  info: 'M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0zM12 16v-4M12 8h.01', edit: 'M17 3a2.85 2.85 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5z', back: 'M3 7v6h6M3 13a9 9 0 1 0 3-7.7L3 8',
}
export const icon = (name, size = 20) => new Html(
  `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${ICONS[name]}"/></svg>`)

/** يرسم الباركود بخطوط حقيقية يقرأها القارئ من الشاشة. */
export const barcodeImage = bars => new Html(
  `<svg class="bars" viewBox="-9 0 113 40" preserveAspectRatio="none" shape-rendering="crispEdges" aria-hidden="true">${[...bars.matchAll(/1+/g)].map(m => `<rect x="${m.index}" width="${m[0].length}" height="40"/>`).join('')}</svg>`)

// ———————————————————————— النوافذ والرسائل ————————————————————————

let onClosed = null
export function openDialog(content, { wide = false, closed = null } = {}) {
  const dialog = $('#dialog')
  document.body.append($('#toast'))
  dialog.innerHTML = show(content)
  dialog.classList.toggle('wide', wide)
  onClosed = closed
  if (!dialog.open) dialog.showModal()
  ;(dialog.querySelector('[autofocus]') ?? dialog.querySelector('input:not([type=checkbox]), button.primary'))?.focus()
}
export const closeDialog = () => { if ($('#dialog').open) $('#dialog').close() }
export const dialogOpen = () => $('#dialog').open

export function setupDialog() {
  const dialog = $('#dialog')
  dialog.addEventListener('close', () => {
    document.body.append($('#toast'))
    dialog.innerHTML = ''
    const next = onClosed
    onClosed = null
    next?.()
  })
  dialog.addEventListener('click', e => { if (e.target === dialog) dialog.close() })
}

/** نافذة فيها عنوان ومحتوى وأزرار. */
export const sheet = (title, body, foot = '') => h`
  <header><h2>${title}</h2><button type="button" class="round" data-do="close" aria-label="إغلاق">${icon('close')}</button></header>
  <div class="body">${body}</div>
  ${foot ? h`<footer>${foot}</footer>` : ''}`

let hide = 0
export function toast(message, tone = '') {
  const el = $('#toast')
  // النافذة المفتوحة تغطي كل ما خارجها، فتظهر الرسالة داخلها
  if ($('#dialog').open) $('#dialog').append(el)
  el.textContent = message
  el.className = `show ${tone}`
  clearTimeout(hide)
  hide = setTimeout(() => { el.className = '' }, tone === 'danger' ? 5200 : 2800)
}

let audio = null
/** صوت قصير: مرتفع عند النجاح، ومنخفض عند الخطأ حتى ينتبه الصيدلي من دون النظر إلى الشاشة. */
export function beep(good) {
  try {
    audio ??= new AudioContext()
    const tone = audio.createOscillator(), volume = audio.createGain(), now = audio.currentTime
    tone.type = good ? 'sine' : 'square'
    tone.frequency.value = good ? 1320 : 196
    volume.gain.setValueAtTime(good ? 0.09 : 0.06, now)
    volume.gain.exponentialRampToValueAtTime(0.0001, now + (good ? 0.09 : 0.32))
    tone.connect(volume).connect(audio.destination)
    tone.start(now)
    tone.stop(now + 0.35)
  } catch { /* المتصفح يمنع الصوت قبل أول ضغطة */ }
}

/** يحفظ ملفاً على الحاسوب. */
export function download(blob, name) {
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = name
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 10_000)
}
