import test from 'node:test'
import assert from 'node:assert/strict'
import * as pos from '../core.js'

const DAY = '2026-12-24'
const batch = (units, expiry = '', cost = 0) => ({ id: `${units}-${expiry}`, units, expiry, cost })
const drug = (over = {}) => ({
  id: 'a', name: 'أموكسيسيلين 500 ملغم', generic: 'Amoxicillin 500 mg', form: '', codes: ['6281234567890'], strips: 2,
  price: 5000, stripPrice: 0, rx: true, min: 2, batches: [batch(10, '2027-06-30', 3000), batch(4, '2027-01-31', 2800)], ...over,
})
const itemsOf = (...list) => new Map(list.map(i => [i.id, i]))
const line = (item, unit, qty) => ({ itemId: item.id, unit, qty, price: pos.priceOf(item, unit) })
const selling = (lines, items, over = {}) => pos.sell({ lines, items, discount: { kind: 'amount', value: 0 }, number: 1, at: Date.parse('2026-12-24T10:00'), day: DAY, ...over })

test('الأرقام تُقرأ بأي كتابة', () => {
  assert.equal(pos.toNumber('١٬٥٠٠ د.ع'), 1500)
  assert.equal(pos.toNumber('1,250'), 1250)
  assert.equal(pos.toNumber(''), 0)
  assert.equal(pos.toNumber('-5'), 5)
  assert.equal(pos.boxes(2), 'علبتان')
  assert.equal(pos.boxes(11), '11 علبة')
  assert.equal(pos.strips(3), '3 أشرطة')
})

test('تاريخ الانتهاء يُقرأ كما يُكتب على العلب', () => {
  const cases = {
    '03/2027': '2027-03-31', '3-27': '2027-03-31', '2027/03': '2027-03-31', '2027-02': '2027-02-28',
    '15/03/2027': '2027-03-15', '2027-03-15': '2027-03-15', '٠٣/٢٠٢٧': '2027-03-31', '31/02/2027': '', '13/2027': '', نص: '', '': '',
  }
  for (const [input, expected] of Object.entries(cases)) assert.equal(pos.readExpiry(input), expected, input)
  assert.equal(pos.readExpiry(46477), '2027-03-31')
  assert.equal(pos.showExpiry('2027-03-31'), '03/2027')
})

test('الباركود المخطط ورمز DataMatrix', () => {
  assert.deepEqual(pos.parseScan('6281234567890'), { code: '6281234567890', expiry: '', lot: '' })
  assert.equal(pos.parseScan(']E06281234567890').code, '6281234567890')
  const gs1 = ']d20106281234567890172703311' + '0LOT7\x1d21SN99'
  assert.deepEqual(pos.parseScan(gs1), { code: '06281234567890', expiry: '2027-03-31', lot: 'LOT7' })
  // اليوم 00 يعني نهاية الشهر
  assert.equal(pos.parseScan('(01)06281234567890(17)270300(10)A1').expiry, '2027-03-31')
  // قارئ يحذف الفاصل بعد الرقم التسلسلي
  assert.equal(pos.parseScan('010628123456789021SER12317270331' + '10B2').expiry, '2027-03-31')
  assert.ok(pos.sameCode('06281234567890', '6281234567890'))
  assert.ok(!pos.sameCode('', ''))
  assert.equal(pos.findByCode([drug()], pos.parseScan(gs1).code).id, 'a')
})

test('رسم الباركود مطابق للمعيار', () => {
  assert.equal(pos.ean13('400638133393'), '4006381333931')
  const bars = pos.ean13Bars('4006381333931')
  assert.equal(bars.length, 95)
  assert.equal(bars, '10100011010100111010111101111010001001011001101010100001010000101000010111010010000101100110101')
})

test('البحث يتحمّل اختلاف الكتابة', () => {
  const list = [drug(), drug({ id: 'b', name: 'أملوديبين 5 ملغم', generic: 'Amlodipine 5 mg', codes: ['1'] })]
  assert.deepEqual(pos.search(list, 'ام').map(i => i.id), ['b', 'a'])
  assert.deepEqual(pos.search(list, 'اموكسيسلين').map(i => i.id), ['a'])
  assert.deepEqual(pos.search(list, 'amlo').map(i => i.id), ['b'])
  assert.deepEqual(pos.search(list, 'كرسي'), [])
})

test('السعر والكمية بالعلبة وبالشريط', () => {
  const item = drug({ price: 1500 })
  assert.equal(pos.priceOf(item, 'box'), 1500)
  assert.equal(pos.priceOf(item, 'strip'), 750)
  assert.equal(pos.priceOf(drug({ price: 2500, strips: 3 }), 'strip'), 1000) // 833 تُقرَّب إلى أعلى
  assert.equal(pos.priceOf(drug({ stripPrice: 600 }), 'strip'), 600)
  assert.equal(pos.inStock(item, DAY), 14)
  assert.equal(pos.stockText(item, 14), '7 علب')
  assert.equal(pos.stockText(item, 5), 'علبتان وشريط واحد')
  assert.equal(pos.stockText(item, 0), 'نفد')
})

test('يُباع الأقرب انتهاءً أولاً، والمنتهي لا يُباع', () => {
  const { item, taken } = pos.take(drug(), 6, DAY)
  assert.deepEqual(taken.map(t => [t.expiry, t.units]), [['2027-01-31', 4], ['2027-06-30', 2]])
  assert.deepEqual(item.batches.map(b => [b.expiry, b.units]), [['2027-06-30', 8]])
  const old = drug({ batches: [batch(10, '2026-11-30')] })
  assert.equal(pos.inStock(old, DAY), 0)
  assert.equal(pos.expiredUnits(old, DAY), 10)
  assert.equal(pos.take(old, 1, DAY), null)
  // آخر يوم في الشهر ما زال صالحاً
  assert.equal(pos.inStock(drug({ batches: [batch(1, DAY)] }), DAY), 1)
})

test('البيع يحسب المجموع وينقص الكمية ولا يغيّر الأصل', () => {
  const item = drug(), items = itemsOf(item)
  const lines = [line(item, 'box', 2), line(item, 'strip', 1)]
  const { sale, items: changed } = selling(lines, items, { discount: { kind: 'percent', value: 10 }, paid: 15000 })
  assert.equal(sale.subtotal, 12500)
  assert.equal(sale.total, 11250)
  assert.equal(sale.discount, 1250)
  assert.equal(pos.inStock(changed[0], DAY), 9)
  assert.equal(pos.inStock(item, DAY), 14)
  assert.match(selling([line(item, 'box', 8)], items).error, /لا تكفي/)
  // 7 علب بالضبط هي كل الموجود، ومعها شريط واحد أكثر من الموجود
  assert.ok(selling([line(item, 'box', 7)], items).sale)
  assert.deepEqual(pos.shortages([line(item, 'box', 7), line(item, 'strip', 1)], items, DAY), ['a'])
  assert.ok(selling([], items).error)
})

test('الإرجاع يعيد المبلغ بعد الخصم والكمية إلى وجبتها', () => {
  const item = drug(), items = itemsOf(item)
  const sold = selling([line(item, 'box', 3)], items, { discount: { kind: 'amount', value: 1500 } })
  const after = itemsOf(...sold.items)
  assert.equal(sold.sale.total, 13500)
  const one = pos.refund(sold.sale, after, [1], 1)
  assert.equal(one.amount, 4500)
  assert.equal(pos.inStock(one.items[0], DAY), 10)
  // عاد من الوجبة الأبعد انتهاءً
  assert.equal(one.items[0].batches.find(b => b.expiry === '2027-06-30').units, 10)
  const rest = pos.refund(one.sale, itemsOf(...one.items), [2], 2)
  assert.equal(pos.refunded(rest.sale), 13500)
  assert.equal(pos.inStock(rest.items[0], DAY), 14)
  assert.deepEqual(rest.items[0].batches.map(b => b.units).sort((a, b) => a - b), [4, 10])
  assert.ok(pos.refund(rest.sale, after, [1], 3).error)
})

test('التقرير يطرح المرتجع والخصم من الربح', () => {
  const item = drug({ batches: [batch(20, '2027-06-30', 3000)] })
  const sold = selling([line(item, 'box', 2)], itemsOf(item), { discount: { kind: 'amount', value: 1000 } })
  const all = pos.report([sold.sale])
  assert.deepEqual([all.net, all.profit, all.uncosted], [9000, 3000, 0])
  const back = pos.refund(sold.sale, itemsOf(...sold.items), [1], 5).sale
  const half = pos.report([back])
  assert.deepEqual([half.net, half.profit], [4500, 1500])
  assert.equal(pos.lastDays([sold.sale], DAY).at(-1).net, 9000)
  const unknown = selling([line(item, 'box', 1)], itemsOf(drug({ batches: [batch(4, '2027-06-30')] })))
  assert.equal(pos.report([unknown.sale]).uncosted, 1)
})

test('تنبيهات النقص وقرب الانتهاء', () => {
  const at = (batches, min = 2) => pos.alertsOf(drug({ batches, min }), DAY, 90)
  assert.deepEqual(at([batch(3, '2027-01-31')]), { low: true, near: true, expired: false })
  assert.deepEqual(at([batch(20, '2028-01-31'), batch(1, '2026-01-31')]), { low: false, near: false, expired: true })
  assert.equal(at([], 0).low, true)
})

test('مطابقة العلبة مع وصفة الطبيب', () => {
  const script = { lines: [{ name: 'أموكسيسيلين 500 ملغم', generic: 'Amoxicillin 500 mg' }, { name: 'أملوديبين 5 ملغم', generic: 'Amlodipine 5 mg' }] }
  assert.deepEqual(pos.checkAgainst(script, drug()), { kind: 'match', index: 0 })
  assert.deepEqual(pos.checkAgainst(script, drug({ name: 'أموكسيل 500', generic: 'amoxicillin 500mg' })), { kind: 'match', index: 0 })
  assert.deepEqual(pos.checkAgainst(script, drug({ name: 'شراب', generic: 'Amoxicillin 250 mg/5 ml' })), { kind: 'strength', index: 0 })
  assert.deepEqual(pos.checkAgainst(script, drug({ name: 'لوسارتان', generic: 'Losartan 50 mg' })), { kind: 'none', index: -1 })
})
