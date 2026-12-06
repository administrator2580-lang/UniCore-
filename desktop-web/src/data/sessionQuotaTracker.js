const TEST_MODE_STORAGE_KEY = 'unicore_superadmin_test_mode_v1';
const SPARK_DAILY_READ_LIMIT = 50000;
const SPARK_DAILY_WRITE_LIMIT = 20000;

function readInitialTestMode() {
  try {
    return localStorage.getItem(TEST_MODE_STORAGE_KEY) === '1';
  } catch {
    return false;
  }
}

const state = {
  sessionReads: 0,
  sessionWrites: 0,
  cacheHits: 0,
  skippedHeartbeatWrites: 0,
  activeListeners: 0,
  testModeEnabled: readInitialTestMode(),
  serverClockOffsetMs: 0,
  lastClockProbeAtMillis: 0,
  sessionStartedAtMillis: Date.now(),
  perCollectionReads: {}
};

const listeners = new Set();

function emit() {
  const snap = getQuotaStats();
  listeners.forEach((cb) => {
    try {
      cb(snap);
    } catch {
      // Non-fatal
    }
  });
}

export function getQuotaStats() {
  return {
    ...state,
    perCollectionReads: { ...state.perCollectionReads },
    sparkReadPct: Math.min(100, Math.round((state.sessionReads / SPARK_DAILY_READ_LIMIT) * 1000) / 10),
    sparkWritePct: Math.min(100, Math.round((state.sessionWrites / SPARK_DAILY_WRITE_LIMIT) * 1000) / 10)
  };
}

export function subscribeQuotaStats(callback) {
  listeners.add(callback);
  callback(getQuotaStats());
  return () => listeners.delete(callback);
}

export function setTestModeEnabled(enabled) {
  state.testModeEnabled = Boolean(enabled);
  try {
    localStorage.setItem(TEST_MODE_STORAGE_KEY, state.testModeEnabled ? '1' : '0');
  } catch {
    // Non-fatal
  }
  emit();
}

export function resetQuotaStats() {
  state.sessionReads = 0;
  state.sessionWrites = 0;
  state.cacheHits = 0;
  state.skippedHeartbeatWrites = 0;
  state.sessionStartedAtMillis = Date.now();
  state.perCollectionReads = {};
  emit();
}

export function trackListenerOpen() {
  state.activeListeners += 1;
  emit();
  return () => {
    state.activeListeners = Math.max(0, state.activeListeners - 1);
    emit();
  };
}

export function recordSnapshotReads(collectionName, snap) {
  if (!snap) return;
  const fromCache = Boolean(snap.metadata?.fromCache);
  const docCount = Number(snap.size || snap.docs?.length || 0);
  if (fromCache) {
    if (docCount > 0) recordCacheHit(docCount);
    return;
  }
  let changed = 0;
  if (typeof snap.docChanges === 'function') {
    const changes = snap.docChanges();
    changed = changes.filter((c) => c.type === 'added' || c.type === 'modified').length;
  } else {
    changed = docCount;
  }
  if (changed <= 0) return;
  const key = String(collectionName || 'unknown');
  state.sessionReads += changed;
  state.perCollectionReads[key] = (state.perCollectionReads[key] || 0) + changed;
  emit();
}

export function recordRead(collectionName, count = 1, fromCache = false) {
  const n = Math.max(0, Number(count) || 0);
  if (n <= 0) return;
  if (fromCache) {
    recordCacheHit(n);
    return;
  }
  const key = String(collectionName || 'unknown');
  state.sessionReads += n;
  state.perCollectionReads[key] = (state.perCollectionReads[key] || 0) + n;
  emit();
}

export function recordWrite(count = 1) {
  const n = Math.max(0, Number(count) || 0);
  if (n <= 0) return;
  state.sessionWrites += n;
  emit();
}

export function recordCacheHit(count = 1) {
  const n = Math.max(0, Number(count) || 0);
  if (n <= 0) return;
  state.cacheHits += n;
  emit();
}

export function recordSkippedHeartbeat() {
  state.skippedHeartbeatWrites += 1;
  emit();
}

export function updateServerClockOffset(offsetMs) {
  if (!Number.isFinite(Number(offsetMs))) return;
  state.serverClockOffsetMs = Math.round(Number(offsetMs));
  state.lastClockProbeAtMillis = Date.now();
  emit();
}

export function estimatedServerNowMillis() {
  return Date.now() + state.serverClockOffsetMs;
}
