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
const SECTION_RANGE_RE = /(?:سيكشن|سكشن|section|sec|group|grp)?[\s\-_#:]*(\d{1,2})\s*(?:[-–—~]|\.\.|الى|إلى|to)\s*(?:سيكشن|سكشن|section|sec|group|grp)?[\s\-_#:]*(\d{1,2})/i;
const GENERAL_SECTION_EXACT = new Set([
  'all', 'الكل', 'كل', 'عام', 'عامه', 'عامة',
  'جميع السكاشن', 'كل السكاشن',
  'محاضره عامه', 'محاضره عامه / السكاشن', 'محاضره عامه / سكاشن',
  'محاضره عامه للسكاشن', 'عام / جميع السكاشن'
]);

export function parseSectionRange(raw = '') {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return null;
  const normalized = normalizeArabicName(trimmed);
  const m = normalized.match(SECTION_RANGE_RE);
  if (!m) return null;
  const start = Number(m[1]);
  const end = Number(m[2]);
  if (!Number.isInteger(start) || !Number.isInteger(end) || start < 1 || end > 50 || start > end) {
    return null;
  }
  return { start, end };
}

export function normalizeSectionKey(raw = '') {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return 'ALL';
  const normalized = normalizeArabicName(trimmed);
  if (
    GENERAL_SECTION_EXACT.has(normalized) ||
    (normalized.includes('محاضره عامه') && normalized.includes('سكاشن')) ||
    normalized.includes('جميع السكاشن') ||
    normalized.includes('all sections')
  ) {
    return 'ALL';
  }
  const range = parseSectionRange(trimmed);
  if (range) {
    return `sec_${range.start}_${range.end}`.slice(0, 40);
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

export function extractSectionNumber(raw = '') {
  const key = normalizeSectionKey(raw);
  if (key === 'ALL') return null;
  const m = key.match(/^(?:sec_)?(\d{1,2})$/i);
  return m ? Number(m[1]) : null;
}

export function sectionsMatch(studentSection, itemSection) {
  const itemKey = normalizeSectionKey(itemSection);
  if (itemKey === 'ALL') return true;
  const itemRange = parseSectionRange(itemSection);
  if (itemRange) {
    const studentRange = parseSectionRange(studentSection);
    if (studentRange) {
      return studentRange.start >= itemRange.start && studentRange.end <= itemRange.end;
    }
    const num = extractSectionNumber(studentSection);
    return num !== null && num >= itemRange.start && num <= itemRange.end;
  }
  const studentKey = normalizeSectionKey(studentSection);
  if (studentKey === 'ALL') return false;
  return studentKey === itemKey;
}

function isRenewableDepartmentName(raw = '') {
  const norm = normalizeArabicName(raw);
  return [
    'طاقه متجدده',
    'الطاقه المتجدده',
    'قسم طاقه متجدده',
    'قسم الطاقه المتجدده',
    'renewable energy',
    're'
  ].includes(norm);
}

export function departmentsMatch(firstDept = '', secondDept = '') {
  const a = String(firstDept || '').trim();
  const b = String(secondDept || '').trim();
  if (!a || !b) return false;
  if (a.toUpperCase() === 'ALL' || b.toUpperCase() === 'ALL') return true;
  if (normalizeArabicName(a) === normalizeArabicName(b)) return true;
  return isRenewableDepartmentName(a) && isRenewableDepartmentName(b);
}

export function isYearOneLabel(raw = '') {
  const norm = normalizeArabicName(raw);
  return [
    'الفرقه الاولي',
    'الفرقه 1',
    'فرقه اولي',
    'سنه اولي',
    'الاولي',
    'year 1',
    '1st year',
    'first year'
  ].includes(norm);
}

export function yearsMatch(firstYear = '', secondYear = '') {
  const a = String(firstYear || '').trim();
  const b = String(secondYear || '').trim();
  if (!a || !b) return false;
  if (a.toUpperCase() === 'ALL' || b.toUpperCase() === 'ALL') return true;
  if (normalizeArabicName(a) === normalizeArabicName(b)) return true;
  return isYearOneLabel(a) && isYearOneLabel(b);
}

export function expandSectionScopeKeys(academicYear = '', sectionScope = '') {
  const cleanYear = String(academicYear || '').trim() || 'ALL';
  const yearVariants = [cleanYear];
  if (isYearOneLabel(cleanYear)) {
    ['الفرقة الأولى', 'Year 1', '1st Year'].forEach((alias) => {
      if (!yearVariants.some((y) => y.toLowerCase() === alias.toLowerCase())) {
        yearVariants.push(alias);
      }
    });
  }
  const range = parseSectionRange(sectionScope);
  const normKey = normalizeSectionKey(sectionScope);
  let sectionTokens = [normKey];
  if (range) {
    sectionTokens = ['ALL'];
    for (let i = range.start; i <= range.end; i++) sectionTokens.push(`sec_${i}`);
  } else if (normKey === 'ALL') {
    sectionTokens = ['ALL'];
    for (let i = 1; i <= 12; i++) sectionTokens.push(`sec_${i}`);
  }
  const combined = [];
  const seen = new Set();
  for (const yr of yearVariants) {
    for (const sec of sectionTokens) {
      const token = `${yr}__${sec}`;
      if (!seen.has(token) && combined.length < 30) {
        seen.add(token);
        combined.push(token);
      }
    }
  }
  return combined;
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
