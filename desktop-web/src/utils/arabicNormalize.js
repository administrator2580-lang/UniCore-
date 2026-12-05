const ARABIC_DIACRITICS = /[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]/g;

export function normalizeArabicDigits(raw = '') {
  return String(raw).replace(/[٠-٩۰-۹]/g, (ch) => {
    const code = ch.charCodeAt(0);
    if (code >= 0x0660 && code <= 0x0669) return String(code - 0x0660);
    if (code >= 0x06f0 && code <= 0x06f9) return String(code - 0x06f0);
    return ch;
  });
}

export function normalizeArabicName(raw = '') {
  const noMarks = String(raw).replace(ARABIC_DIACRITICS, '');
  let out = '';
  for (const ch of noMarks) {
    if (ch === 'أ' || ch === 'إ' || ch === 'آ' || ch === 'ٱ') out += 'ا';
    else if (ch === 'ة') out += 'ه';
    else if (ch === 'ى') out += 'ي';
    else if (ch === 'ؤ') out += 'و';
    else if (ch === 'ئ') out += 'ي';
    else if (ch >= '٠' && ch <= '٩') out += String(ch.charCodeAt(0) - 0x0660);
    else if (ch >= '۰' && ch <= '۹') out += String(ch.charCodeAt(0) - 0x06f0);
    else out += ch.toLowerCase();
  }
  return out.replace(/\s+/g, ' ').trim();
}

export function normalizeStudentCode(raw = '') {
  return normalizeArabicDigits(raw)
    .trim()
    .toUpperCase()
    .replace(/[^A-Za-z0-9_-]/g, '')
    .slice(0, 40);
}

const SECTION_PREFIX_RE = /^(?:سيكشن|سكشن|فصل|مجموعه|مجموعة|section|sec|group|grp)[\s\-_#:]*([a-z0-9\u0621-\u064A]+)$/i;

export function normalizeSectionKey(raw = '') {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return 'ALL';
  const normalized = normalizeArabicName(trimmed);
  if (['all', 'الكل', 'كل', 'عام', 'جميع السكاشن', 'كل السكاشن'].includes(normalized)) {
    return 'ALL';
  }
  const m = normalized.match(SECTION_PREFIX_RE);
  if (m && m[1]) {
    const token = m[1].replace(/[^a-z0-9\u0621-\u064A_-]/g, '');
    if (token) return `sec_${token}`.slice(0, 40);
  }
  const cleaned = normalized
    .replace(/\s+/g, '_')
    .replace(/[^a-z0-9\u0621-\u064A_-]/g, '')
    .replace(/^_+|_+$/g, '');
  if (/^\d+$/.test(cleaned)) {
    return `sec_${cleaned}`.slice(0, 40);
  }
  return (cleaned || 'ALL').slice(0, 40);
}

export function sectionsMatch(studentSection, itemSection) {
  const itemKey = normalizeSectionKey(itemSection);
  if (itemKey === 'ALL') return true;
  const studentKey = normalizeSectionKey(studentSection);
  if (studentKey === 'ALL') return false;
  return studentKey === itemKey;
}

export function buildQrPayloadString(sessionId, token, seq) {
  return JSON.stringify({ unicoreQr: 1, sid: sessionId, tok: token, seq });
}

export function encodeQrPayload(sessionId, token, expiresAtMillis) {
  return buildQrPayloadString(sessionId, token, expiresAtMillis);
}

export function parseQrAttendancePayload(raw = '') {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return null;
  if (trimmed.startsWith('{')) {
    try {
      const obj = JSON.parse(trimmed);
      if (obj?.sid && obj?.tok) {
        return { sessionId: String(obj.sid).trim(), token: String(obj.tok).trim() };
      }
    } catch {
      return null;
    }
  }
  if (trimmed.toUpperCase().startsWith('UCQR1|')) {
    const parts = trimmed.split('|');
    if (parts.length >= 3 && parts[1] && parts[2]) {
      return { sessionId: parts[1].trim(), token: parts[2].trim() };
    }
  }
  return null;
}

export async function sha256Hex(raw = '') {
  const data = new TextEncoder().encode(String(raw));
  if (typeof crypto !== 'undefined' && crypto.subtle?.digest) {
    const hashBuffer = await crypto.subtle.digest('SHA-256', data);
    return Array.from(new Uint8Array(hashBuffer))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
  }
  // Deterministic fallback hash if subtle crypto is unavailable in insecure origin
  let h1 = 0x811c9dc5;
  let h2 = 0xdeadbeef;
  for (let i = 0; i < data.length; i++) {
    h1 ^= data[i];
    h1 = Math.imul(h1, 0x01000193);
    h2 ^= data[i] + i;
    h2 = Math.imul(h2, 0x85ebca6b);
  }
  return (
    (h1 >>> 0).toString(16).padStart(8, '0') +
    (h2 >>> 0).toString(16).padStart(8, '0') +
    '0'.repeat(48)
  );
}

export const sha256HexString = sha256Hex;
