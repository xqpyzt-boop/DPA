// الحفظ على هذا الحاسوب داخل المتصفح (IndexedDB). كل بيع يُكتب مع تغيّر المخزون دفعة واحدة،
// فإذا انقطعت الكهرباء في المنتصف لا يُحفظ نصف عملية.

const STORES = { items: 'id', sales: 'id', scripts: 'id', meta: 'key' }

const done = request => new Promise((ok, fail) => {
  request.onsuccess = () => ok(request.result)
  request.onerror = () => fail(request.error)
})

export async function openStore(name = 'pharmacy-pos') {
  let db = null
  try {
    const request = indexedDB.open(name, 1)
    request.onupgradeneeded = () => {
      for (const [store, keyPath] of Object.entries(STORES)) request.result.createObjectStore(store, { keyPath })
    }
    db = await done(request)
    navigator.storage?.persist?.().catch(() => {})
  } catch {
    return { temporary: true, load: async () => ({ items: [], sales: [], scripts: [], meta: {} }), write: async () => {}, clear: async () => {}, listen: () => {} }
  }

  let channel = null
  try { channel = new BroadcastChannel(name) } catch { /* نافذة واحدة تكفي */ }

  /** changes: { items: { put: [], remove: [] }, sales, scripts, meta: { put: [{ key, value }] } } */
  const write = changes => new Promise((ok, fail) => {
    const names = Object.keys(changes)
    if (!names.length) return ok()
    const tx = db.transaction(names, 'readwrite')
    for (const store of names) {
      for (const value of changes[store].put ?? []) tx.objectStore(store).put(value)
      for (const key of changes[store].remove ?? []) tx.objectStore(store).delete(key)
    }
    tx.oncomplete = () => { if (names.some(n => n !== 'meta')) channel?.postMessage('changed'); ok() }
    tx.onerror = tx.onabort = () => fail(tx.error)
  })

  return {
    temporary: false,
    async load() {
      const tx = db.transaction(Object.keys(STORES))
      const [items, sales, scripts, meta] = await Promise.all(Object.keys(STORES).map(s => done(tx.objectStore(s).getAll())))
      return { items, sales, scripts, meta: Object.fromEntries(meta.map(m => [m.key, m.value])) }
    },
    write,
    clear: () => new Promise((ok, fail) => {
      const tx = db.transaction(Object.keys(STORES), 'readwrite')
      for (const store of Object.keys(STORES)) tx.objectStore(store).clear()
      tx.oncomplete = () => { channel?.postMessage('changed'); ok() }
      tx.onerror = () => fail(tx.error)
    }),
    /** نافذتان مفتوحتان على الحاسوب نفسه تبقيان متطابقتين. */
    listen: onChange => channel?.addEventListener('message', onChange),
  }
}
