// قراءة ملفات Excel و CSV وكتابتها، بلا مكتبات خارجية وبلا إنترنت.

const text = bytes => new TextDecoder().decode(bytes)
const u16 = (v, at) => v.getUint16(at, true)
const u32 = (v, at) => v.getUint32(at, true)

/** ملف xlsx هو ملف zip فيه صفحات XML. */
async function unzip(buffer) {
  const view = new DataView(buffer)
  let end = buffer.byteLength - 22
  while (end >= 0 && u32(view, end) !== 0x06054b50) end--
  if (end < 0) throw new Error('الملف ليس بصيغة Excel الحديثة')
  const files = new Map()
  let at = u32(view, end + 16)
  for (let i = u16(view, end + 10); i > 0; i--) {
    const method = u16(view, at + 10), size = u32(view, at + 20)
    const nameLength = u16(view, at + 28), start = u32(view, at + 42)
    const name = text(new Uint8Array(buffer, at + 46, nameLength))
    const body = start + 30 + u16(view, start + 26) + u16(view, start + 28)
    files.set(name, async () => {
      const data = new Uint8Array(buffer, body, size)
      if (method === 0) return text(data)
      const stream = new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate-raw'))
      return text(new Uint8Array(await new Response(stream).arrayBuffer()))
    })
    at += 46 + nameLength + u16(view, at + 30) + u16(view, at + 32)
  }
  return files
}

const ENTITIES = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'" }
const decode = s => s.replace(/&(?:#x([\da-f]+)|#(\d+)|(\w+));/gi, (all, hex, dec, name) =>
  hex ? String.fromCodePoint(parseInt(hex, 16)) : dec ? String.fromCodePoint(Number(dec)) : ENTITIES[name] ?? all)
const inner = xml => [...xml.replace(/<rPh[\s\S]*?<\/rPh>/g, '').matchAll(/<t(?:\s[^>]*)?>([\s\S]*?)<\/t>/g)].map(m => decode(m[1])).join('')
const column = ref => [...ref.replace(/\d/g, '')].reduce((n, c) => n * 26 + c.charCodeAt(0) - 64, 0) - 1

async function readXlsx(buffer) {
  const files = await unzip(buffer)
  const read = async name => (files.has(name) ? files.get(name)() : '')
  const book = await read('xl/workbook.xml')
  const links = await read('xl/_rels/workbook.xml.rels')
  const first = book.match(/<sheet\s[^>]*r:id="([^"]+)"/)?.[1]
  const link = [...links.matchAll(/<Relationship\s[^>]*>/g)].map(m => m[0]).find(l => l.includes(`Id="${first}"`))
  const target = link?.match(/Target="([^"]+)"/)?.[1] ?? 'worksheets/sheet1.xml'
  const sheet = await read(target.startsWith('/') ? target.slice(1) : `xl/${target}`)
  const shared = [...(await read('xl/sharedStrings.xml')).matchAll(/<si>([\s\S]*?)<\/si>/g)].map(m => inner(m[1]))
  const rows = []
  for (const [, body] of sheet.matchAll(/<row[^>]*?(?:\/>|>([\s\S]*?)<\/row>)/g)) {
    const row = []
    for (const [, attributes, content = ''] of (body ?? '').matchAll(/<c\s([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g)) {
      const at = column(attributes.match(/r="([A-Z]+)\d+"/)?.[1] ?? '') // الخلايا الفارغة لا تُكتب في الملف
      const type = attributes.match(/t="(\w+)"/)?.[1]
      const value = content.match(/<v>([\s\S]*?)<\/v>/)?.[1]
      const place = at >= 0 ? at : row.length
      if (type === 's') row[place] = shared[Number(value)] ?? ''
      else if (type === 'inlineStr') row[place] = inner(content)
      else if (type === 'str' || type === 'b' || type === 'e') row[place] = decode(value ?? '')
      else row[place] = value === undefined ? '' : Number(value)
    }
    rows.push(Array.from(row, c => c ?? ''))
  }
  return rows
}

function readCsv(buffer) {
  let source
  try {
    source = new TextDecoder('utf-8', { fatal: true }).decode(buffer)
  } catch {
    // نسخ Excel العربية القديمة تحفظ CSV بهذا الترميز
    source = new TextDecoder('windows-1256').decode(buffer)
  }
  source = source.replace(/^\ufeff/, '')
  const line = source.split(/\r?\n/, 1)[0]
  const mark = [',', ';', '\t'].sort((a, b) => line.split(b).length - line.split(a).length)[0]
  const rows = [[]]
  let cell = '', quoted = false
  for (let i = 0; i < source.length; i++) {
    const c = source[i]
    if (quoted) {
      if (c !== '"') cell += c
      else if (source[i + 1] === '"') { cell += '"'; i++ } else quoted = false
    } else if (c === '"' && !cell) quoted = true
    else if (c === mark) { rows.at(-1).push(cell); cell = '' }
    else if (c === '\n') { rows.at(-1).push(cell.replace(/\r$/, '')); cell = ''; rows.push([]) }
    else cell += c
  }
  if (cell || rows.at(-1).length) rows.at(-1).push(cell)
  return rows
}

/** يعيد أسطر أول صفحة في الملف. */
export async function readSheet(buffer) {
  const head = new Uint8Array(buffer, 0, Math.min(4, buffer.byteLength))
  if (head[0] === 0xd0 && head[1] === 0xcf) throw new Error('هذا ملف Excel قديم (xls). احفظه بصيغة xlsx ثم جرّب مرة أخرى.')
  const rows = head[0] === 0x50 && head[1] === 0x4b ? await readXlsx(buffer) : readCsv(buffer)
  return rows.filter(row => row.some(c => String(c).trim() !== ''))
}

// ———————————————————————— الكتابة ————————————————————————

const CRC = Uint32Array.from({ length: 256 }, (_, n) => {
  for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ (n >>> 1) : n >>> 1
  return n >>> 0
})
const crc32 = bytes => {
  let c = 0xffffffff
  for (const b of bytes) c = CRC[(c ^ b) & 255] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

function zip(entries) {
  const parts = [], central = []
  let offset = 0
  for (const [name, content] of entries) {
    const path = new TextEncoder().encode(name), data = new TextEncoder().encode(content)
    const common = [20, 0x0800, 0, 0, 0x21]
    const local = new DataView(new ArrayBuffer(30))
    local.setUint32(0, 0x04034b50, true)
    common.forEach((v, i) => local.setUint16(4 + i * 2, v, true))
    local.setUint32(14, crc32(data), true)
    local.setUint32(18, data.length, true)
    local.setUint32(22, data.length, true)
    local.setUint16(26, path.length, true)
    parts.push(new Uint8Array(local.buffer), path, data)
    const entry = new DataView(new ArrayBuffer(46))
    entry.setUint32(0, 0x02014b50, true)
    entry.setUint16(4, 20, true)
    common.forEach((v, i) => entry.setUint16(6 + i * 2, v, true))
    entry.setUint32(16, crc32(data), true)
    entry.setUint32(20, data.length, true)
    entry.setUint32(24, data.length, true)
    entry.setUint16(28, path.length, true)
    entry.setUint32(42, offset, true)
    central.push(new Uint8Array(entry.buffer), path)
    offset += 30 + path.length + data.length
  }
  const size = central.reduce((n, p) => n + p.length, 0)
  const end = new DataView(new ArrayBuffer(22))
  end.setUint32(0, 0x06054b50, true)
  end.setUint16(8, entries.length, true)
  end.setUint16(10, entries.length, true)
  end.setUint32(12, size, true)
  end.setUint32(16, offset, true)
  return [...parts, ...central, new Uint8Array(end.buffer)]
}

const escape = s => String(s).replace(/[&<>"]/g, c => `&${{ '&': 'amp', '<': 'lt', '>': 'gt', '"': 'quot' }[c]};`).replace(/[\x00-\x08\x0b\x0c\x0e-\x1f]/g, '')
const letter = n => (n >= 26 ? letter(Math.floor(n / 26) - 1) : '') + String.fromCharCode(65 + (n % 26))

/** يكتب ملف xlsx. الباركود يُمرَّر نصاً حتى لا يحوّله Excel إلى 6.29E+12. */
export function writeSheet(rows, widths = []) {
  const cells = rows.map((row, r) => `<row r="${r + 1}">${row.map((value, c) => {
    const ref = `${letter(c)}${r + 1}`
    return typeof value === 'number'
      ? `<c r="${ref}"><v>${value}</v></c>`
      : `<c r="${ref}" t="inlineStr"><is><t xml:space="preserve">${escape(value ?? '')}</t></is></c>`
  }).join('')}</row>`).join('')
  const cols = widths.length ? `<cols>${widths.map((w, i) => `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`).join('')}</cols>` : ''
  const head = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
  const office = 'http://schemas.openxmlformats.org'
  const parts = zip([
    ['[Content_Types].xml', `${head}<Types xmlns="${office}/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>`],
    ['_rels/.rels', `${head}<Relationships xmlns="${office}/package/2006/relationships"><Relationship Id="rId1" Type="${office}/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>`],
    ['xl/workbook.xml', `${head}<workbook xmlns="${office}/spreadsheetml/2006/main" xmlns:r="${office}/officeDocument/2006/relationships"><sheets><sheet name="Pharmacy" sheetId="1" r:id="rId1"/></sheets></workbook>`],
    ['xl/_rels/workbook.xml.rels', `${head}<Relationships xmlns="${office}/package/2006/relationships"><Relationship Id="rId1" Type="${office}/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>`],
    ['xl/worksheets/sheet1.xml', `${head}<worksheet xmlns="${office}/spreadsheetml/2006/main"><sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>${cols}<sheetData>${cells}</sheetData></worksheet>`],
  ])
  return new Blob(parts, { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
}
