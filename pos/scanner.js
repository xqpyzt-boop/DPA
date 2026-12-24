// قارئ الباركود يعمل كلوحة مفاتيح سريعة جداً: يكتب الرقم ثم يضغط Enter.
// نميّزه بسرعته، فيعمل المسح أينما كان المؤشر، ومهما كانت لغة لوحة المفاتيح.

const MARKS = {
  Minus: '-_', Equal: '=+', BracketLeft: '[{', BracketRight: ']}', Semicolon: ';:', Quote: '\'"',
  Comma: ',<', Period: '.>', Slash: '/?', Backslash: '\\|', Backquote: '`~', Space: '  ',
}
const SHIFTED = ')!@#$%^&*('

/** الحرف كما أرسله القارئ. نقرأ موضع الزر لا الحرف، لأن لوحة المفاتيح قد تكون عربية. */
function sent(event) {
  const { code, shiftKey } = event
  if (event.ctrlKey) return code === 'BracketRight' ? '\x1d' : null // فاصل GS1
  if (/^Digit\d$/.test(code)) return shiftKey ? SHIFTED[code[5]] : code[5]
  if (/^Numpad\d$/.test(code)) return code[6]
  if (/^Key[A-Z]$/.test(code)) return shiftKey ? code[3] : code[3].toLowerCase()
  if (MARKS[code]) return MARKS[code][shiftKey ? 1 : 0]
  return event.key?.length === 1 ? event.key : null
}

const FAST = 45 // ميلي ثانية بين حرف وآخر، ولا يصل إليها من يكتب بيده
const LEAST = 6
const QUIET = 200 // بعدها نعدّ المسح منتهياً إذا لم يرسل القارئ Enter

/** الحاسوب البطيء قد يتأخر في تسليم الحروف، فلا نقطع الرمز وبقيته في الطريق. */
const moreComing = () => navigator.scheduling?.isInputPending?.() ?? false

export function listenToScanner(onScan) {
  let text = '', first = 0, last = 0, field = null, before = '', timer = 0
  const reset = () => { text = ''; clearTimeout(timer) }
  const isScan = () => text.length >= LEAST && (last - first) / (text.length - 1) < FAST

  function finish() {
    const code = text
    // ما كتبه القارئ في حقل آخر، مثل الكمية، يُزال ويعود الحقل كما كان
    if (field && 'value' in field && field.isConnected) {
      field.value = before
      field.dispatchEvent(new Event('input', { bubbles: true }))
    }
    reset()
    onScan(code)
  }

  document.addEventListener('keydown', event => {
    if (event.key === 'Enter' || event.key === 'Tab') {
      if (!isScan() || event.timeStamp - last > 120) return reset()
      event.preventDefault()
      event.stopImmediatePropagation()
      return finish()
    }
    const char = event.altKey || event.metaKey ? null : sent(event)
    if (char === null) return event.key === 'Shift' || event.key === 'Control' ? undefined : reset()
    if (!text || event.timeStamp - last > 120) {
      reset()
      first = event.timeStamp
      const active = document.activeElement
      field = active && /^(INPUT|TEXTAREA)$/.test(active.tagName) ? active : null
      before = field?.value ?? ''
    }
    text += char
    last = event.timeStamp
    clearTimeout(timer)
    // بعض القارئات لا ترسل Enter في النهاية
    timer = setTimeout(function end() {
      if (moreComing()) timer = setTimeout(end, 20)
      else if (text.length >= 8 && isScan()) finish()
    }, QUIET)
  }, true)
}
