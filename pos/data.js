// أمثلة للتجربة فقط: الأسماء العلمية حقيقية، أما الأسعار والكميات وأرقام الباركود والأشخاص فليست حقيقية.

import { addDays, dayOf, ean13, newId, priceOf, readExpiry, sell } from './core.js'

// الاسم، الاسم العلمي، العبوة، السعر، الأشرطة، يحتاج وصفة، علب، أشهر حتى الانتهاء
const LIST = [
  ['باراسيتامول 500 ملغم', 'Paracetamol 500 mg', '20 حبة', 1500, 2, 0, 46, 19],
  ['إيبوبروفين 400 ملغم', 'Ibuprofen 400 mg', '20 حبة', 2500, 2, 0, 31, 14],
  ['أموكسيسيلين 500 ملغم', 'Amoxicillin 500 mg', '20 كبسولة', 5000, 2, 1, 18, 11],
  ['أموكسيسيلين شراب 250 ملغم', 'Amoxicillin 250 mg/5 ml', '100 مل', 4500, 1, 1, 9, 2],
  ['أملوديبين 5 ملغم', 'Amlodipine 5 mg', '30 حبة', 4000, 3, 1, 24, 22],
  ['أتورفاستاتين 20 ملغم', 'Atorvastatin 20 mg', '30 حبة', 8000, 3, 1, 12, 16],
  ['لوسارتان 50 ملغم', 'Losartan 50 mg', '30 حبة', 6500, 3, 1, 2, 9],
  ['أزيثرومايسين 500 ملغم', 'Azithromycin 500 mg', '3 حبات', 6000, 1, 1, 15, 13],
  ['ميتفورمين 500 ملغم', 'Metformin 500 mg', '30 حبة', 4500, 3, 1, 28, 20],
  ['إنسولين غلارجين قلم', 'Insulin glargine 100 IU/ml', 'قلم واحد', 22000, 1, 1, 5, 6],
  ['سالبوتامول بخاخ', 'Salbutamol 100 mcg', '200 جرعة', 6000, 1, 1, 8, 17],
  ['لوراتادين 10 ملغم', 'Loratadine 10 mg', '10 حبات', 2500, 1, 0, 22, 1],
  ['أوميبرازول 20 ملغم', 'Omeprazole 20 mg', '14 كبسولة', 4000, 2, 0, 17, 12],
  ['محلول إماهة فموي', 'Oral rehydration salts', '10 أكياس', 3000, 1, 0, 1, 15],
  ['باراسيتامول شراب 120 ملغم', 'Paracetamol 120 mg/5 ml', '100 مل', 2000, 1, 0, 14, 10],
  ['فيتامين د3 1000 وحدة', 'Vitamin D3 1000 IU', '60 كبسولة', 9000, 1, 0, 11, 24],
  ['فيتامين سي 1000 ملغم فوار', 'Vitamin C 1000 mg', '20 قرصاً', 5000, 1, 0, 19, 8],
  ['حديد وحمض الفوليك', 'Iron and folic acid', '30 حبة', 5500, 3, 0, 0, 0],
  ['قطرة مرطبة للعين', 'Artificial tears', '10 مل', 6000, 1, 0, 7, 5],
  ['كمامات طبية', 'Surgical masks', '50 قطعة', 3500, 1, 0, 13, 40],
]

const barcode = index => ean13(`200000001${String(index + 1).padStart(3, '0')}`)
const expiry = (day, months) => {
  const [y, m] = day.split('-').map(Number)
  const at = new Date(y, m - 1 + months, 1)
  return readExpiry(`${at.getMonth() + 1}/${at.getFullYear()}`)
}

export function sampleItems(day = dayOf()) {
  return LIST.map(([name, generic, form, price, strips, rx, amount, months], i) => {
    const cost = Math.round((price * 0.78) / 250) * 250
    const batches = amount ? [{ id: `sample-${i}-a`, units: amount * strips, expiry: expiry(day, months), cost }] : []
    // دواء له وجبتان، ودواء بقيت منه علب منتهية
    if (i === 0) batches.push({ id: `sample-${i}-b`, units: 12, expiry: expiry(day, 4), cost })
    if (i === 16) batches.push({ id: `sample-${i}-b`, units: 3, expiry: expiry(day, -1), cost })
    return { id: `sample-${i}`, name, generic, form, codes: [barcode(i)], strips, price, stripPrice: 0, rx: Boolean(rx), min: 5, batches, sample: true }
  })
}

const dose = (name, generic, amount, times, days, food = '') => ({ name, generic, dose: amount, times, days, food, given: false })

export function sampleScripts(now = Date.now()) {
  return [
    {
      id: 'sample-script-1', doctor: 'د. أحمد عبد الله', specialty: 'قلبية', patient: 'زهراء محمد', at: now - 9 * 60_000, status: 'new', sample: true,
      lines: [
        dose('أملوديبين 5 ملغم', 'Amlodipine 5 mg', 'حبة واحدة', ['8:00 ص'], 30),
        dose('أتورفاستاتين 20 ملغم', 'Atorvastatin 20 mg', 'حبة واحدة', ['10:00 م'], 30),
      ],
    },
    {
      id: 'sample-script-2', doctor: 'د. علي حسن', specialty: 'طب الأطفال', patient: 'يوسف كريم', at: now - 41 * 60_000, status: 'new', sample: true,
      lines: [
        dose('أموكسيسيلين شراب 250 ملغم', 'Amoxicillin 250 mg/5 ml', '5 مل', ['8:00 ص', '4:00 م', '11:00 م'], 7, 'بعد الأكل'),
        dose('باراسيتامول شراب 120 ملغم', 'Paracetamol 120 mg/5 ml', '5 مل', ['8:00 ص', '2:00 م', '8:00 م'], 3),
      ],
    },
  ]
}

/** مبيعات آخر أسبوع حتى لا تكون صفحة التقارير فارغة. لا تُنقص كميات المخزن. */
export function sampleSales(items, now = Date.now()) {
  let seed = 7
  const random = n => { seed = (seed * 16807) % 2147483647; return seed % n }
  const sellable = items.filter(i => i.batches.length)
  const sales = []
  let number = 1001
  for (let ago = 6; ago >= 0; ago--) {
    const day = addDays(dayOf(now), -ago)
    for (let i = 0, n = 5 + random(6); i < n; i++) {
      const at = new Date(`${day}T09:00:00`).getTime() + (i * 71 + random(40)) * 60_000
      if (at > now) break
      const picked = [...new Set(Array.from({ length: 1 + random(3) }, () => sellable[random(sellable.length)]))]
      const lines = picked.map(item => {
        const unit = item.strips > 1 && random(4) === 0 ? 'strip' : 'box'
        return { itemId: item.id, unit, qty: 1 + (random(5) === 0 ? 1 : 0), price: priceOf(item, unit) }
      })
      const stock = new Map(picked.map(i2 => [i2.id, { ...i2, batches: [{ ...i2.batches[0], units: 999 }] }]))
      const { sale } = sell({ lines, items: stock, discount: { kind: 'amount', value: 0 }, number: number++, at, day })
      sales.push({ ...sale, id: `sample-sale-${number}`, sample: true })
    }
  }
  return sales
}

export const defaults = () => ({
  name: 'صيدلية الشفاء', phone: '0770 000 0000', address: 'بغداد · الكرادة', footer: 'نتمنى لكم الصحة والعافية',
  paper: 80, nearDays: 90, sound: true, sample: true, backupAt: 0, device: newId(),
})
