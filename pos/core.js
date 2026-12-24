// قواعد نظام البيع: الباركود والمخزون والأسعار والفواتير والتقارير.
// لا يعتمد هذا الملف على المتصفح، فيُختبر وحده بالأمر node --test داخل المجلد pos

/** أصغر ورقة نقدية متداولة، وإليها تُقرَّب الأسعار المحسوبة. */
export const STEP = 250

// ———————————————————————— النص والأرقام ————————————————————————

/** يحوّل الأرقام العربية والفارسية إلى 0-9. */
export const digits = text => String(text ?? '')
  .replace(/[٠-٩]/g, c => c.charCodeAt(0) - 0x660)
  .replace(/[۰-۹]/g, c => c.charCodeAt(0) - 0x6f0)

/** يقرأ عدداً صحيحاً موجباً مكتوباً بأي شكل: 1,500 أو ١٥٠٠ أو «1500 د.ع». */
export function toNumber(value) {
  if (typeof value === 'number') return Number.isFinite(value) ? Math.max(0, Math.round(value)) : 0
  const clean = digits(value).replace(/[,،٬\s]/g, '').match(/\d+(?:[.٫]\d+)?/)
  return clean ? Math.round(Number(clean[0].replace('٫', '.'))) : 0
}

export const formatNumber = n => Math.round(n).toLocaleString('en-US')
export const money = n => `${formatNumber(n)} د.ع`

/** العدد مع المعدود بصيغته الصحيحة: علبة واحدة، علبتان، 3 علب، 11 علبة. */
export function count(n, one, two, few, many) {
  const rest = n % 100
  if (n === 1) return one
  if (n === 2) return two
  if (rest >= 3 && rest <= 10) return `${formatNumber(n)} ${few}`
  return `${formatNumber(n)} ${many}`
}
export const boxes = n => count(n, 'علبة واحدة', 'علبتان', 'علب', 'علبة')
export const strips = n => count(n, 'شريط واحد', 'شريطان', 'أشرطة', 'شريطاً')
export const invoicesOf = n => count(n, 'فاتورة واحدة', 'فاتورتان', 'فواتير', 'فاتورة')
export const rowsOf = n => count(n, 'سطر واحد', 'سطران', 'أسطر', 'سطراً')
export const medicines = n => count(n, 'دواء واحد', 'دواءان', 'أدوية', 'دواءً')

const LETTERS = { أ: 'ا', إ: 'ا', آ: 'ا', ٱ: 'ا', ى: 'ي', ئ: 'ي', ی: 'ي', ؤ: 'و', ة: 'ه', گ: 'ك', ک: 'ك', چ: 'ج', پ: 'ب', ڤ: 'ف' }

/** يوحّد الكتابة: الهمزات والتاء المربوطة والتشكيل و«ال» التعريف. */
export function normalize(text) {
  return digits(text).toLowerCase()
    .replace(/[\u064b-\u0652\u0670\u0640]/g, '')
    .replace(/[أإآٱىئیؤةگکچپڤ]/g, c => LETTERS[c])
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim().split(' ')
    .map(word => (word.length > 4 && word.startsWith('ال') ? word.slice(2) : word))
    .join(' ')
}

function distance(a, b) {
  let row = Array.from({ length: b.length + 1 }, (_, i) => i)
  for (let i = 1; i <= a.length; i++) {
    const next = [i]
    for (let j = 1; j <= b.length; j++) {
      next[j] = Math.min(row[j] + 1, next[j - 1] + 1, row[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1))
    }
    row = next
  }
  return row[b.length]
}

function wordScore(part, word) {
  if (word.startsWith(part)) return 0
  if (part.length >= 3 && word.includes(part)) return 1
  const allowed = part.length >= 7 ? 2 : part.length >= 4 ? 1 : 0
  if (!allowed) return null
  const gap = Math.min(distance(part, word), distance(part, word.slice(0, part.length)))
  return gap <= allowed ? 1 + gap : null
}

/** كلما قل الرقم كانت النتيجة أقرب، و null تعني لا تطابق. */
export function score(query, ...fields) {
  const wanted = normalize(query).split(' ').filter(Boolean)
  if (!wanted.length) return 0
  const words = fields.flatMap(f => normalize(f).split(' ')).filter(Boolean)
  let total = 0
  for (const part of wanted) {
    let best = null
    for (const word of words) {
      const s = wordScore(part, word)
      if (s !== null && (best === null || s < best)) best = s
      if (best === 0) break
    }
    if (best === null) return null
    total += best
  }
  return total
}

export function search(items, query, limit = Infinity) {
  if (!normalize(query)) return items.slice(0, limit)
  return items
    .map(item => [score(query, item.name, item.generic, item.codes.join(' ')), item])
    .filter(([s]) => s !== null)
    .sort((a, b) => a[0] - b[0] || a[1].name.localeCompare(b[1].name, 'ar'))
    .slice(0, limit)
    .map(([, item]) => item)
}

// ———————————————————————— التواريخ ————————————————————————

const pad = n => String(n).padStart(2, '0')
/** تاريخ اليوم بتوقيت الجهاز: 2026-12-24 */
export const dayOf = (time = Date.now()) => {
  const d = new Date(time)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
export const addDays = (day, n) => {
  const [y, m, d] = day.split('-').map(Number)
  return dayOf(new Date(y, m - 1, d + n).getTime())
}
export const daysUntil = (from, to) => Math.round((Date.parse(to) - Date.parse(from)) / 86_400_000)
const monthEnd = (y, m) => `${y}-${pad(m)}-${pad(new Date(y, m, 0).getDate())}`

/**
 * يقرأ تاريخ الانتهاء كما يُكتب على العلب أو في ملفات Excel.
 * إذا كُتب الشهر والسنة فقط، يبقى الدواء صالحاً حتى آخر يوم في الشهر.
 */
export function readExpiry(value) {
  if (value === null || value === undefined || value === '') return ''
  // Excel يحفظ التاريخ عدداً من الأيام يبدأ من 1900
  if (typeof value === 'number' && value > 20_000 && value < 80_000) {
    return new Date(Math.round((value - 25_569) * 86_400_000)).toISOString().slice(0, 10)
  }
  const text = digits(value).trim()
  if (/^\d{5}$/.test(text)) return readExpiry(Number(text))
  const parts = text.split(/[^\d]+/).filter(Boolean).map(Number)
  const year = y => (y < 100 ? 2000 + y : y)
  let y, m, d
  if (parts.length === 2) [m, y] = parts[0] > 31 ? [parts[1], parts[0]] : parts
  else if (parts.length >= 3) [y, m, d] = parts[0] > 31 ? parts : [parts[2], parts[1], parts[0]]
  else return ''
  y = year(y)
  if (!(m >= 1 && m <= 12) || y < 2000 || y > 2100) return ''
  if (!d) return monthEnd(y, m)
  return d > new Date(y, m, 0).getDate() ? '' : `${y}-${pad(m)}-${pad(d)}`
}
/** 03/2027 */
export const showExpiry = day => (day ? `${day.slice(5, 7)}/${day.slice(0, 4)}` : 'غير مسجّل')

// ———————————————————————— الباركود ————————————————————————

/** يزيل ما يضيفه القارئ قبل الرقم مثل ]E0، والمسافات. */
const cleanCode = text => digits(text).trim().replace(/^\][A-Za-z]\d/, '').replace(/ /g, '')
const bare = code => (/^\d+$/.test(code) ? code.replace(/^0+/, '') : code.toLowerCase())
export const sameCode = (a, b) => Boolean(a) && bare(cleanCode(a)) === bare(cleanCode(b))

/**
 * يقرأ ما أرسله القارئ. رمز DataMatrix على علب الأدوية الحديثة (معيار GS1) يحمل
 * رقم المنتج وتاريخ الانتهاء ورقم الوجبة، أما الباركود المخطط فيحمل رقم المنتج فقط.
 */
export function parseScan(text) {
  const raw = cleanCode(text)
  const code = raw.replace(/[()]/g, '')
  let rest = code.replace(/^\x1d/, '')
  if (!/^01\d{14}(\x1d|$|1[01357]|21)/.test(rest)) return { code: raw, expiry: '', lot: '' }
  const found = { code: rest.slice(2, 16), expiry: '', lot: '' }
  const hasSeparator = rest.includes('\x1d')
  rest = rest.slice(16)
  const date = six => {
    const [y, m, d] = [2000 + Number(six.slice(0, 2)), Number(six.slice(2, 4)), Number(six.slice(4, 6))]
    return m < 1 || m > 12 ? '' : d ? `${y}-${pad(m)}-${pad(d)}` : monthEnd(y, m)
  }
  while (rest) {
    if (rest[0] === '\x1d') { rest = rest.slice(1); continue }
    const id = rest.slice(0, 2)
    if (['11', '13', '15', '17'].includes(id) && /^\d{8}/.test(rest)) {
      if (id === '17') found.expiry = date(rest.slice(2, 8))
      rest = rest.slice(8)
    } else if (id === '10' || id === '21') {
      let value = rest.slice(2).split('\x1d')[0]
      // بعض القارئات تحذف الفاصل، فنبحث عن تاريخ الانتهاء داخل ما بقي
      const hidden = !hasSeparator && !found.expiry && value.match(/17(\d{2}(?:0[1-9]|1[0-2])[0-3]\d)(?=10|21|$)/)
      if (hidden) {
        found.expiry = date(hidden[1])
        value = value.slice(0, hidden.index)
      }
      if (id === '10') found.lot = value
      rest = hidden ? '' : rest.slice(2 + value.length)
    } else break
  }
  return found
}

export const findByCode = (items, code) => items.find(item => item.codes.some(c => sameCode(c, code)))

/** يكمل رقم EAN-13 بخانة التحقق. */
export function ean13(twelve) {
  const sum = [...twelve].reduce((s, c, i) => s + Number(c) * (i % 2 ? 3 : 1), 0)
  return twelve + ((10 - (sum % 10)) % 10)
}

/** خطوط الباركود (0 و1) لرسمه على الشاشة بحيث يقرأه القارئ فعلاً. */
export function ean13Bars(code) {
  const L = ['0001101', '0011001', '0010011', '0111101', '0100011', '0110001', '0101111', '0111011', '0110111', '0001011']
  const parity = ['LLLLLL', 'LLGLGG', 'LLGGLG', 'LLGGGL', 'LGLLGG', 'LGGLLG', 'LGGGLL', 'LGLGLG', 'LGLGGL', 'LGGLGL'][code[0]]
  const flip = s => s.replace(/./g, b => 1 - b)
  const G = s => [...flip(s)].reverse().join('')
  const left = [...code.slice(1, 7)].map((d, i) => (parity[i] === 'L' ? L[d] : G(L[d]))).join('')
  const right = [...code.slice(7)].map(d => flip(L[d])).join('')
  return `101${left}01010${right}101`
}

// ———————————————————————— المخزون ————————————————————————
// الدواء: { id, name, generic, form, codes[], strips, price, stripPrice, rx, min, batches[] }
// الوجبة: { id, units, expiry, cost }، والوحدة (units) شريط إذا كانت العلبة تُجزّأ، وإلا فعلبة.

export const newId = () => (globalThis.crypto?.randomUUID?.() ?? `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`)
export const roundUp = (n, step = STEP) => Math.ceil(n / step) * step
export const roundTo = (n, step = STEP) => Math.round(n / step) * step

export const unitsIn = (item, unit) => (unit === 'box' ? item.strips : 1)
export const priceOf = (item, unit) =>
  (unit === 'box' ? item.price : item.stripPrice || roundUp(item.price / item.strips))

const usable = (batch, day) => batch.units > 0 && !(batch.expiry && batch.expiry < day)
export const inStock = (item, day) => item.batches.reduce((n, b) => n + (usable(b, day) ? b.units : 0), 0)
export const expiredUnits = (item, day) => item.batches.reduce((n, b) => n + (b.units > 0 && !usable(b, day) ? b.units : 0), 0)
export const nearestExpiry = (item, day) =>
  item.batches.filter(b => usable(b, day) && b.expiry).map(b => b.expiry).sort()[0] ?? ''

/** 12 علبة و3 أشرطة */
export function stockText(item, units) {
  if (!units) return 'نفد'
  if (item.strips === 1) return boxes(units)
  const full = Math.floor(units / item.strips), rest = units % item.strips
  return [full && boxes(full), rest && strips(rest)].filter(Boolean).join(' و')
}

/** يأخذ من الوجبة الأقرب انتهاءً أولاً، ولا يبيع منتهي الصلاحية أبداً. يعيد null إذا لم تكفِ الكمية. */
export function take(item, units, day) {
  if (units <= 0 || units > inStock(item, day)) return null
  const order = item.batches.filter(b => usable(b, day)).sort((a, b) => (a.expiry || '9999').localeCompare(b.expiry || '9999'))
  const taken = []
  let left = units
  for (const batch of order) {
    if (!left) break
    const n = Math.min(left, batch.units)
    taken.push({ batchId: batch.id, units: n, expiry: batch.expiry, cost: batch.cost })
    left -= n
  }
  const used = new Map(taken.map(t => [t.batchId, t.units]))
  const batches = item.batches.map(b => (used.has(b.id) ? { ...b, units: b.units - used.get(b.id) } : b)).filter(b => b.units > 0)
  return { item: { ...item, batches }, taken }
}

export function putBack(item, taken) {
  const batches = item.batches.map(b => ({ ...b }))
  for (const t of taken) {
    const batch = batches.find(b => b.id === t.batchId)
    if (batch) batch.units += t.units
    else batches.push({ id: t.batchId, units: t.units, expiry: t.expiry, cost: t.cost })
  }
  return { ...item, batches }
}

export function receive(item, { units, expiry = '', cost = 0 }) {
  const same = item.batches.find(b => b.expiry === expiry && b.cost === cost)
  const batches = same
    ? item.batches.map(b => (b === same ? { ...b, units: b.units + units } : b))
    : [...item.batches, { id: newId(), units, expiry, cost }]
  return { ...item, batches }
}

export function alertsOf(item, day, nearDays) {
  const left = inStock(item, day), near = nearestExpiry(item, day)
  return {
    low: left === 0 || left < item.min * item.strips,
    near: Boolean(near) && daysUntil(day, near) <= nearDays,
    expired: expiredUnits(item, day) > 0,
  }
}

// ———————————————————————— الفاتورة ————————————————————————

/** discount: { kind: 'amount' | 'percent', value } */
export function totals(lines, discount = { kind: 'amount', value: 0 }) {
  const subtotal = lines.reduce((n, l) => n + l.price * l.qty, 0)
  const cut = discount.kind === 'percent'
    ? subtotal - roundTo(subtotal * (1 - Math.min(discount.value, 100) / 100))
    : Math.min(discount.value, subtotal)
  return { subtotal, discount: cut, total: subtotal - cut }
}

/** ما يطلبه الزبون من كل دواء بالوحدة الصغرى، حتى لو تكرر بالعلبة وبالشريط. */
const unitsWanted = (lines, items) => {
  const wanted = new Map()
  for (const line of lines) {
    const item = items.get(line.itemId)
    if (item) wanted.set(item.id, (wanted.get(item.id) ?? 0) + line.qty * unitsIn(item, line.unit))
  }
  return wanted
}

/** الأدوية التي طُلب منها أكثر من الموجود. */
export function shortages(lines, items, day) {
  return [...unitsWanted(lines, items)]
    .filter(([id, units]) => units > inStock(items.get(id), day))
    .map(([id]) => id)
}

/** يعيد البيع والأدوية التي تغيّرت كميتها، أو { error }. لا يغيّر شيئاً مما أُعطي له. */
export function sell({ lines, items, discount, paid = 0, customer = '', script = null, number, at, day }) {
  if (!lines.length) return { error: 'الفاتورة فارغة' }
  const short = shortages(lines, items, day)
  if (short.length) return { error: `الكمية لا تكفي: ${items.get(short[0]).name}` }
  const changed = new Map()
  const sold = lines.map(line => {
    const item = changed.get(line.itemId) ?? items.get(line.itemId)
    const { item: rest, taken } = take(item, line.qty * unitsIn(item, line.unit), day)
    changed.set(item.id, rest)
    return { itemId: item.id, name: item.name, strips: item.strips, unit: line.unit, qty: line.qty, price: line.price, taken, returned: 0 }
  })
  const sum = totals(lines, discount)
  const sale = {
    id: newId(), number, at, lines: sold, ...sum, paid: paid || sum.total, customer,
    scriptId: script?.id ?? null, refunds: [],
  }
  return { sale, items: [...changed.values()] }
}

export const refunded = sale => sale.refunds.reduce((n, r) => n + r.amount, 0)

/** quantities: عدد ما أُعيد من كل سطر. المبلغ المعاد يراعي الخصم الذي أُعطي في الفاتورة. */
export function refund(sale, items, quantities, at) {
  const back = sale.lines.map((line, i) => Math.min(quantities[i] ?? 0, line.qty - line.returned))
  if (!back.some(Boolean)) return { error: 'حدّد ما أعاده الزبون' }
  const lines = sale.lines.map((line, i) => ({ ...line, returned: line.returned + back[i] }))
  const everything = lines.every(l => l.returned === l.qty)
  const ratio = sale.subtotal ? sale.total / sale.subtotal : 0
  const amount = everything
    ? sale.total - refunded(sale)
    : Math.min(roundTo(back.reduce((n, q, i) => n + q * sale.lines[i].price, 0) * ratio), sale.total - refunded(sale))
  const changed = new Map()
  sale.lines.forEach((line, i) => {
    if (!back[i]) return
    const item = changed.get(line.itemId) ?? items.get(line.itemId)
    if (!item) return // حُذف الدواء من المخزن بعد البيع
    changed.set(item.id, putBack(item, returnedBatches(line, back[i])))
  })
  return { sale: { ...sale, lines, refunds: [...sale.refunds, { at, amount }] }, items: [...changed.values()], amount }
}

/** يحدد من أي وجبة تعود الكمية: الأبعد انتهاءً أولاً، عكس ترتيب البيع. */
function returnedBatches(line, qty) {
  const size = line.unit === 'box' ? line.strips : 1
  let skip = line.returned * size, left = qty * size
  const result = []
  for (const t of [...line.taken].reverse()) {
    const free = Math.max(0, t.units - skip)
    skip = Math.max(0, skip - t.units)
    const n = Math.min(free, left)
    if (n) result.push({ ...t, units: n })
    left -= n
  }
  return result
}

// ———————————————————————— التقارير ————————————————————————

const lineCost = line => {
  const size = line.unit === 'box' ? line.strips : 1
  const kept = (line.qty - line.returned) * size
  const units = line.taken.reduce((n, t) => n + t.units, 0)
  const cost = line.taken.reduce((n, t) => n + (t.cost / line.strips) * t.units, 0)
  return line.taken.every(t => t.cost > 0) && units ? (cost / units) * kept : null
}

export function report(sales) {
  const result = { gross: 0, refunds: 0, net: 0, invoices: sales.length, profit: 0, uncosted: 0, top: [] }
  const byItem = new Map()
  for (const sale of sales) {
    result.gross += sale.total
    result.refunds += refunded(sale)
    const ratio = sale.subtotal ? sale.total / sale.subtotal : 0
    for (const line of sale.lines) {
      const qty = line.qty - line.returned
      if (!qty) continue
      const income = qty * line.price * ratio, cost = lineCost(line)
      if (cost === null) result.uncosted += 1
      else result.profit += income - cost
      const row = byItem.get(line.itemId) ?? { name: line.name, income: 0 }
      row.income += income
      byItem.set(line.itemId, row)
    }
  }
  result.net = result.gross - result.refunds
  result.top = [...byItem.values()].sort((a, b) => b.income - a.income).slice(0, 5)
  return result
}

/** صافي كل يوم من آخر سبعة أيام. */
export function lastDays(sales, day, days = 7) {
  const rows = Array.from({ length: days }, (_, i) => ({ day: addDays(day, i - days + 1), net: 0 }))
  const index = new Map(rows.map(r => [r.day, r]))
  for (const sale of sales) {
    const row = index.get(dayOf(sale.at))
    if (row) row.net += sale.total - refunded(sale)
  }
  return rows
}

// ———————————————————————— وصفة الطبيب ————————————————————————

const substance = generic => normalize(generic).replace(/\d.*$/, '').trim()
const strength = generic => (digits(generic).toLowerCase().match(/\d.*$/)?.[0] ?? '').replace(/\s/g, '')

/**
 * يقارن العلبة الممسوحة بالوصفة.
 * match: السطر المطابق. strength: الدواء نفسه بتركيز آخر. none: ليس في الوصفة.
 */
export function checkAgainst(script, item) {
  const sameName = l => normalize(l.name) === normalize(item.name)
  const exact = script.lines.findIndex(l =>
    sameName(l) || (l.generic && item.generic && substance(l.generic) === substance(item.generic) && strength(l.generic) === strength(item.generic)))
  if (exact >= 0) return { kind: 'match', index: exact }
  const close = script.lines.findIndex(l => l.generic && item.generic && substance(l.generic) === substance(item.generic))
  return close >= 0 ? { kind: 'strength', index: close } : { kind: 'none', index: -1 }
}

// ———————————————————————— الاستيراد من ملف ————————————————————————

export const COLUMNS = {
  name: { label: 'اسم الدواء', find: /^(?!.*(علمي|تجاري?ه|scientific|generic)).*(اسم|الماد|الدواء|الصنف|name|item|product|description)/i },
  code: { label: 'الباركود', find: /بار ?كود|barcode|رمز|كود|code|ean|gtin/i },
  price: { label: 'سعر البيع', find: /بيع|sale|sell|retail|^(?!.*(شراء|كلف|cost|buy|purchase)).*(سعر|price)/i },
  units: { label: 'الكمية (علب)', find: /كمي|رصيد|عدد|مخزون|qty|quantity|stock|balance/i },
  expiry: { label: 'تاريخ الانتهاء', find: /انتهاء|صلاحي|نفاذ|اكسباير|exp/i },
  cost: { label: 'سعر الشراء', find: /شراء|كلف|تكلف|cost|buy|purchase/i },
  generic: { label: 'الاسم العلمي', find: /علمي|تركيب|scientific|generic|active/i },
  strips: { label: 'أشرطة العلبة', find: /شريط|اشرط|أشرط|strip/i },
}

/** يخمّن أي عمود في الملف يحمل كل معلومة، ويصححه المستخدم إذا أخطأ. */
export function guessColumns(header) {
  const used = new Set(), map = {}
  for (const key of ['expiry', 'cost', 'code', 'units', 'strips', 'generic', 'price', 'name']) {
    const at = header.findIndex((h, i) => !used.has(i) && COLUMNS[key].find.test(String(h ?? '')))
    map[key] = at
    if (at >= 0) used.add(at)
  }
  return map
}

/** يضيف أسطر الملف إلى المخزن. الدواء الموجود بالباركود أو الاسم نفسه يُحدَّث ولا يتكرر. */
export function importRows(rows, map, items) {
  const all = new Map(items.map(i => [i.id, i]))
  const result = { added: 0, updated: 0, skipped: 0, items: [] }
  const byName = new Map(items.map(i => [normalize(i.name), i.id]))
  const byCode = new Map(items.flatMap(i => i.codes.map(c => [bare(cleanCode(c)), i.id])))
  const changed = new Set()
  const cell = (row, key) => (map[key] >= 0 ? row[map[key]] : undefined)
  for (const row of rows) {
    const name = String(cell(row, 'name') ?? '').trim()
    if (!name) { if (row.some(c => String(c ?? '').trim())) result.skipped += 1; continue }
    const code = cleanCode(cell(row, 'code') ?? '')
    const id = (code && byCode.get(bare(code))) || byName.get(normalize(name))
    const old = id && all.get(id)
    const size = toNumber(cell(row, 'strips')) || old?.strips || 1
    let item = old
      ? { ...old, price: toNumber(cell(row, 'price')) || old.price, codes: code && !old.codes.some(c => sameCode(c, code)) ? [...old.codes, code] : old.codes }
      : {
          id: newId(), name, generic: String(cell(row, 'generic') ?? '').trim(), form: '', codes: code ? [code] : [],
          strips: size, price: toNumber(cell(row, 'price')), stripPrice: 0, rx: false, min: 0, batches: [],
        }
    const amount = toNumber(cell(row, 'units'))
    if (amount) item = receive(item, { units: amount * item.strips, expiry: readExpiry(cell(row, 'expiry')), cost: toNumber(cell(row, 'cost')) })
    all.set(item.id, item)
    byName.set(normalize(name), item.id)
    if (code) byCode.set(bare(code), item.id)
    changed.add(item.id)
    result[old ? 'updated' : 'added'] += 1
  }
  result.items = [...changed].map(id => all.get(id))
  return result
}
