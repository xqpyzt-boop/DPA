// نظام بيع الصيدلية. يعمل كله على هذا الحاسوب بلا إنترنت.

import {
  alertsOf, checkAgainst, dayOf, findByCode, guessColumns, importRows, inStock, money, newId, parseScan, priceOf, readExpiry,
  receive, refund, refunded, sameCode, search, sell, shortages, stockText, toNumber, totals,
} from './core.js'
import { defaults, sampleItems, sampleSales, sampleScripts } from './data.js'
import { listenToScanner } from './scanner.js'
import { readSheet, writeSheet } from './sheet.js'
import { openStore } from './store.js'
import { $, beep, closeDialog, dialogOpen, download, fill, openDialog, redraw, setupDialog, toast } from './ui.js'
import * as view from './views.js'

const store = await openStore()

const s = {
  view: 'sale', day: dayOf(), items: new Map(), sales: [], scripts: [], settings: defaults(), held: [],
  lines: [], discount: { kind: 'amount', value: 0 }, paid: 0, customer: '', script: null,
  find: '', filter: 'all', range: 'today', salesFind: '', shown: 100,
  temporary: store.temporary,
  // داخل عرض آخر لا يستطيع المتصفح الطباعة ولا حفظ الملفات
  framed: window.self !== window.top,
}

// ———————————————————————— الحفظ ————————————————————————

/** يغيّر البيانات في الذاكرة ثم يكتبها دفعة واحدة. */
async function save({ items = [], removed = [], sales = [], scripts = [], meta = {} }) {
  const changes = {}
  if (items.length || removed.length) changes.items = { put: items, remove: removed }
  if (sales.length) changes.sales = { put: sales }
  if (scripts.length) changes.scripts = { put: scripts }
  const keys = Object.entries(meta)
  if (keys.length) changes.meta = { put: keys.map(([key, value]) => ({ key, value })) }
  try {
    await store.write(changes)
  } catch (error) {
    toast(`لم يُحفظ التغيير: ${error?.message ?? 'مساحة الحاسوب ممتلئة'}`, 'danger')
    throw error
  }
  for (const item of items) s.items.set(item.id, item)
  for (const id of removed) s.items.delete(id)
  for (const sale of sales) {
    const at = s.sales.findIndex(x => x.id === sale.id)
    if (at >= 0) s.sales[at] = sale
    else s.sales.push(sale)
  }
  for (const script of scripts) s.scripts = [script, ...s.scripts.filter(x => x.id !== script.id)].sort((a, b) => b.at - a.at)
}
const saveSettings = change => { Object.assign(s.settings, change); return save({ meta: { settings: s.settings } }) }

/** الفاتورة المفتوحة تعود كما هي بعد انقطاع الكهرباء أو إغلاق الصفحة. */
const keepDraft = () => save({ meta: { draft: { lines: s.lines, discount: s.discount, customer: s.customer, script: s.script } } }).catch(() => {})
const setHeld = held => { s.held = held; return save({ meta: { held } }) }

async function load({ draft = true } = {}) {
  const data = await store.load()
  if (!data.meta.settings) {
    const items = sampleItems(s.day)
    await save({ items, sales: sampleSales(items), scripts: sampleScripts(), meta: { settings: s.settings } })
    return
  }
  s.items = new Map(data.items.map(i => [i.id, i]))
  s.sales = data.sales
  s.scripts = data.scripts.sort((a, b) => b.at - a.at)
  s.settings = { ...defaults(), ...data.meta.settings }
  s.held = data.meta.held ?? []
  const open = data.meta.draft
  if (draft && open) Object.assign(s, open)
  s.lines = s.lines.filter(l => s.items.has(l.itemId))
}

// ———————————————————————— الرسم ————————————————————————

const PAGES = { sale: view.salePage, scripts: view.scriptsPage, stock: view.stockPage, sales: view.salesPage, settings: view.settingsPage }

function drawFrame() {
  redraw('#top', view.frame(s))
  fill('#notice', view.notice(s))
}
function draw() {
  drawFrame()
  fill('#main', PAGES[s.view](s))
  document.body.dataset.view = s.view
  if (s.view === 'sale') { drawSale(); focusScan() }
  if (s.view === 'stock') drawStock()
  if (s.view === 'sales') drawInvoices()
  drawQuickPay()
}
const drawStock = () => redraw('#stock', view.stockPart(s))
const drawInvoices = () => redraw('#invoices', view.invoicesPart(s))
function drawSale() {
  redraw('#lines', view.linesPart(s))
  redraw('#script', view.scriptPart(s))
  redraw('#pay', view.payPart(s))
  drawQuickPay()
}
function drawTotals() {
  const sum = totals(s.lines, s.discount)
  $('#total').textContent = sum.total.toLocaleString('en-US')
  $('#totalNote').textContent = view.totalNote(s, sum)
  $('#change').textContent = view.changeText(s, sum)
  $('#paid').placeholder = sum.total.toLocaleString('en-US')
  drawQuickPay()
}
/** على شاشة الهاتف يبقى المجموع وزر البيع ظاهرين. */
function drawQuickPay() {
  const bar = $('#quick')
  bar.hidden = s.view !== 'sale' || !s.lines.length
  $('#quick b').textContent = money(totals(s.lines, s.discount).total)
}
const small = matchMedia('(max-width: 900px)')
/** على الهاتف لا نفتح لوحة المفاتيح من تلقاء أنفسنا. */
const focusScan = () => { if (!small.matches && !dialogOpen()) $('#scan')?.focus() }

function go(name) {
  Object.assign(s, { view: name, shown: 100 })
  draw()
  scrollTo(0, 0)
}

// ———————————————————————— البيع ————————————————————————

const refuse = message => { if (s.settings.sound) beep(false); toast(message, 'danger') }
const accept = () => { if (s.settings.sound) beep(true) }

function addLine(item, { expiry = '', scriptIndex } = {}) {
  const left = inStock(item, s.day)
  if (!left) return refuse(item.batches.length ? `كل ما بقي من ${item.name} منتهي الصلاحية` : `${item.name} غير موجود في المخزن`)
  const same = s.lines.findIndex(l => l.itemId === item.id && l.unit === 'box')
  const unit = left < item.strips ? 'strip' : 'box' // بقيت أشرطة أقل من علبة
  const lines = same >= 0
    ? s.lines.map((l, i) => (i === same ? { ...l, qty: l.qty + 1, expiry, scriptIndex: l.scriptIndex ?? scriptIndex, fresh: true } : { ...l, fresh: false }))
    : [...s.lines.map(l => ({ ...l, fresh: false })), { itemId: item.id, unit, qty: 1, price: priceOf(item, unit), expiry, scriptIndex, fresh: true }]
  if (shortages(lines, s.items, s.day).length) return refuse(`الموجود من ${item.name}: ${stockText(item, left)}`)
  s.lines = lines
  accept()
  changedSale()
  $('#lines li.fresh')?.scrollIntoView({ block: 'nearest' })
}

function changedSale() {
  drawSale()
  keepDraft()
}

function setLine(index, change) {
  const lines = s.lines.map((l, i) => (i === index ? { ...l, ...change, fresh: false } : l)).filter(l => l.qty > 0)
  const short = shortages(lines, s.items, s.day)
  if (short.length) {
    const item = s.items.get(short[0])
    refuse(`الموجود من ${item.name}: ${stockText(item, inStock(item, s.day))}`)
    return drawSale()
  }
  s.lines = lines
  changedSale()
}

function resetSale() {
  Object.assign(s, { lines: [], discount: { kind: 'amount', value: 0 }, paid: 0, customer: '', script: null })
  changedSale()
}

async function finishSale(printing) {
  if (!s.lines.length) return
  s.day = dayOf()
  if (s.paid && s.paid < totals(s.lines, s.discount).total) return refuse('المبلغ المستلم أقل من المجموع')
  const script = s.scripts.find(x => x.id === s.script) ?? null
  const number = s.sales.reduce((n, x) => Math.max(n, x.number), 1000) + 1
  const result = sell({ lines: s.lines, items: s.items, discount: s.discount, paid: s.paid, customer: s.customer || script?.patient || '', script, number, at: Date.now(), day: s.day })
  if (result.error) return refuse(result.error)
  const scripts = script ? [{ ...script, status: 'done', sale: number, lines: script.lines.map((l, i) => ({ ...l, given: s.lines.some(x => x.scriptIndex === i) })) }] : []
  await save({ items: result.items, sales: [result.sale], scripts, meta: { draft: null } })
  Object.assign(s, { lines: [], discount: { kind: 'amount', value: 0 }, paid: 0, customer: '', script: null })
  draw()
  accept()
  const change = result.sale.paid - result.sale.total
  toast(`تم البيع، وصل ${number}${change > 0 ? `. الباقي للزبون ${money(change)}` : ''}`, 'ok')
  if (printing) printReceipt(result.sale)
}

function printReceipt(sale) {
  if (s.framed) return openDialog(view.receiptDialog(s, sale), { closed: focusScan })
  printPaper(view.receipt(s, sale))
}
function printPaper(paper) {
  fill('#paper', paper)
  window.print()
  focusScan()
}

// ———————————————————————— المسح ————————————————————————

let afterItem = '' // ما نفعله بعد حفظ دواء جديد: نضيفه إلى الفاتورة أو نستلم منه
function onScan(text) {
  const scan = parseScan(text), item = findByCode([...s.items.values()], scan.code)
  const codes = $('#codes')
  if (codes) { // نافذة الدواء مفتوحة: المسح يضيف الباركود
    const list = codes.value.split(/\s+/).filter(Boolean)
    if (!list.some(c => sameCode(c, scan.code))) codes.value = [...list, scan.code].join(' ')
    return accept()
  }
  if ($('#receiveFind') || $('#receiveForm')) {
    if (item) { accept(); return openDialog(view.receiveDialog(item, scan)) }
    afterItem = 'receive'
    return openDialog(view.itemDialog(null, { code: scan.code }))
  }
  if (dialogOpen()) closeDialog()
  if (s.view === 'stock') {
    if (item) { accept(); return openDialog(view.itemDialog(item), { wide: true }) }
    return openDialog(view.itemDialog(null, { code: scan.code }), { wide: true })
  }
  if (s.view !== 'sale') go('sale')
  if (!item) {
    if (s.settings.sound) beep(false)
    return openDialog(view.unknownCode(scan.code), { closed: focusScan })
  }
  if (scan.expiry && scan.expiry < s.day) return refuse(`لا تبعها: هذه العلبة انتهت صلاحيتها ${scan.expiry}`)
  scanned(item, scan)
}

function scanned(item, scan = {}) {
  const script = s.scripts.find(x => x.id === s.script)
  if (!script) return addLine(item, { expiry: scan.expiry })
  const { kind, index } = checkAgainst(script, item)
  if (kind === 'match') return addLine(item, { expiry: scan.expiry, scriptIndex: index })
  if (s.settings.sound) beep(false)
  openDialog(view.mismatch(item, script, kind, index), { closed: focusScan })
}

let found = [], active = 0
function suggest(query) {
  found = query.trim().length >= 2 ? search([...s.items.values()], query, 7) : []
  active = 0
  drawSuggestions()
}
const drawSuggestions = () => fill('#suggest', view.suggestions(s, found, active))

// ———————————————————————— المخزن ————————————————————————

const field = (form, name) => String(new FormData(form).get(name) ?? '').trim()

async function saveItem(form) {
  const old = s.items.get(form.dataset.id), size = Math.max(1, toNumber(field(form, 'strips')) || 1)
  const codes = field(form, 'codes').split(/\s+/).filter(Boolean)
  const taken = codes.map(c => findByCode([...s.items.values()].filter(i => i.id !== old?.id), c)).find(Boolean)
  if (taken) return refuse(`هذا الباركود مسجّل للدواء ${taken.name}`)
  const batches = []
  for (const row of form.querySelectorAll('#batches li')) {
    const value = start => row.querySelector(`[name^=${start}]`).value.trim()
    const units = toNumber(value('full')) * size + (size > 1 ? toNumber(value('rest')) : 0)
    const expiry = readExpiry(value('expiry'))
    if (value('expiry') && !expiry) { row.querySelector('[name^=expiry]').focus(); return refuse('اكتب تاريخ الانتهاء هكذا: 03/2028') }
    if (!units) continue
    const before = old?.batches.find(b => b.id === row.dataset.batch)
    // التاريخ يُعرض شهراً وسنة، فلا نفقد اليوم إذا لم يتغيّر
    batches.push({ id: before?.id ?? newId(), units, expiry: before && before.expiry.slice(0, 7) === expiry.slice(0, 7) ? before.expiry : expiry, cost: toNumber(value('cost')) })
  }
  const item = {
    id: old?.id ?? newId(), name: field(form, 'name'), generic: field(form, 'generic'), form: field(form, 'form'), codes, strips: size,
    price: toNumber(field(form, 'price')), stripPrice: toNumber(field(form, 'stripPrice')), rx: form.elements.rx.checked, min: toNumber(field(form, 'min')), batches,
  }
  if (!item.price) { form.elements.price.focus(); return refuse('اكتب سعر البيع') }
  await save({ items: [item] })
  // السعر الجديد يظهر في الفاتورة المفتوحة أيضاً
  s.lines = s.lines.map(l => (l.itemId === item.id ? { ...l, unit: item.strips > 1 ? l.unit : 'box', price: priceOf(item, item.strips > 1 ? l.unit : 'box') } : l))
  const next = afterItem
  afterItem = ''
  closeDialog()
  toast(old ? 'حُفظ التعديل' : `أُضيف ${item.name}`, 'ok')
  if (next === 'receive') return openDialog(view.receiveDialog(item))
  if (next === 'sale') { go('sale'); return scanned(item) }
  draw()
}

let table = null
async function readImport(file) {
  if (!file) return
  try {
    const rows = await readSheet(await file.arrayBuffer())
    if (rows.length < 2) throw new Error('الملف فارغ أو فيه سطر واحد فقط')
    // بعض البرامج تكتب عنوان التقرير فوق الجدول، فنبحث عن سطر العناوين الحقيقي
    const at = rows.slice(0, 15).findIndex(r => { const m = guessColumns(r); return m.name >= 0 && Object.values(m).filter(i => i >= 0).length >= 2 })
    const header = rows[Math.max(at, 0)]
    table = { header, rows: rows.slice(Math.max(at, 0) + 1), map: guessColumns(header) }
    openDialog(view.importMap(table.header, table.rows, table.map), { wide: true })
  } catch (error) {
    refuse(error.message || 'تعذرت قراءة الملف')
  }
}

const fileName = title => `${title} ${s.day}`
async function exportStock() {
  const rows = [['اسم الدواء', 'الاسم العلمي', 'الباركود', 'سعر البيع', 'أشرطة العلبة', 'الكمية (علب)', 'تاريخ الانتهاء', 'سعر الشراء']]
  for (const item of s.items.values()) {
    for (const b of item.batches.length ? item.batches : [{ units: 0, expiry: '', cost: 0 }]) {
      rows.push([item.name, item.generic, item.codes[0] ?? '', item.price, item.strips, Math.round((b.units / item.strips) * 100) / 100, b.expiry, b.cost])
    }
  }
  download(writeSheet(rows, [34, 30, 18, 12, 12, 14, 16, 12]), `${fileName('المخزن')}.xlsx`)
}
function exportSales() {
  const rows = [['رقم الوصل', 'التاريخ', 'الزبون', 'الأدوية', 'الخصم', 'المجموع', 'المرتجع', 'الصافي']]
  for (const x of view.salesIn(s, s.range)) {
    rows.push([x.number, `${dayOf(x.at)} ${view.clock(x.at)}`, x.customer, x.lines.map(l => `${l.name} (${view.amountOf(l)})`).join('، '), x.discount, x.total, refunded(x), x.total - refunded(x)])
  }
  download(writeSheet(rows, [11, 22, 20, 60, 10, 12, 12, 12]), `${fileName('المبيعات')}.xlsx`)
}

const shortItems = () => [...s.items.values()].filter(i => alertsOf(i, s.day, s.settings.nearDays).low).sort((a, b) => inStock(a, s.day) - inStock(b, s.day))

async function backup() {
  const data = { app: 'pharmacy-pos', version: 1, at: Date.now(), items: [...s.items.values()], sales: s.sales, scripts: s.scripts, settings: s.settings, held: s.held }
  download(new Blob([JSON.stringify(data)], { type: 'application/json' }), `${fileName('نسخة الصيدلية')}.json`)
  await saveSettings({ backupAt: Date.now() })
  draw()
}
async function restore(file) {
  try {
    const data = JSON.parse(await file.text())
    if (data.app !== 'pharmacy-pos' || !Array.isArray(data.items) || !Array.isArray(data.sales)) throw new Error()
    await store.clear()
    Object.assign(s, { items: new Map(), sales: [], scripts: [], lines: [] })
    await save({ items: data.items, sales: data.sales, scripts: data.scripts ?? [], meta: { settings: { ...defaults(), ...data.settings }, held: data.held ?? [], draft: null } })
    await load()
    draw()
    toast('عادت النسخة كاملة', 'ok')
  } catch {
    refuse('هذا ليس ملف نسخة احتياطية من هذا النظام')
  }
}
async function wipe(settings) {
  await store.clear()
  Object.assign(s, { items: new Map(), sales: [], scripts: [], held: [], lines: [], script: null, settings: { ...defaults(), sample: false, name: '', phone: '', address: '', ...settings } })
  await save({ meta: { settings: s.settings, held: [], draft: null } })
}

// ———————————————————————— الأزرار ————————————————————————

const actions = {
  go: d => go(d.view),
  close: () => closeDialog(),
  pick: d => { clearScan(); scanned(s.items.get(d.id)) },
  tryScan: d => onScan(d.code),
  addAnyway: d => { closeDialog(); addLine(s.items.get(d.id)) },
  unit: d => {
    const line = s.lines[d.i], item = s.items.get(line.itemId)
    setLine(Number(d.i), { unit: d.unit, price: priceOf(item, d.unit) })
  },
  more: d => setLine(Number(d.i), { qty: s.lines[d.i].qty + 1 }),
  less: d => setLine(Number(d.i), { qty: s.lines[d.i].qty - 1 }),
  removeLine: d => setLine(Number(d.i), { qty: 0 }),
  discountKind: d => { s.discount = { ...s.discount, kind: d.kind }; changedSale() },
  cash: d => { s.paid = Number(d.n); drawSale() },
  sellPrint: () => finishSale(true),
  sellOnly: () => finishSale(false),
  async hold() {
    if (!s.lines.length) return
    await setHeld([...s.held, { id: newId(), at: Date.now(), lines: s.lines, discount: s.discount, customer: s.customer, script: s.script }])
    resetSale()
    toast('عُلّقت الفاتورة', 'ok')
  },
  async resume(d) {
    const one = s.held.find(x => x.id === d.id)
    const rest = s.held.filter(x => x !== one)
    if (s.lines.length) rest.push({ id: newId(), at: Date.now(), lines: s.lines, discount: s.discount, customer: s.customer, script: s.script })
    Object.assign(s, { lines: one.lines.filter(l => s.items.has(l.itemId)), discount: one.discount, customer: one.customer, script: one.script, paid: 0 })
    await setHeld(rest)
    changedSale()
  },
  emptyLines: () => resetSale(),
  detachScript: () => { s.script = null; s.lines = s.lines.map(({ scriptIndex, ...l }) => l); changedSale() },
  dispense: d => { Object.assign(s, { script: d.id, lines: [], paid: 0, customer: '' }); go('sale'); keepDraft() },
  newWithCode: d => { afterItem = 'sale'; openDialog(view.itemDialog(null, { code: d.code }), { wide: true, closed: focusScan }) },
  linkCode: d => { openDialog(view.linkDialog(s, d.code), { closed: focusScan }); fill('#linkList', view.linkList(s, '', d.code)) },
  async linkTo(d) {
    const item = s.items.get(d.id)
    await save({ items: [{ ...item, codes: [...item.codes, d.code] }] })
    closeDialog()
    scanned(s.items.get(d.id))
  },
  filter: d => { Object.assign(s, { filter: d.id, shown: 100 }); drawStock() },
  range: d => { Object.assign(s, { range: d.id, shown: 100 }); drawInvoices() },
  showMore: () => { s.shown += 200; if (s.view === 'stock') drawStock(); else drawInvoices() },
  newItem: () => openDialog(view.itemDialog(null), { wide: true }),
  editItem: d => openDialog(view.itemDialog(s.items.get(d.id)), { wide: true }),
  addBatch: () => {
    const size = Math.max(1, toNumber($('#itemForm').elements.strips.value) || 1)
    $('#batches').insertAdjacentHTML('beforeend', view.batchHtml(null, size, Date.now()))
    $('#batches li:last-child input').focus()
  },
  removeBatch: (d, el) => el.closest('li').remove(),
  deleteItem: d => openDialog(view.confirmDialog('حذف الدواء؟', `يُحذف ${s.items.get(d.id).name} وكمياته من المخزن. الفواتير القديمة تبقى كما هي.`, 'حذف', 'deleteNow', d.id)),
  async deleteNow(d) {
    s.lines = s.lines.filter(l => l.itemId !== d.id)
    await save({ removed: [d.id] })
    closeDialog()
    draw()
  },
  receive: () => { openDialog(view.receiveDialog(null)); fill('#receiveList', view.receiveList(s, '')) },
  receiveItem: d => openDialog(view.receiveDialog(s.items.get(d.id))),
  import: () => openDialog(view.importStart()),
  exportStock,
  exportSales,
  shortList: () => openDialog(view.shortDialog(s, shortItems())),
  async copyShort() {
    const box = $('#shortText')
    try { await navigator.clipboard.writeText(box.value) } catch { box.select(); document.execCommand('copy') }
    closeDialog()
    toast('نُسخت القائمة', 'ok')
  },
  openSale: d => openDialog(view.saleDialog(s, s.sales.find(x => x.id === d.id))),
  reprint: d => { const sale = s.sales.find(x => x.id === d.id); if (!s.framed) closeDialog(); printReceipt(sale) },
  printDay: () => printPaper(view.daySummary(s)),
  backup,
  startReal: () => openDialog(view.startDialog()),
  wipe: () => openDialog(view.confirmDialog('حذف كل البيانات؟', 'تُحذف الأدوية والفواتير كلها من هذا الحاسوب، ولا يمكن التراجع. احفظ نسخة احتياطية أولاً.', 'احذف كل شيء', 'wipeNow')),
  async wipeNow() { await wipe({}); closeDialog(); go('stock') },
}

const submits = {
  scanBox() {
    const text = $('#scan').value.trim()
    if (!text) return
    const chosen = found[active]
    clearScan()
    if (/^[\d()\]]{6,}/.test(text.replace(/\s/g, ''))) return onScan(text)
    if (chosen) scanned(chosen)
    else refuse(`لا يوجد دواء باسم «${text}»`)
  },
  saveItem,
  async saveReceipt(form) {
    const item = s.items.get(form.dataset.id), amount = toNumber(field(form, 'amount')), expiry = readExpiry(field(form, 'expiry'))
    if (!amount) return refuse('اكتب عدد العلب')
    if (!expiry) return refuse('اكتب تاريخ الانتهاء هكذا: 03/2028')
    if (expiry < s.day) return refuse('هذه البضاعة منتهية الصلاحية')
    const next = receive({ ...item, price: toNumber(field(form, 'price')) || item.price }, { units: amount * item.strips, expiry, cost: toNumber(field(form, 'cost')) })
    await save({ items: [next] })
    toast(`${item.name}: صار عندك ${stockText(next, inStock(next, s.day))}`, 'ok')
    actions.receive()
    drawFrame()
    if (s.view === 'stock') drawStock()
  },
  async importNow(form) {
    readMap(form)
    if (table.map.name < 0) return refuse('اختر عمود اسم الدواء')
    const result = importRows(table.rows, table.map, [...s.items.values()])
    await save({ items: result.items })
    table = null
    closeDialog()
    draw()
    toast(view.importResult(result), 'ok')
  },
  async refund(form) {
    const sale = s.sales.find(x => x.id === form.dataset.id)
    const result = refund(sale, s.items, sale.lines.map((_, i) => toNumber(field(form, `q${i}`))), Date.now())
    if (result.error) return refuse(result.error)
    await save({ items: result.items, sales: [result.sale] })
    closeDialog()
    draw()
    toast(`أعد إلى الزبون ${money(result.amount)}`, 'ok')
  },
  async saveSettings(form) {
    await saveSettings({
      name: field(form, 'name'), phone: field(form, 'phone'), address: field(form, 'address'), footer: field(form, 'footer'),
      paper: Number(field(form, 'paper')), nearDays: toNumber(field(form, 'nearDays')) || 90, sound: form.elements.sound.checked,
    })
    draw()
    toast('حُفظت الإعدادات', 'ok')
  },
  async startNow(form) {
    await wipe({ name: field(form, 'name'), phone: field(form, 'phone') })
    closeDialog()
    go('stock')
  },
}

const readMap = form => { for (const select of form.querySelectorAll('select')) table.map[select.name] = Number(select.value) }
const clearScan = () => { const el = $('#scan'); if (el) el.value = ''; suggest('') }

const inputs = {
  scan: el => suggest(el.value),
  discount: el => { s.discount = { ...s.discount, value: toNumber(el.value) }; drawTotals(); keepDraft() },
  paid: el => { s.paid = toNumber(el.value); drawTotals() },
  customer: el => { s.customer = el.value; keepDraft() },
  find: el => { Object.assign(s, { find: el.value, shown: 100 }); drawStock() },
  salesFind: el => { Object.assign(s, { salesFind: el.value, shown: 100 }); drawInvoices() },
  linkFind: el => fill('#linkList', view.linkList(s, el.value, el.dataset.code)),
  receiveFind: el => fill('#receiveList', view.receiveList(s, el.value)),
  strips: el => { for (const box of document.querySelectorAll('.restField')) box.hidden = toNumber(el.value) < 2 },
}
const changes = {
  qty: el => setLine(Number(el.dataset.i), { qty: toNumber(el.value) }),
  importFile: el => readImport(el.files[0]),
  importMap: el => { readMap(el.form); fill('#preview', view.importPreview(table.rows, table.map)) },
  restore: el => el.files[0] && restore(el.files[0]),
}

document.addEventListener('click', event => {
  const el = event.target.closest('[data-do]')
  if (el && !el.disabled) actions[el.dataset.do]?.(el.dataset, el)
})
document.addEventListener('submit', event => {
  event.preventDefault()
  submits[event.target.dataset.submit]?.(event.target)
})
document.addEventListener('input', event => {
  const el = event.target
  if (el.id === 'scan') inputs.scan(el)
  else inputs[el.dataset.input]?.(el)
})
document.addEventListener('change', event => {
  changes[event.target.dataset.change]?.(event.target)
})
document.addEventListener('dragover', event => { if ($('#drop')) event.preventDefault() })
document.addEventListener('drop', event => {
  if (!$('#drop')) return
  event.preventDefault()
  readImport(event.dataTransfer.files[0])
})

listenToScanner(onScan)

const KEYS = { F2: () => { if (s.view !== 'sale') go('sale'); $('#scan').focus(); $('#scan').select() }, F4: actions.hold, F8: actions.sellOnly, F9: actions.sellPrint }
document.addEventListener('keydown', event => {
  if (KEYS[event.key] && !event.repeat) {
    event.preventDefault()
    if (event.key === 'F2' || (s.view === 'sale' && !dialogOpen())) KEYS[event.key]()
  }
  if (event.target.id !== 'scan' || !found.length) return
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault()
    active = (active + (event.key === 'ArrowDown' ? 1 : found.length - 1)) % found.length
    drawSuggestions()
  }
  if (event.key === 'Escape') clearScan()
})

store.listen(async () => { await load({ draft: false }); if (!dialogOpen()) draw() })
setInterval(() => {
  const day = dayOf()
  if (day !== s.day) { s.day = day; if (!dialogOpen()) draw() } else drawFrame()
}, 30_000)

setupDialog()
await load()
draw()
document.documentElement.dataset.ready = 'yes'
