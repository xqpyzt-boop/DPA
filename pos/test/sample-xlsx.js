// ملف صغير بالبنية التي يحفظها Excel: نصوص مشتركة، وتواريخ محفوظة كأرقام، وصفحات مضغوطة، وأسطر وخلايا فارغة.
import { deflateRawSync } from 'node:zlib'
import { pathToFileURL } from 'node:url'

const ROWS = [
  ['ت', 'اسم المادة', 'الاسم العلمي', 'الباركود', 'سعر الشراء', 'سعر البيع', 'الكمية', 'تاريخ الانتهاء', 'عدد الأشرطة'],
  [1, 'بنادول 500', 'Paracetamol 500 mg', '6281234567890', 1000, 1500, 12, 46477, 2], // 46477 هو 31 آذار 2027
  [2, 'بروفين 400', 'Ibuprofen 400 mg', 6291000000007, 2000, 2500, '٨', '05/2027'],
  [],
  [3, '', '', '123', 1, 1, 1],
  [4, 'بنادول 500', '', '6281234567890', 1100, 1750, 5, '2028-01', 2],
]

function sheets() {
  const shared = []
  const cell = (value, row, column) => {
    if (value === '') return ''
    const at = `r="${'ABCDEFGHI'[column]}${row + 1}"`
    if (typeof value === 'number') return `<c ${at}${value === 46477 ? ' s="1"' : ''}><v>${value}</v></c>`
    if (!shared.includes(value)) shared.push(value)
    return `<c ${at} t="s"><v>${shared.indexOf(value)}</v></c>`
  }
  const line = (row, i) => (row.length ? `<row r="${i + 1}" spans="1:9">${row.map((v, c) => cell(v, i, c)).join('')}</row>` : `<row r="${i + 1}"/>`)
  const body = ROWS.map(line).join('')
  // الكلمة الملونة داخل الخلية يحفظها Excel مقسومة إلى أجزاء
  const text = s => (s === 'اسم المادة' ? '<r><t xml:space="preserve">اسم </t></r><r><rPr><b/></rPr><t>المادة</t></r>' : `<t>${s}</t>`)
  const main = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main'
  const links = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'
  return {
    'xl/workbook.xml': `<workbook xmlns="${main}" xmlns:r="${links}"><sheets><sheet name="الأدوية" sheetId="1" r:id="rId1"/></sheets></workbook>`,
    'xl/_rels/workbook.xml.rels': `<Relationships><Relationship Id="rId1" Type="${links}/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="${links}/sharedStrings" Target="sharedStrings.xml"/></Relationships>`,
    'xl/worksheets/sheet1.xml': `<worksheet xmlns="${main}"><dimension ref="A1:I6"/><sheetData>${body}</sheetData></worksheet>`,
    'xl/sharedStrings.xml': `<sst xmlns="${main}" uniqueCount="${shared.length}">${shared.map(s => `<si>${text(s)}</si>`).join('')}</sst>`,
  }
}

function crc32(bytes) {
  let crc = -1
  for (const byte of bytes) {
    crc ^= byte
    for (let bit = 0; bit < 8; bit++) crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0)
  }
  return (crc ^ -1) >>> 0
}

/** ملف xlsx كامل على شكل Buffer. */
export function sampleXlsx() {
  const files = [], index = []
  let offset = 0
  for (const [name, content] of Object.entries(sheets())) {
    const path = Buffer.from(name), data = Buffer.from(content), packed = deflateRawSync(data)
    const facts = Buffer.alloc(26) // ما يتكرر في رأس الملف وفي الفهرس
    facts.writeUInt16LE(20, 0)
    facts.writeUInt16LE(8, 4)
    facts.writeUInt32LE(crc32(data), 10)
    facts.writeUInt32LE(packed.length, 14)
    facts.writeUInt32LE(data.length, 18)
    facts.writeUInt16LE(path.length, 22)
    const place = Buffer.alloc(14)
    place.writeUInt32LE(offset, 10)
    index.push(Buffer.from([0x50, 0x4b, 1, 2, 20, 0]), facts, place, path)
    const file = Buffer.concat([Buffer.from([0x50, 0x4b, 3, 4]), facts, path, packed])
    files.push(file)
    offset += file.length
  }
  const list = Buffer.concat(index), end = Buffer.alloc(22)
  end.writeUInt32LE(0x06054b50, 0)
  end.writeUInt16LE(files.length, 8)
  end.writeUInt16LE(files.length, 10)
  end.writeUInt32LE(list.length, 12)
  end.writeUInt32LE(offset, 16)
  return Buffer.concat([...files, list, end])
}

// node pos/test/sample-xlsx.js > drugs.xlsx
if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) process.stdout.write(sampleXlsx())
