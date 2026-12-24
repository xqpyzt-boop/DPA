// شكل كل صفحة. الدوال هنا ترسم فقط، والتغيير كله في app.js.

import {
  COLUMNS, addDays, alertsOf, boxes, dayOf, daysUntil, ean13Bars, expiredUnits, formatNumber, inStock, invoicesOf, lastDays, medicines, money,
  nearestExpiry, priceOf, readExpiry, refunded, report, rowsOf, search, showExpiry, stockText, strips, totals,
} from './core.js'
import { barcodeImage, h, icon, sheet } from './ui.js'

const MONTHS = ['كانون الثاني', 'شباط', 'آذار', 'نيسان', 'أيار', 'حزيران', 'تموز', 'آب', 'أيلول', 'تشرين الأول', 'تشرين الثاني', 'كانون الأول']
const WEEK = ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت']
export const longDay = day => {
  const date = new Date(`${day}T12:00`)
  return `${WEEK[date.getDay()]} ${date.getDate()} ${MONTHS[date.getMonth()]}`
}
export const clock = at => {
  const d = new Date(at), hour = d.getHours()
  return `${hour % 12 || 12}:${String(d.getMinutes()).padStart(2, '0')} ${hour < 12 ? 'ص' : 'م'}`
}
const when = (at, day) => (dayOf(at) === day ? `اليوم ${clock(at)}` : `${longDay(dayOf(at))} ${clock(at)}`)
export const amountOf = line => (line.unit === 'strip' ? strips(line.qty) : boxes(line.qty))
const plain = n => (n ? n : '')

const expiryBadge = (item, day, nearDays) => {
  const near = nearestExpiry(item, day)
  if (!near) return expiredUnits(item, day) ? h`<span class="badge danger">منتهي الصلاحية</span>` : h`<span class="faint">بلا تاريخ</span>`
  const soon = daysUntil(day, near) <= nearDays
  return h`<span class="${soon ? 'badge warn' : ''}">${showExpiry(near)}</span>`
}

// ———————————————————————— الإطار ————————————————————————

export const VIEWS = [['sale', 'البيع', 'cart'], ['scripts', 'الوصفات', 'script'], ['stock', 'المخزن', 'box'], ['sales', 'المبيعات', 'chart'], ['settings', 'الإعدادات', 'settings']]

export function frame(s) {
  const attention = [...s.items.values()].filter(i => { const a = alertsOf(i, s.day, s.settings.nearDays); return a.low || a.near || a.expired }).length
  const dots = { scripts: s.scripts.filter(x => x.status === 'new').length, stock: attention }
  return h`
    <div class="brand"><span class="logo">${icon('logo', 24)}</span><strong>${s.settings.name || 'صيدليتي'}</strong></div>
    <nav aria-label="الصفحات">${VIEWS.map(([id, label, image]) => h`
      <button type="button" data-do="go" data-view="${id}" data-k="nav-${id}" ${s.view === id ? h`aria-current="page"` : ''}>
        ${icon(image)}<span>${label}</span>${dots[id] ? h`<i>${dots[id]}</i>` : ''}
      </button>`)}</nav>
    <time>${longDay(s.day)}<b>${clock(Date.now())}</b></time>`
}

export const notice = s => (s.temporary
  ? h`<p class="notice danger">${icon('alert')}<span>هذا المتصفح لا يسمح بالحفظ، فتضيع البيانات عند إغلاق الصفحة. افتح النظام في Chrome أو Edge.</span></p>`
  : s.settings.sample
    ? h`<p class="notice">${icon('info')}<span>كل ما تراه أمثلة للتجربة: الأدوية والأسعار والمبيعات.</span><button type="button" data-do="startReal">ابدأ بصيدليتي</button></p>`
    : '')

// ———————————————————————— البيع ————————————————————————

export const salePage = () => h`
  <div class="sale">
    <section class="counter">
      <form class="scan" data-submit="scanBox" autocomplete="off">
        <label for="scan">${icon('scan', 26)}<span class="hidden">الباركود أو اسم العلاج</span></label>
        <input id="scan" data-k="scan" type="text" enterkeyhint="go" placeholder="امسح الباركود، أو اكتب أول حرفين من الاسم" spellcheck="false">
        <kbd>F2</kbd>
        <div id="suggest" role="listbox" aria-label="اقتراحات"></div>
      </form>
      <div id="script"></div>
      <div id="lines"></div>
    </section>
    <aside id="pay" class="pay"></aside>
  </div>`

export const suggestions = (s, found, active) => found.map((item, i) => {
  const left = inStock(item, s.day)
  return h`<button type="button" role="option" data-do="pick" data-id="${item.id}" aria-selected="${i === active}" ${left ? '' : 'disabled'}>
    <span><b>${item.name}</b><small dir="auto">${item.generic}</small></span>
    <span class="end"><b>${money(item.price)}</b><small>${left ? `يبقى ${stockText(item, left)}` : 'نفد'}</small></span>
  </button>`
})

const carton = item => h`
  <button type="button" class="carton" data-do="tryScan" data-code="${item.codes[0]}">
    <span><b>${item.name}</b><small>${item.form}</small></span>
    ${barcodeImage(ean13Bars(item.codes[0]))}
    <small dir="ltr">${item.codes[0]}</small>
  </button>`

export function linesPart(s) {
  if (!s.lines.length) {
    const script = s.scripts.find(x => x.id === s.script)
    // مع الوصفة نعرض أدويتها، ومعها علبة بتركيز مختلف لتجربة التنبيه
    const wanted = script ? [...s.items.values()].filter(i => script.lines.some(l => l.name === i.name)).map(i => i.id) : ['sample-0', 'sample-4', 'sample-3']
    const samples = s.settings.sample ? [...new Set([...wanted, 'sample-2'])].map(id => s.items.get(id)).filter(i => i && inStock(i, s.day)) : []
    return h`
      <div class="empty">
        ${samples.length ? h`<div class="cartons">${samples.map(carton)}</div>` : h`<span class="art">${icon('scan', 56)}</span>`}
        <h2>${script ? 'امسح علب الوصفة واحدة واحدة' : samples.length ? 'امسح علبة لتبدأ الفاتورة' : 'الفاتورة فارغة'}</h2>
        <p>${samples.length ? 'هذه خطوط باركود حقيقية يقرأها قارئك من الشاشة. وإذا لم يكن القارئ عندك الآن، اضغط أي علبة.' : 'امسح باركود أول علبة، أو اكتب أول حرفين من اسمها.'}</p>
      </div>`
  }
  return h`<ul class="lines">${s.lines.map((line, i) => {
    const item = s.items.get(line.itemId), left = inStock(item, s.day), near = nearestExpiry(item, s.day)
    return h`<li class="${line.fresh ? 'fresh' : ''}">
      <div class="what">
        <b>${item.name}</b>
        <small><bdi>${item.generic}</bdi></small>
        <small>ينتهي ${expiryBadge(item, s.day, s.settings.nearDays)} · يبقى ${stockText(item, left)}${item.rx ? ' · بوصفة' : ''}</small>
        ${near && line.expiry && line.expiry !== near ? h`<small class="warnText">العلبة التي مسحتها تنتهي ${showExpiry(line.expiry)}، وعندك أقرب منها ${showExpiry(near)}</small>` : ''}
      </div>
      <div class="unit">${item.strips > 1
        ? h`<div class="seg">${[['box', 'علبة'], ['strip', 'شريط']].map(([unit, label]) => h`<button type="button" data-do="unit" data-i="${i}" data-unit="${unit}" data-k="u${i}${unit}" aria-pressed="${line.unit === unit}">${label}</button>`)}</div>`
        : h`<span class="faint">علبة</span>`}</div>
      <div class="stepper">
        <button type="button" data-do="less" data-i="${i}" data-k="l${i}" aria-label="أنقص">${icon('minus', 18)}</button>
        <input type="text" inputmode="numeric" value="${line.qty}" data-change="qty" data-i="${i}" data-k="q${i}" aria-label="كمية ${item.name}">
        <button type="button" data-do="more" data-i="${i}" data-k="m${i}" aria-label="زد">${icon('plus', 18)}</button>
      </div>
      <div class="each">${formatNumber(line.price)}</div>
      <strong class="sum">${formatNumber(line.price * line.qty)}</strong>
      <button type="button" class="round" data-do="removeLine" data-i="${i}" aria-label="احذف ${item.name}">${icon('trash', 18)}</button>
    </li>`
  })}</ul>`
}

export function scriptPart(s) {
  const script = s.scripts.find(x => x.id === s.script)
  if (!script) return ''
  const got = new Set(s.lines.map(l => l.scriptIndex).filter(i => i !== undefined))
  return h`<div class="attached">
    <div><b>وصفة ${script.doctor}</b><small>المراجع: ${script.patient}</small></div>
    <ul>${script.lines.map((l, i) => h`<li class="${got.has(i) ? 'ok' : ''}">${icon(got.has(i) ? 'check' : 'scan', 16)}${l.name}</li>`)}</ul>
    <button type="button" class="plain" data-do="detachScript">إلغاء الصرف</button>
  </div>`
}

export function payPart(s) {
  const sum = totals(s.lines, s.discount), count = s.lines.length
  return h`
    <div class="total" aria-live="polite">
      <span>المجموع النهائي</span>
      <strong id="total">${formatNumber(sum.total)}</strong>
      <small id="totalNote">${totalNote(s, sum)}</small>
    </div>
    <div class="fields">
      <label for="discount">خصم</label>
      <div class="joined">
        <input id="discount" data-k="discount" type="text" inputmode="numeric" value="${plain(s.discount.value)}" placeholder="0" data-input="discount">
        <div class="seg">${[['amount', 'د.ع'], ['percent', '%']].map(([kind, label]) => h`<button type="button" data-do="discountKind" data-kind="${kind}" data-k="d${kind}" aria-pressed="${s.discount.kind === kind}">${label}</button>`)}</div>
      </div>
      <label for="paid">المستلم</label>
      <input id="paid" data-k="paid" type="text" inputmode="numeric" value="${s.paid ? formatNumber(s.paid) : ''}" placeholder="${formatNumber(sum.total)}" data-input="paid">
      <div class="cash">${[10_000, 25_000, 50_000].map(n => h`<button type="button" data-do="cash" data-n="${n}" data-k="c${n}">${formatNumber(n)}</button>`)}</div>
      <p class="change" id="change">${changeText(s, sum)}</p>
      <label for="customer">الزبون</label>
      <input id="customer" data-k="customer" type="text" value="${s.customer}" placeholder="اختياري" data-input="customer">
    </div>
    <div class="acts">
      <button type="button" class="primary" data-do="sellPrint" data-k="sellPrint" ${count ? '' : 'disabled'}>${icon('print')}<span>بيع وطباعة الوصل</span><kbd>F9</kbd></button>
      <button type="button" data-do="sellOnly" data-k="sellOnly" ${count ? '' : 'disabled'}><span>بيع بلا وصل</span><kbd>F8</kbd></button>
      <button type="button" data-do="hold" data-k="hold" ${count ? '' : 'disabled'}>${icon('pause', 18)}<span>تعليق</span><kbd>F4</kbd></button>
      <button type="button" data-do="emptyLines" data-k="emptyLines" ${count ? '' : 'disabled'}>${icon('trash', 18)}<span>إفراغ</span></button>
    </div>
    ${s.held.length ? h`<div class="held"><h3>فواتير معلّقة</h3>${s.held.map(x => h`
      <button type="button" data-do="resume" data-id="${x.id}"><b>${x.customer || clock(x.at)}</b><small>${medicines(x.lines.length)} · ${money(totals(x.lines, x.discount).total)}</small></button>`)}</div>` : ''}`
}
export const totalNote = (s, sum) => (s.lines.length ? `د.ع · ${medicines(s.lines.length)}${sum.discount ? ` · خصم ${formatNumber(sum.discount)}` : ''}` : 'د.ع')
export const changeText = (s, sum) => {
  if (!s.paid || !s.lines.length) return ''
  return s.paid >= sum.total ? `الباقي للزبون ${money(s.paid - sum.total)}` : `ينقص ${money(sum.total - s.paid)}`
}

export const unknownCode = code => sheet('باركود غير معروف', h`
  <p class="code" dir="ltr">${code}</p>
  <p>لا يوجد دواء بهذا الرقم في المخزن. أضفه مرة واحدة، ثم يعرفه القارئ دائماً.</p>`, h`
  <button type="button" class="primary" data-do="newWithCode" data-code="${code}">${icon('plus')}<span>إضافة دواء جديد</span></button>
  <button type="button" data-do="linkCode" data-code="${code}">ربطه بدواء موجود</button>`)

export const linkDialog = (s, code) => sheet('ربط الباركود بدواء موجود', h`
  <p class="code" dir="ltr">${code}</p>
  <label for="linkFind">اسم الدواء</label>
  <input id="linkFind" type="text" data-input="linkFind" data-code="${code}" autofocus autocomplete="off">
  <div id="linkList" class="picklist"></div>`)
export const linkList = (s, query, code) => search([...s.items.values()], query, 6).map(item => h`
  <button type="button" data-do="linkTo" data-id="${item.id}" data-code="${code}"><b>${item.name}</b><small>${item.form}</small></button>`)

export const mismatch = (item, script, kind, index) => sheet(kind === 'strength' ? 'التركيز مختلف عن الوصفة' : 'هذا الدواء ليس في الوصفة', h`
  <div class="versus">
    <p><small>في وصفة ${script.doctor}</small><b>${kind === 'strength' ? script.lines[index].name : script.lines.map(l => l.name).join('، ')}</b></p>
    <p class="danger"><small>العلبة التي مسحتها</small><b>${item.name}</b></p>
  </div>`, h`
  <button type="button" class="primary" data-do="close" autofocus>لا تضفه</button>
  <button type="button" data-do="addAnyway" data-id="${item.id}">أضفه خارج الوصفة</button>`)

// ———————————————————————— الوصفات ————————————————————————

const scriptPrice = (s, script) => script.lines.map(l => {
  const item = search([...s.items.values()], l.name).find(i => i.name === l.name)
  return item && inStock(item, s.day) ? { item, price: priceOf(item, 'box') } : null
})

export function scriptsPage(s) {
  const open = s.scripts.filter(x => x.status === 'new'), closed = s.scripts.filter(x => x.status !== 'new').sort((a, b) => b.at - a.at)
  return h`
    <header class="head"><div><h1>وصفات الأطباء</h1><p>تصل الوصفة من الطبيب وحدها، من دون التشخيص. امسح كل علبة قبل صرفها، فينبهك النظام إذا اختلف الدواء أو تركيزه.</p></div></header>
    ${s.settings.sample ? h`<p class="hint">${icon('info', 18)}<span>هاتان وصفتان للتجربة. بعد ربط الخادم تصل الوصفات من هاتف الطبيب إلى هنا مباشرة، ثم تنتقل المواعيد إلى هاتف المراجع عند الصرف.</span></p>` : ''}
    ${open.length ? '' : h`<div class="empty"><span class="art">${icon('script', 56)}</span><h2>لا وصفات جديدة</h2><p>تظهر هنا الوصفات التي يرسلها الأطباء إلى صيدليتك.</p></div>`}
    <div class="scripts">${open.map(script => {
      const prices = scriptPrice(s, script)
      return h`<article>
        <header><div><h2>${script.patient}</h2><p>${script.doctor} · ${script.specialty}</p></div><time>${when(script.at, s.day)}</time></header>
        <ul>${script.lines.map((l, i) => h`<li>
          <b>${l.name}</b>
          <span>${l.dose} · ${l.times.join('، ')} · ${l.days} يوماً${l.food ? ` · ${l.food}` : ''}</span>
          ${prices[i] ? h`<small>${money(prices[i].price)} · يبقى ${stockText(prices[i].item, inStock(prices[i].item, s.day))}</small>` : h`<small class="dangerText">غير متوفر عندك</small>`}
        </li>`)}</ul>
        <footer><strong>${money(prices.reduce((n, p) => n + (p?.price ?? 0), 0))}</strong>
          <button type="button" class="primary" data-do="dispense" data-id="${script.id}">${icon('scan')}<span>ابدأ الصرف</span></button></footer>
      </article>`
    })}</div>
    ${closed.length ? h`<h2 class="section">صُرفت</h2><ul class="rows">${closed.map(script => h`<li><div><b>${script.patient}</b><small>${script.doctor} · ${medicines(script.lines.filter(l => l.given).length)}</small></div><span class="badge ok">وصل ${script.sale ?? ''}</span></li>`)}</ul>` : ''}`
}

// ———————————————————————— المخزن ————————————————————————

export const FILTERS = [['all', 'الكل'], ['low', 'ناقص'], ['near', 'ينتهي قريباً'], ['expired', 'منتهٍ']]
export function filtered(s) {
  const list = s.find ? search([...s.items.values()], s.find) : [...s.items.values()].sort((a, b) => a.name.localeCompare(b.name, 'ar'))
  return s.filter === 'all' ? list : list.filter(i => alertsOf(i, s.day, s.settings.nearDays)[s.filter])
}

export const stockPage = s => h`
  <header class="head"><div><h1>المخزن</h1></div>
    <div class="tools">
      <button type="button" class="primary" data-do="receive">${icon('box')}<span>استلام بضاعة</span></button>
      <button type="button" data-do="newItem">${icon('plus')}<span>دواء جديد</span></button>
      <button type="button" data-do="import">${icon('upload')}<span>استيراد من Excel</span></button>
      ${s.framed ? '' : h`<button type="button" data-do="exportStock">${icon('download')}<span>تصدير</span></button>`}
      <button type="button" data-do="shortList">${icon('copy')}<span>قائمة النواقص</span></button>
    </div></header>
  <div class="searchbar">${icon('search')}<input id="find" data-k="find" type="search" value="${s.find}" placeholder="ابحث بالاسم أو الباركود، أو امسح العلبة" data-input="find" autocomplete="off"></div>
  <div id="stock"></div>`

export function stockPart(s) {
  const counts = { all: s.items.size, low: 0, near: 0, expired: 0 }
  for (const item of s.items.values()) {
    const a = alertsOf(item, s.day, s.settings.nearDays)
    for (const key of ['low', 'near', 'expired']) if (a[key]) counts[key] += 1
  }
  const list = filtered(s)
  return h`
    <div class="chips">${FILTERS.map(([id, label]) => h`<button type="button" data-do="filter" data-id="${id}" data-k="f${id}" aria-pressed="${s.filter === id}">${label}<i>${formatNumber(counts[id])}</i></button>`)}</div>
    ${list.length ? h`<table class="stock"><thead><tr><th>الدواء</th><th>السعر</th><th>المتبقي</th><th>أقرب انتهاء</th></tr></thead><tbody>${list.slice(0, s.shown).map(item => {
      const left = inStock(item, s.day), a = alertsOf(item, s.day, s.settings.nearDays), dead = expiredUnits(item, s.day)
      return h`<tr>
        <td><button type="button" class="link" data-do="editItem" data-id="${item.id}"><b>${item.name}</b><small><bdi>${item.generic || item.form}</bdi></small></button></td>
        <td><b>${formatNumber(item.price)}</b>${item.strips > 1 ? h`<small>الشريط ${formatNumber(priceOf(item, 'strip'))}</small>` : ''}</td>
        <td><span class="${left ? (a.low ? 'badge warn' : '') : 'badge danger'}">${stockText(item, left)}</span>${dead ? h`<small class="dangerText">منتهٍ: ${stockText(item, dead)}</small>` : ''}</td>
        <td>${expiryBadge(item, s.day, s.settings.nearDays)}</td>
      </tr>`
    })}</tbody></table>
    ${list.length > s.shown ? h`<button type="button" class="moreRows" data-do="showMore">عرض المزيد (${formatNumber(list.length - s.shown)})</button>` : ''}`
      : h`<div class="empty"><span class="art">${icon('box', 56)}</span><h2>${s.items.size ? 'لا يوجد دواء بهذا الشرط' : 'المخزن فارغ'}</h2><p>${s.items.size ? 'غيّر البحث أو اختر «الكل».' : 'استورد قائمة برنامجك الحالي من Excel، أو امسح أول علبة لإضافتها.'}</p></div>`}`
}

const batchRow = (batch, size, i) => {
  const full = Math.floor((batch?.units ?? 0) / size), rest = (batch?.units ?? 0) % size
  return h`<li data-batch="${batch?.id ?? ''}">
    <label>علب<input type="text" inputmode="numeric" name="full${i}" value="${plain(full)}" placeholder="0"></label>
    <label class="restField" ${size > 1 ? '' : 'hidden'}>أشرطة<input type="text" inputmode="numeric" name="rest${i}" value="${plain(rest)}" placeholder="0"></label>
    <label>ينتهي<input type="text" inputmode="numeric" name="expiry${i}" value="${batch?.expiry ? showExpiry(batch.expiry) : ''}" placeholder="03/2028" dir="ltr"></label>
    <label>سعر الشراء<input type="text" inputmode="numeric" name="cost${i}" value="${plain(batch?.cost)}" placeholder="0"></label>
    <button type="button" class="round" data-do="removeBatch" aria-label="احذف الوجبة">${icon('trash', 18)}</button>
  </li>`
}
export const batchHtml = batchRow

export const itemDialog = (item, { code = '', back = '' } = {}) => sheet(item ? 'تعديل الدواء' : 'دواء جديد', h`
  <form id="itemForm" data-submit="saveItem" data-id="${item?.id ?? ''}" data-back="${back}" class="grid" autocomplete="off">
    <label class="full">الاسم مع التركيز<input name="name" required value="${item?.name ?? ''}" placeholder="مثال: باراسيتامول 500 ملغم" ${item ? '' : 'autofocus'}></label>
    <label>الاسم العلمي<input name="generic" value="${item?.generic ?? ''}" placeholder="Paracetamol 500 mg" dir="auto"></label>
    <label>العبوة<input name="form" value="${item?.form ?? ''}" placeholder="20 حبة"></label>
    <label class="full">الباركود<input name="codes" id="codes" value="${(item?.codes ?? (code ? [code] : [])).join(' ')}" placeholder="امسح العلبة الآن" dir="ltr"></label>
    <label>سعر العلبة<input name="price" required inputmode="numeric" value="${plain(item?.price)}" placeholder="0"></label>
    <label>عدد أشرطة العلبة<input name="strips" inputmode="numeric" value="${item?.strips ?? 1}" data-input="strips"></label>
    <label>سعر الشريط<input name="stripPrice" inputmode="numeric" value="${plain(item?.stripPrice)}" placeholder="${item && item.strips > 1 ? formatNumber(priceOf(item, 'strip')) : 'يُحسب وحده'}"></label>
    <label>نبّهني إذا بقي أقل من (علب)<input name="min" inputmode="numeric" value="${item?.min ?? 3}"></label>
    <label class="check full"><input type="checkbox" name="rx" ${item?.rx ? 'checked' : ''}><span>لا يُصرف إلا بوصفة</span></label>
    <fieldset class="full"><legend>الكميات حسب تاريخ الانتهاء</legend>
      <ul id="batches" class="batches">${(item?.batches.length ? item.batches : [null]).map((b, i) => batchRow(b, item?.strips ?? 1, i))}</ul>
      <button type="button" class="plain" data-do="addBatch">${icon('plus', 18)}<span>وجبة بتاريخ آخر</span></button>
    </fieldset>
  </form>`, h`
  <button type="submit" form="itemForm" class="primary">حفظ</button>
  ${item ? h`<button type="button" class="dangerText" data-do="deleteItem" data-id="${item.id}">${icon('trash', 18)}<span>حذف الدواء</span></button>` : ''}`)

export const receiveDialog = (item, scan) => sheet('استلام بضاعة', item ? h`
  <form id="receiveForm" data-submit="saveReceipt" data-id="${item.id}" class="grid" autocomplete="off">
    <p class="full chosen"><b>${item.name}</b><small>${item.form}</small></p>
    <label>عدد العلب<input name="amount" required inputmode="numeric" autofocus></label>
    <label>تاريخ الانتهاء<input name="expiry" required value="${scan?.expiry ? showExpiry(scan.expiry) : ''}" placeholder="03/2028" inputmode="numeric" dir="ltr"></label>
    <label>سعر شراء العلبة<input name="cost" inputmode="numeric" value="${plain(item.batches.at(-1)?.cost)}" placeholder="0"></label>
    <label>سعر بيع العلبة<input name="price" inputmode="numeric" value="${plain(item.price)}"></label>
  </form>` : h`
  <p>امسح باركود العلبة، أو اكتب اسم الدواء.</p>
  <input id="receiveFind" type="text" data-input="receiveFind" aria-label="اسم الدواء" autofocus autocomplete="off">
  <div id="receiveList" class="picklist"></div>`, item ? h`<button type="submit" form="receiveForm" class="primary">إضافة إلى المخزن</button>` : '')
export const receiveList = (s, query) => search([...s.items.values()], query, 6).map(item => h`
  <button type="button" data-do="receiveItem" data-id="${item.id}"><b>${item.name}</b><small>${stockText(item, inStock(item, s.day))}</small></button>`)

export const importStart = () => sheet('استيراد من Excel', h`
  <p>صدّر قائمة الأدوية من برنامجك الحالي بصيغة Excel أو CSV، ثم اخترها هنا. يكفي أن يكون في الملف اسم الدواء، والباقي اختياري.</p>
  <label class="drop" id="drop">${icon('upload', 34)}<b>اختر الملف أو اسحبه إلى هنا</b><small>xlsx أو csv</small><input type="file" accept=".xlsx,.csv,.txt,.xls" data-change="importFile" class="hidden"></label>`)

export const importMap = (header, rows, map) => sheet('تأكد من الأعمدة', h`
  <p>وجدنا ${rowsOf(rows.length)}. اختر العمود المناسب لكل معلومة إذا لم يكن الاختيار صحيحاً.</p>
  <form id="importForm" data-submit="importNow" class="grid">${Object.entries(COLUMNS).map(([key, { label }]) => h`
    <label>${label}<select name="${key}" data-change="importMap">
      <option value="-1">غير موجود</option>${header.map((name, i) => h`<option value="${i}" ${map[key] === i ? 'selected' : ''}>${String(name) || `العمود ${i + 1}`}</option>`)}
    </select></label>`)}</form>
  <div class="scroll" id="preview">${importPreview(rows, map)}</div>`, h`
  <button type="submit" form="importForm" class="primary">استيراد</button>
  <button type="button" data-do="import">ملف آخر</button>`)
export const importPreview = (rows, map) => {
  const keys = Object.keys(COLUMNS).filter(k => map[k] >= 0)
  return h`<table class="preview"><thead><tr>${keys.map(k => h`<th>${COLUMNS[k].label}</th>`)}</tr></thead><tbody>${rows.slice(0, 4).map(row => h`<tr>${keys.map(k => h`<td>${k === 'expiry' ? showExpiry(readExpiry(row[map[k]])) : row[map[k]]}</td>`)}</tr>`)}</tbody></table>`
}

// ———————————————————————— المبيعات ————————————————————————

export const RANGES = [['today', 'اليوم', 1], ['week', '7 أيام', 7], ['month', '30 يوماً', 30], ['all', 'الكل', 0]]
export function salesIn(s, range) {
  const days = RANGES.find(r => r[0] === range)[2]
  const from = days ? addDays(s.day, 1 - days) : ''
  return s.sales.filter(x => dayOf(x.at) >= from)
}

export function salesPage(s) {
  const now = report(salesIn(s, 'today')), days = lastDays(s.sales, s.day), top = Math.max(...days.map(d => d.net), 1)
  return h`
    <section class="today">
      <div class="figure"><span>مبيعات اليوم</span><strong>${formatNumber(now.net)}</strong><small>د.ع</small></div>
      <dl>
        <div><dt>الفواتير</dt><dd>${formatNumber(now.invoices)}</dd></div>
        <div><dt>الربح</dt><dd>${formatNumber(now.profit)}</dd></div>
        <div><dt>المرتجع</dt><dd>${formatNumber(now.refunds)}</dd></div>
      </dl>
      <ol class="week" aria-label="مبيعات آخر سبعة أيام">${days.map(d => h`<li class="${d.day === s.day ? 'now' : ''}">
        <span>${d.net ? formatNumber(d.net / 1000) : '0'}</span><i style="height:${Math.max(2, Math.round((d.net / top) * 100))}%"></i><small>${d.day === s.day ? 'اليوم' : WEEK[new Date(`${d.day}T12:00`).getDay()]}</small></li>`)}</ol>
      <p class="note">آخر سبعة أيام بآلاف الدنانير${now.uncosted ? '. الربح لا يشمل أدوية لم تُدخل سعر شرائها' : ''}</p>
    </section>
    <header class="head"><div><h1>الفواتير</h1></div><div class="tools">
      ${s.framed ? '' : h`<button type="button" data-do="printDay">${icon('print')}<span>ملخص اليوم</span></button>
      <button type="button" data-do="exportSales">${icon('download')}<span>تصدير</span></button>`}
    </div></header>
    <div class="searchbar">${icon('search')}<input id="salesFind" data-k="salesFind" type="search" value="${s.salesFind}" placeholder="رقم الوصل أو اسم الزبون أو الدواء" data-input="salesFind" autocomplete="off"></div>
    <div id="invoices"></div>`
}

export function invoicesPart(s) {
  const words = s.salesFind.trim()
  const list = salesIn(s, s.range).filter(x => !words || String(x.number) === words || x.customer.includes(words) || search(x.lines.map(l => ({ name: l.name, generic: '', codes: [] })), words).length)
    .sort((a, b) => b.at - a.at)
  const sum = report(list)
  return h`
    <div class="chips">${RANGES.map(([id, label]) => h`<button type="button" data-do="range" data-id="${id}" data-k="r${id}" aria-pressed="${s.range === id}">${label}</button>`)}</div>
    ${list.length ? h`<p class="summary">${invoicesOf(list.length)} · ${money(sum.net)}</p>
    <ul class="rows">${list.slice(0, s.shown).map(x => h`<li><button type="button" data-do="openSale" data-id="${x.id}">
      <div><b>وصل ${x.number}${x.customer ? ` · ${x.customer}` : ''}</b><small>${when(x.at, s.day)} · ${x.lines.map(l => l.name).join('، ')}</small></div>
      <div class="end"><b>${formatNumber(x.total - refunded(x))}</b>${refunded(x) ? h`<small class="dangerText">أُعيد ${formatNumber(refunded(x))}</small>` : ''}</div></button></li>`)}</ul>
    ${list.length > s.shown ? h`<button type="button" class="moreRows" data-do="showMore">عرض المزيد (${formatNumber(list.length - s.shown)})</button>` : ''}`
      : h`<div class="empty"><span class="art">${icon('chart', 56)}</span><h2>لا فواتير هنا</h2><p>غيّر المدة أو البحث.</p></div>`}`
}

export const saleDialog = (s, sale) => sheet(`وصل رقم ${sale.number}`, h`
  <p>${when(sale.at, s.day)}${sale.customer ? ` · ${sale.customer}` : ''}</p>
  <form id="refundForm" data-submit="refund" data-id="${sale.id}"><ul class="rows plainRows">${sale.lines.map((l, i) => h`<li>
    <div><b>${l.name}</b><small>${amountOf(l)} × ${formatNumber(l.price)}${l.returned ? ` · أُعيد ${l.returned}` : ''}</small></div>
    <strong>${formatNumber(l.price * l.qty)}</strong>
    ${l.qty > l.returned ? h`<label class="back">إرجاع<input name="q${i}" inputmode="numeric" placeholder="0" aria-label="كمية الإرجاع من ${l.name}"></label>` : h`<span class="badge">أُعيد</span>`}
  </li>`)}</ul></form>
  <dl class="sums">
    ${sale.discount ? h`<div><dt>الخصم</dt><dd>${money(sale.discount)}</dd></div>` : ''}
    <div><dt>المجموع</dt><dd>${money(sale.total)}</dd></div>
    ${refunded(sale) ? h`<div class="dangerText"><dt>أُعيد إلى الزبون</dt><dd>${money(refunded(sale))}</dd></div>` : ''}
  </dl>`, h`
  <button type="button" class="primary" data-do="reprint" data-id="${sale.id}" autofocus>${icon('print')}<span>طباعة الوصل</span></button>
  ${sale.lines.some(l => l.qty > l.returned) ? h`<button type="submit" form="refundForm">${icon('back', 18)}<span>إرجاع المحدد</span></button>` : ''}`)

// ———————————————————————— الوصل المطبوع ————————————————————————

export function receipt(s, sale) {
  const given = sale.paid - sale.total, x = s.settings
  return h`<div class="paper" style="width:${x.paper === 58 ? 48 : 72}mm">
    <h1>${x.name}</h1>
    ${x.address ? h`<p>${x.address}</p>` : ''}${x.phone ? h`<p dir="ltr">${x.phone}</p>` : ''}
    <hr><p class="split"><span>وصل ${sale.number}</span><span dir="ltr">${dayOf(sale.at)}</span><span>${clock(sale.at)}</span></p>
    ${sale.customer ? h`<p>الزبون: ${sale.customer}</p>` : ''}<hr>
    ${sale.lines.map(l => h`<p class="name">${l.name}</p><p class="split"><span>${amountOf(l)} × ${formatNumber(l.price)}</span><span>${formatNumber(l.qty * l.price)}</span></p>`)}
    <hr>${sale.discount ? h`<p class="split"><span>الخصم</span><span>${formatNumber(sale.discount)}</span></p>` : ''}
    <p class="split big"><span>المجموع</span><span>${money(sale.total)}</span></p>
    ${given > 0 ? h`<p class="split"><span>المدفوع</span><span>${formatNumber(sale.paid)}</span></p><p class="split"><span>الباقي</span><span>${formatNumber(given)}</span></p>` : ''}
    ${refunded(sale) ? h`<p class="split"><span>أُعيد إلى الزبون</span><span>${formatNumber(refunded(sale))}</span></p>` : ''}
    <hr><p>${x.footer}</p></div>`
}

export function daySummary(s) {
  const now = report(salesIn(s, 'today'))
  return h`<div class="paper" style="width:${s.settings.paper === 58 ? 48 : 72}mm">
    <h1>${s.settings.name}</h1><p>ملخص ${longDay(s.day)}</p><hr>
    ${[['عدد الفواتير', formatNumber(now.invoices)], ['المبيعات', formatNumber(now.gross)], ['المرتجع', formatNumber(now.refunds)]].map(([a, b]) => h`<p class="split"><span>${a}</span><span>${b}</span></p>`)}
    <p class="split big"><span>الصافي</span><span>${money(now.net)}</span></p><hr>
    ${now.top.map(t => h`<p class="split"><span>${t.name}</span><span>${formatNumber(t.income)}</span></p>`)}<hr><p>${clock(Date.now())}</p></div>`
}

export const receiptDialog = (s, sale) => sheet('الوصل', h`<div class="previewPaper">${receipt(s, sale)}</div>
  <p class="hint">${icon('info', 18)}<span>الطباعة تعمل عند فتح النظام كملف على حاسوب الصيدلية، وليس من هذا العرض.</span></p>`, h`<button type="button" class="primary" data-do="close">تم</button>`)

// ———————————————————————— الإعدادات ————————————————————————

export function settingsPage(s) {
  const x = s.settings, ago = x.backupAt ? daysUntil(dayOf(x.backupAt), s.day) : null
  return h`
    <header class="head"><div><h1>الإعدادات</h1></div></header>
    <form class="grid card" data-submit="saveSettings" autocomplete="off">
      <label>اسم الصيدلية<input name="name" value="${x.name}" required></label>
      <label>الهاتف<input name="phone" value="${x.phone}" inputmode="tel" dir="auto"></label>
      <label>العنوان<input name="address" value="${x.address}"></label>
      <label>سطر في آخر الوصل<input name="footer" value="${x.footer}"></label>
      <label>عرض ورق الوصل<select name="paper"><option value="80" ${x.paper === 80 ? 'selected' : ''}>80 ملم</option><option value="58" ${x.paper === 58 ? 'selected' : ''}>58 ملم</option></select></label>
      <label>نبّهني قبل الانتهاء (أيام)<input name="nearDays" inputmode="numeric" value="${x.nearDays}"></label>
      <label class="check full"><input type="checkbox" name="sound" ${x.sound ? 'checked' : ''}><span>صوت عند المسح والخطأ</span></label>
      <div class="full"><button type="submit" class="primary">حفظ</button></div>
    </form>
    <section class="card"><h2>النسخة الاحتياطية</h2>
      <p>بيانات الصيدلية محفوظة على هذا الحاسوب فقط. احفظ نسخة كل أسبوع على فلاش أو هاتف، حتى لا تضيع إذا تعطل الحاسوب.${ago === null ? '' : ` آخر نسخة ${ago ? `قبل ${ago} يوماً` : 'اليوم'}.`}</p>
      ${s.framed ? h`<p class="hint">${icon('info', 18)}<span>حفظ الملفات يعمل عند فتح النظام كملف على الحاسوب.</span></p>` : h`<div class="tools">
        <button type="button" data-do="backup">${icon('download')}<span>حفظ نسخة</span></button>
        <label class="button">${icon('upload')}<span>استرجاع نسخة</span><input type="file" accept=".json" class="hidden" data-change="restore"></label></div>`}
    </section>
    <section class="card"><h2>الربط مع التطبيق</h2><p>غير مربوط بعد. بعد تجهيز الخادم تدخل بحساب صيدليتك، فتصلك وصفات الأطباء هنا، وتظهر أسعارك وكمياتك للزبائن مباشرة.</p></section>
    <section class="card"><h2>${x.sample ? 'البدء بصيدليتك' : 'حذف البيانات'}</h2>
      <p>${x.sample ? 'يمسح الأمثلة كلها، ثم تدخل اسم صيدليتك وتستورد أدويتك.' : 'يحذف الأدوية والفواتير كلها من هذا الحاسوب.'}</p>
      <button type="button" class="dangerText" data-do="${x.sample ? 'startReal' : 'wipe'}">${x.sample ? 'امسح الأمثلة وابدأ' : 'حذف كل البيانات'}</button></section>`
}

export const startDialog = () => sheet('ابدأ بصيدليتك', h`
  <p>تُمسح الأمثلة كلها، ويبدأ المخزن فارغاً.</p>
  <form id="startForm" data-submit="startNow" class="grid"><label class="full">اسم الصيدلية<input name="name" required autofocus></label><label class="full">الهاتف (يظهر في الوصل)<input name="phone" inputmode="tel" dir="auto"></label></form>`, h`
  <button type="submit" form="startForm" class="primary">ابدأ</button><button type="button" data-do="close">لاحقاً</button>`)

export const confirmDialog = (title, message, label, action, id = '') => sheet(title, h`<p>${message}</p>`, h`
  <button type="button" class="dangerFill" data-do="${action}" data-id="${id}">${label}</button><button type="button" data-do="close" autofocus>تراجع</button>`)

export const shortDialog = (s, list) => sheet('قائمة النواقص', h`
  ${list.length ? h`<p>انسخها وأرسلها إلى المذخر.</p><textarea id="shortText" readonly rows="${Math.min(12, list.length + 1)}">${list.map(i => `${i.name} (${i.form || 'علبة'}): ${inStock(i, s.day) ? `بقي ${stockText(i, inStock(i, s.day))}` : 'نفد'}`).join('\n')}</textarea>` : h`<p>لا نواقص الآن.</p>`}`,
  list.length ? h`<button type="button" class="primary" data-do="copyShort">${icon('copy')}<span>نسخ القائمة</span></button>` : '')

export const importResult = r => `أُضيف ${medicines(r.added)}${r.updated ? `، وتحدّث ${medicines(r.updated)}` : ''}${r.skipped ? `، وتُرك ${rowsOf(r.skipped)} بلا اسم` : ''}`
