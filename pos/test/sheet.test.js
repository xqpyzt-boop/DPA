import test from 'node:test'
import assert from 'node:assert/strict'
import { readSheet, writeSheet } from '../sheet.js'
import { guessColumns, importRows, inStock } from '../core.js'
import { sampleXlsx } from './sample-xlsx.js'

const bytes = text => { const b = Buffer.from(text); return b.buffer.slice(b.byteOffset, b.byteOffset + b.length) }
const excel = () => { const b = sampleXlsx(); return b.buffer.slice(b.byteOffset, b.byteOffset + b.length) }

test('استيراد ملف Excel', async () => {
  const [header, ...rows] = await readSheet(excel())
  const map = guessColumns(header)
  assert.deepEqual(map, { expiry: 7, cost: 4, code: 3, units: 6, strips: 8, generic: 2, price: 5, name: 1 })
  const result = importRows(rows, map, [])
  assert.deepEqual([result.added, result.updated, result.skipped], [2, 1, 1])
  const panadol = result.items.find(i => i.name === 'بنادول 500')
  assert.deepEqual(panadol.codes, ['6281234567890'])
  assert.equal(panadol.price, 1750)
  assert.equal(inStock(panadol, '2026-12-24'), 34)
  assert.deepEqual(panadol.batches.map(b => [b.units, b.expiry, b.cost]), [[24, '2027-03-31', 1000], [10, '2028-01-31', 1100]])
  const brufen = result.items.find(i => i.name === 'بروفين 400')
  assert.deepEqual([brufen.codes[0], inStock(brufen, '2026-12-24'), brufen.batches[0].expiry], ['6291000000007', 8, '2027-05-31'])
})

test('ما نكتبه نقرؤه كما هو، والباركود يبقى نصاً', async () => {
  const rows = [['الاسم', 'الباركود', 'السعر'], ['دواء <أ> & "ب"', '0628123456789', 1500]]
  assert.deepEqual(await readSheet(await writeSheet(rows, [30, 18, 10]).arrayBuffer()), rows)
})

test('ملفات CSV بالفاصلة المنقوطة والترميز العربي القديم', async () => {
  assert.deepEqual(await readSheet(bytes('\ufeffاسم;سعر\r\n"بنا;دول ""500""";1500\r\n\r\n')), [['اسم', 'سعر'], ['بنا;دول "500"', '1500']])
  const old = Uint8Array.from([0xc7, 0xd3, 0xe3, 0x2c, 0xd3, 0xda, 0xd1, 0x0a, 0x61, 0x2c, 0x31]).buffer
  assert.deepEqual(await readSheet(old), [['اسم', 'سعر'], ['a', '1']])
})

test('ملف xls القديم يعطي رسالة واضحة', async () => {
  await assert.rejects(readSheet(Uint8Array.from([0xd0, 0xcf, 0x11, 0xe0, 0, 0]).buffer), /xlsx/)
})
