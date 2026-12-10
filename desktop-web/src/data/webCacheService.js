import { recordCacheHit } from './sessionQuotaTracker';

const DB_NAME = 'unicore_blob_cache_v1';
const STORE_NAME = 'blobs';
const DB_VERSION = 1;
const MAX_MEMORY_ENTRIES = 20;
const MAX_IDB_BYTES = 60 * 1024 * 1024; // 60 MB bounded web disk cache
const COURSE_BLOB_TTL_MS = 7 * 24 * 60 * 60 * 1000; // 7 days
const QUIZ_IMAGE_TTL_MS = 24 * 60 * 60 * 1000; // 24 hours
export const DRIVE_INDEX_TTL_MS = 15 * 60 * 1000; // 15 minutes
export const SETTINGS_CACHE_TTL_MS = 15 * 60 * 1000; // 15 minutes
export const HOME_SUMMARY_TTL_MS = 5 * 60 * 1000; // 5 minutes
export const TIMETABLE_CACHE_TTL_MS = 60 * 60 * 1000; // 60 minutes (cohort schedule cache)
export const DEPARTMENTS_CACHE_KEY = 'unicore_departments_v1';
export const SECTIONS_CACHE_KEY = 'unicore_sections_v1';
export const TIMETABLE_CACHE_PREFIX = 'unicore_timetable_v1_';

const memoryCache = new Map();
const queryTtlMemoryCache = new Map();

export function readMemoryTtl(key, ttlMs = HOME_SUMMARY_TTL_MS) {
  const entry = queryTtlMemoryCache.get(key);
  if (!entry) return null;
  if (Date.now() - entry.savedAt > ttlMs) {
    queryTtlMemoryCache.delete(key);
    return null;
  }
  recordCacheHit(1);
  return entry.data;
}

export function writeMemoryTtl(key, data) {
  queryTtlMemoryCache.set(key, { savedAt: Date.now(), data });
}

export function clearMemoryTtl() {
  queryTtlMemoryCache.clear();
}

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
      const now = Date.now();
      const entries = [];
      const req = store.openCursor();
      req.onsuccess = () => {
        const cursor = req.result;
        if (cursor) {
          const val = cursor.value || {};
          const age = now - (Number(val.savedAt) || Number(val.lastAccess) || now);
          const ttl = String(val.key || '').startsWith('quiz:') ? QUIZ_IMAGE_TTL_MS : COURSE_BLOB_TTL_MS;
          if (age > ttl) {
            store.delete(val.key);
            memoryCache.delete(val.key);
          } else {
            entries.push({
              key: val.key,
              size: Number(val.sizeBytes) || 0,
              lastAccess: Number(val.lastAccess) || 0
            });
          }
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
  if (mem?.bytes instanceof Uint8Array && mem.bytes.byteLength > 0 && Date.now() - mem.savedAt <= COURSE_BLOB_TTL_MS) {
    touchMemoryEntry(key, mem);
    recordCacheHit(1);
    return mem.bytes;
  }
  const row = await idbGet(key);
  if (row?.bytes) {
    const savedAt = Number(row.savedAt || row.lastAccess || 0);
    if (savedAt > 0 && Date.now() - savedAt > COURSE_BLOB_TTL_MS) {
      return null;
    }
    const uint8 = row.bytes instanceof Uint8Array ? row.bytes : new Uint8Array(row.bytes);
    if (uint8.byteLength > 0) {
      touchMemoryEntry(key, { bytes: uint8, savedAt: savedAt || Date.now() });
      idbPut({ ...row, lastAccess: Date.now() }).catch(() => {});
      recordCacheHit(1);
      return uint8;
    }
  }
  return null;
}

export async function putCachedCourseBytes(courseId, sha256, bytes) {
  if (!courseId || !sha256 || !(bytes instanceof Uint8Array) || bytes.byteLength === 0) return;
  const key = `course:${courseId}:${String(sha256).toLowerCase()}`;
  const now = Date.now();
  touchMemoryEntry(key, { bytes, savedAt: now });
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
    savedAt: now,
    lastAccess: now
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
  if (mem?.dataUrl && Date.now() - (mem.savedAt || 0) <= QUIZ_IMAGE_TTL_MS) {
    touchMemoryEntry(key, mem);
    recordCacheHit(1);
    return mem.dataUrl;
  }
  const row = await idbGet(key);
  if (row?.dataUrl) {
    const savedAt = Number(row.savedAt || row.lastAccess || 0);
    if (savedAt > 0 && Date.now() - savedAt > QUIZ_IMAGE_TTL_MS) {
      return null;
    }
    touchMemoryEntry(key, { dataUrl: row.dataUrl, savedAt: savedAt || Date.now() });
    recordCacheHit(1);
    return row.dataUrl;
  }
  return null;
}

export async function putCachedQuizImage(quizId, versionTag, dataUrl) {
  if (!quizId || !dataUrl) return;
  const key = `quiz:${quizId}:${versionTag || 'v1'}`;
  const now = Date.now();
  const payload = { dataUrl, savedAt: now };
  touchMemoryEntry(key, payload);
  await idbDeletePrefix(`quiz:${quizId}:`, key);
  await idbPut({
    key,
    dataUrl,
    sizeBytes: dataUrl.length,
    savedAt: now,
    lastAccess: now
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

export function readTtlJson(storageKey, ttlMs = SETTINGS_CACHE_TTL_MS) {
  try {
    const raw = localStorage.getItem(storageKey);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed) && 'savedAt' in parsed && 'data' in parsed) {
      if (Date.now() - Number(parsed.savedAt || 0) > ttlMs) {
        localStorage.removeItem(storageKey);
        return null;
      }
      recordCacheHit(1);
      return parsed.data;
    }
    return null;
  } catch {
    return null;
  }
}

export function writeTtlJson(storageKey, data) {
  try {
    localStorage.setItem(storageKey, JSON.stringify({ savedAt: Date.now(), data }));
  } catch {
    // Non-fatal
  }
}

export function readTimetableCache(scopeKey = 'default') {
  try {
    const safeKey = String(scopeKey || 'default').replace(/[^A-Za-z0-9_\u0600-\u06FF-]/g, '_').slice(0, 80);
    const raw = localStorage.getItem(`${TIMETABLE_CACHE_PREFIX}${safeKey}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    const savedAt = Number(parsed?.savedAt || 0);
    if (!savedAt || Date.now() - savedAt > TIMETABLE_CACHE_TTL_MS) {
      localStorage.removeItem(`${TIMETABLE_CACHE_PREFIX}${safeKey}`);
      return null;
    }
    if (!Array.isArray(parsed?.data)) return null;
    recordCacheHit(1);
    return { bundles: parsed.data, cachedAtMillis: savedAt };
  } catch {
    return null;
  }
}

export function writeTimetableCache(scopeKey = 'default', bundles = []) {
  try {
    const safeKey = String(scopeKey || 'default').replace(/[^A-Za-z0-9_\u0600-\u06FF-]/g, '_').slice(0, 80);
    localStorage.setItem(
      `${TIMETABLE_CACHE_PREFIX}${safeKey}`,
      JSON.stringify({ savedAt: Date.now(), data: Array.isArray(bundles) ? bundles : [] })
    );
  } catch {
    // Non-fatal
  }
}

export function invalidateTimetableCaches() {
  try {
    for (let i = localStorage.length - 1; i >= 0; i--) {
      const k = localStorage.key(i);
      if (k && k.startsWith(TIMETABLE_CACHE_PREFIX)) {
        localStorage.removeItem(k);
      }
    }
  } catch {
    // Non-fatal
  }
}

export async function clearAllBlobCaches() {
  memoryCache.clear();
  queryTtlMemoryCache.clear();
  try {
    localStorage.removeItem('unicore_drive_index_v1');
    localStorage.removeItem('unicore_public_settings_v1');
    localStorage.removeItem(DEPARTMENTS_CACHE_KEY);
    localStorage.removeItem(SECTIONS_CACHE_KEY);
    invalidateTimetableCaches();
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
