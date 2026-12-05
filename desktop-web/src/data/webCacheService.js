const DB_NAME = 'unicore_blob_cache_v1';
const STORE_NAME = 'blobs';
const DB_VERSION = 1;
const MAX_MEMORY_ENTRIES = 20;
const MAX_IDB_BYTES = 60 * 1024 * 1024; // 60 MB bounded web disk cache

const memoryCache = new Map();

function touchMemoryEntry(key, value) {
  if (memoryCache.has(key)) {
    memoryCache.delete(key);
  }
  memoryCache.set(key, value);
  while (memoryCache.size > MAX_MEMORY_ENTRIES) {
    const oldestKey = memoryCache.keys().next().value;
    memoryCache.delete(oldestKey);
  }
}

function openCacheDb() {
  if (typeof indexedDB === 'undefined') return Promise.resolve(null);
  return new Promise((resolve) => {
    try {
      const req = indexedDB.open(DB_NAME, DB_VERSION);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          db.createObjectStore(STORE_NAME, { keyPath: 'key' });
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

async function idbGet(key) {
  const db = await openCacheDb();
  if (!db) return null;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const store = tx.objectStore(STORE_NAME);
      const req = store.get(key);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

async function idbPut(record) {
  const db = await openCacheDb();
  if (!db) return;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      store.put(record);
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    } catch {
      resolve();
    }
  });
}

async function idbDeletePrefix(prefix, keepKey = null) {
  const db = await openCacheDb();
  if (!db) return;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      const req = store.openCursor();
      req.onsuccess = () => {
        const cursor = req.result;
        if (!cursor) return;
        const k = String(cursor.key || '');
        if (k.startsWith(prefix) && k !== keepKey) {
          cursor.delete();
        }
        cursor.continue();
      };
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    } catch {
      resolve();
    }
  });
}

async function pruneIndexedDbLru() {
  const db = await openCacheDb();
  if (!db) return;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      const entries = [];
      const req = store.openCursor();
      req.onsuccess = () => {
        const cursor = req.result;
        if (cursor) {
          const val = cursor.value || {};
          entries.push({
            key: val.key,
            size: Number(val.sizeBytes) || 0,
            lastAccess: Number(val.lastAccess) || 0
          });
          cursor.continue();
          return;
        }
        let total = entries.reduce((acc, item) => acc + item.size, 0);
        if (total > MAX_IDB_BYTES) {
          entries.sort((a, b) => a.lastAccess - b.lastAccess);
          for (const item of entries) {
            if (total <= MAX_IDB_BYTES) break;
            store.delete(item.key);
            memoryCache.delete(item.key);
            total -= item.size;
          }
        }
      };
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    } catch {
      resolve();
    }
  });
}

export async function getCachedCourseBytes(courseId, sha256) {
  if (!courseId || !sha256) return null;
  const key = `course:${courseId}:${String(sha256).toLowerCase()}`;
  const mem = memoryCache.get(key);
  if (mem instanceof Uint8Array && mem.byteLength > 0) {
    touchMemoryEntry(key, mem);
    return mem;
  }
  const row = await idbGet(key);
  if (row?.bytes) {
    const uint8 = row.bytes instanceof Uint8Array ? row.bytes : new Uint8Array(row.bytes);
    if (uint8.byteLength > 0) {
      touchMemoryEntry(key, uint8);
      idbPut({ ...row, lastAccess: Date.now() }).catch(() => {});
      return uint8;
    }
  }
  return null;
}

export async function putCachedCourseBytes(courseId, sha256, bytes) {
  if (!courseId || !sha256 || !(bytes instanceof Uint8Array) || bytes.byteLength === 0) return;
  const key = `course:${courseId}:${String(sha256).toLowerCase()}`;
  touchMemoryEntry(key, bytes);
  for (const existingKey of Array.from(memoryCache.keys())) {
    if (existingKey.startsWith(`course:${courseId}:`) && existingKey !== key) {
      memoryCache.delete(existingKey);
    }
  }
  await idbDeletePrefix(`course:${courseId}:`, key);
  await idbPut({
    key,
    bytes,
    sizeBytes: bytes.byteLength,
    lastAccess: Date.now()
  });
  await pruneIndexedDbLru();
}

export async function invalidateCourseCache(courseId) {
  if (!courseId) return;
  const prefix = `course:${courseId}:`;
  for (const k of Array.from(memoryCache.keys())) {
    if (k.startsWith(prefix)) memoryCache.delete(k);
  }
  await idbDeletePrefix(prefix, null);
}

export async function getCachedQuizImage(quizId, versionTag = 'v1') {
  if (!quizId) return null;
  const key = `quiz:${quizId}:${versionTag}`;
  const mem = memoryCache.get(key);
  if (mem?.dataUrl) {
    touchMemoryEntry(key, mem);
    return mem.dataUrl;
  }
  const row = await idbGet(key);
  if (row?.dataUrl) {
    touchMemoryEntry(key, { dataUrl: row.dataUrl });
    return row.dataUrl;
  }
  return null;
}

export async function putCachedQuizImage(quizId, versionTag, dataUrl) {
  if (!quizId || !dataUrl) return;
  const key = `quiz:${quizId}:${versionTag || 'v1'}`;
  const payload = { dataUrl };
  touchMemoryEntry(key, payload);
  await idbDeletePrefix(`quiz:${quizId}:`, key);
  await idbPut({
    key,
    dataUrl,
    sizeBytes: dataUrl.length,
    lastAccess: Date.now()
  });
  await pruneIndexedDbLru();
}

export async function invalidateQuizCache(quizId) {
  if (!quizId) return;
  const prefix = `quiz:${quizId}:`;
  for (const k of Array.from(memoryCache.keys())) {
    if (k.startsWith(prefix)) memoryCache.delete(k);
  }
  await idbDeletePrefix(prefix, null);
}

export async function clearAllBlobCaches() {
  memoryCache.clear();
  try {
    localStorage.removeItem('unicore_drive_index_v1');
  } catch {
    // Non-fatal
  }
  const db = await openCacheDb();
  if (!db) return;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      tx.objectStore(STORE_NAME).clear();
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    } catch {
      resolve();
    }
  });
}
