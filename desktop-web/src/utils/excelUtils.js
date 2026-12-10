import readXlsxFile from 'read-excel-file/browser';
import writeXlsxFile from 'write-excel-file/browser';
import {
  normalizeArabicDigits,
  normalizeArabicName,
  normalizeSectionKey,
  normalizeStudentCode,
  parseSectionRange
} from './arabicNormalize';
import {
  OFFICIAL_RENEWABLE_DEPT,
  OFFICIAL_RENEWABLE_SEASON,
  OFFICIAL_RENEWABLE_SECTION_SCOPE,
  OFFICIAL_RENEWABLE_YEAR
} from '../data/timetablePreset';

export function normalizeScheduleImportUrl(rawUrl = '') {
  const trimmed = String(rawUrl || '').trim();
  if (!trimmed) return '';
  const sheetMatch = trimmed.match(/^https:\/\/docs\.google\.com\/spreadsheets\/d\/([a-zA-Z0-9_-]+)(\/.*)?$/);
  if (sheetMatch && !/output=csv|format=csv/i.test(trimmed)) {
    const gidMatch = trimmed.match(/gid=(\d+)/);
    const gid = gidMatch ? `&gid=${gidMatch[1]}` : '';
    return `https://docs.google.com/spreadsheets/d/${sheetMatch[1]}/export?format=csv${gid}`;
  }
  return trimmed;
}

export function parseCsvText(rawText = '') {
  let text = String(rawText || '');
  if (text.startsWith('\uFEFF')) text = text.slice(1);
  const firstLine = text.split(/\r?\n/).find((l) => l.trim().length > 0) || '';
  const delimiter =
    (firstLine.match(/;/g) || []).length > (firstLine.match(/,/g) || []).length ? ';' : ',';

  const rows = [];
  let row = [];
  let field = '';
  let inQuotes = false;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          field += '"';
          i++;
        } else {
          inQuotes = false;
        }
      } else {
        field += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === delimiter) {
      row.push(field.trim());
      field = '';
    } else if (ch === '\n') {
      row.push(field.trim());
      field = '';
      if (row.some((c) => c.length > 0)) rows.push(row);
      row = [];
    } else if (ch !== '\r') {
      field += ch;
    }
  }
  row.push(field.trim());
  if (row.some((c) => c.length > 0)) rows.push(row);
  return rows;
}

export async function readSpreadsheetFile(file) {
  const name = String(file?.name || '').toLowerCase();
  if (name.endsWith('.csv') || name.endsWith('.txt')) {
    const text = await file.text();
    return parseCsvText(text);
  }
  const rows = await readXlsxFile(file);
  return rows.map((r) => r.map((cell) => (cell === null || cell === undefined ? '' : String(cell).trim())));
}

export async function fetchScheduleRowsFromUrl(rawUrl) {
  const targetUrl = normalizeScheduleImportUrl(rawUrl);
  if (!targetUrl.startsWith('https://')) {
    throw new Error('يجب أن يبدأ الرابط بـ https://');
  }
  const resp = await fetch(targetUrl);
  if (!resp.ok) {
    throw new Error(`تعذر جلب الملف (${resp.status})`);
  }
  const contentType = String(resp.headers.get('content-type') || '').toLowerCase();
  if (contentType.includes('spreadsheetml') || targetUrl.toLowerCase().endsWith('.xlsx')) {
    const blob = await resp.blob();
    const rows = await readXlsxFile(blob);
    return rows.map((r) => r.map((c) => (c === null || c === undefined ? '' : String(c).trim())));
  }
  const text = await resp.text();
  if (/^\s*<!doctype\s+html/i.test(text) || /^\s*<html/i.test(text)) {
    throw new Error('الرابط يعرض صفحة HTML بدلاً من ملف CSV أو Excel مباشرة.');
  }
  return parseCsvText(text);
}

export async function fetchTimetableInputFromUrl(rawUrl, defaults = {}) {
  const targetUrl = normalizeScheduleImportUrl(rawUrl);
  if (!targetUrl.startsWith('https://')) {
    throw new Error('يجب أن يبدأ الرابط بـ https://');
  }
  const resp = await fetch(targetUrl);
  if (!resp.ok) {
    throw new Error(`تعذر جلب الجدول (${resp.status})`);
  }
  const contentType = String(resp.headers.get('content-type') || '').toLowerCase();
  if (contentType.includes('spreadsheetml') || targetUrl.toLowerCase().endsWith('.xlsx')) {
    const blob = await resp.blob();
    const rows = await readXlsxFile(blob);
    const cleaned = rows.map((r) => r.map((c) => (c === null || c === undefined ? '' : String(c).trim())));
    return parseTimetableFromRows(cleaned, defaults);
  }
  const text = await resp.text();
  if (/^\s*<!doctype\s+html/i.test(text) || /^\s*<html/i.test(text)) {
    throw new Error('الرابط يعرض صفحة HTML بدلاً من ملف CSV أو JSON مباشرة.');
  }
  return parseTimetableInput(text, defaults);
}

export function parseRosterRows(rawRows = []) {
  if (!rawRows.length) return [];
  const header = rawRows[0].map((c) => normalizeArabicName(c));
  const findCol = (...aliases) =>
    header.findIndex((col) => aliases.some((a) => col === a || col.includes(a)));

  const codeIdx = findCol('كود', 'studentcode', 'code', 'الرقم الجامعي', 'id');
  const nameIdx = findCol('اسم الطالب', 'الاسم', 'studentname', 'name');
  const deptIdx = findCol('القسم', 'التخصص', 'department', 'dept');
  const yearIdx = findCol('الفرقة', 'الفرقه', 'السنة', 'السنه', 'year', 'academicyear');
  const secIdx = findCol('السكشن', 'الشعبة', 'الشعبه', 'section');

  const hasHeader = codeIdx >= 0 || nameIdx >= 0;
  const start = hasHeader ? 1 : 0;
  const cCode = codeIdx >= 0 ? codeIdx : 0;
  const cName = nameIdx >= 0 ? nameIdx : 1;
  const cDept = deptIdx >= 0 ? deptIdx : hasHeader ? -1 : 2;
  const cYear = yearIdx >= 0 ? yearIdx : hasHeader ? -1 : 3;
  const cSec = secIdx >= 0 ? secIdx : hasHeader ? -1 : 4;

  const map = new Map();
  for (let i = start; i < rawRows.length; i++) {
    const r = rawRows[i] || [];
    const code = normalizeStudentCode(r[cCode] || '');
    const rawName = String(r[cName] || '').trim();
    const normName = normalizeArabicName(rawName);
    if (code.length < 2 || normName.length < 2) continue;
    map.set(code, {
      studentCode: code,
      studentName: rawName.slice(0, 80),
      normalizedName: normName.slice(0, 80),
      departmentName: cDept >= 0 && r[cDept] ? String(r[cDept]).trim().slice(0, 80) : null,
      academicYear: cYear >= 0 && r[cYear] ? String(r[cYear]).trim().slice(0, 40) : null,
      sectionName: cSec >= 0 && r[cSec] ? String(r[cSec]).trim().slice(0, 40) : null
    });
  }
  return Array.from(map.values());
}

function dayNameEnglish(dayOfWeek) {
  return ['Saturday', 'Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday'][dayOfWeek] || 'Saturday';
}

function inferSlotType(sectionScope = '', subject = '', location = '') {
  const secKey = normalizeSectionKey(sectionScope);
  const combined = normalizeArabicName(`${subject} ${location}`);
  if (secKey === 'ALL') return 'LECTURE';
  if (parseSectionRange(sectionScope) || secKey.startsWith('sec_')) return 'SECTION';
  if (combined.includes('lab') || combined.includes('معمل')) return 'SECTION';
  return 'LECTURE';
}

function parseScheduleType(raw = '') {
  const norm = normalizeArabicName(raw);
  if (norm.includes('سكشن') || norm.includes('معمل') || norm.includes('section') || norm.includes('lab')) {
    return 'SECTION';
  }
  if (norm.includes('اسينمنت') || norm.includes('تكليف') || norm.includes('واجب') || norm.includes('assignment')) {
    return 'ASSIGNMENT';
  }
  if (norm.includes('امتحان') || norm.includes('اختبار') || norm.includes('exam') || norm.includes('quiz')) {
    return 'EXAM';
  }
  return 'LECTURE';
}

function parseDayOfWeekOrNull(raw = '') {
  const norm = normalizeArabicName(raw);
  if (norm !== '' && !Number.isNaN(Number(norm))) {
    const num = Number(norm);
    if (Number.isInteger(num) && num >= 0 && num <= 6) return num;
  }
  if (norm.includes('سبت') || norm.includes('sat')) return 0;
  if (norm.includes('احد') || norm.includes('sun')) return 1;
  if (norm.includes('اثنين') || norm.includes('mon')) return 2;
  if (norm.includes('ثلاث') || norm.includes('tue')) return 3;
  if (norm.includes('اربع') || norm.includes('wed')) return 4;
  if (norm.includes('خميس') || norm.includes('thu')) return 5;
  if (norm.includes('جمع') || norm.includes('fri')) return 6;
  return null;
}

function parseDayOfWeek(raw = '') {
  const parsed = parseDayOfWeekOrNull(raw);
  return parsed === null ? 0 : parsed;
}

function findScheduleHeaderRowIndex(rawRows = []) {
  const limit = Math.min(10, rawRows.length);
  for (let i = 0; i < limit; i++) {
    const cols = (rawRows[i] || []).map((c) => normalizeArabicName(c));
    const hasDay = cols.some((c) => c.includes('اليوم') || c === 'day' || c.includes('day'));
    const hasSubject = cols.some(
      (c) =>
        c.includes('الماده') ||
        c.includes('المقرر') ||
        c.includes('title') ||
        c.includes('course') ||
        c.includes('subject')
    );
    const hasSection = cols.some((c) => c.includes('السكشن') || c.includes('النطاق') || c.includes('section'));
    const hasLocation = cols.some(
      (c) => c.includes('القاعه') || c.includes('المدرج') || c.includes('room') || c.includes('hall')
    );
    const hasInstructor = cols.some(
      (c) => c.includes('المحاضر') || c.includes('الدكتور') || c.includes('المعيد') || c.includes('instructor')
    );
    const score = [hasDay, hasSubject, hasSection, hasLocation, hasInstructor].filter(Boolean).length;
    if (score >= 2) return i;
  }
  return -1;
}

function isSummaryOrFooterRow(row = []) {
  const joined = normalizeArabicName((row || []).join(' '));
  return (
    joined.includes('اجمالي الفترات') ||
    joined.includes('اجمالي الحصص') ||
    joined.includes('total periods') ||
    joined.includes('فتره دراسيه')
  );
}

export function parseScheduleRows(rawRows = []) {
  if (!rawRows.length) return [];
  const headerRowIdx = findScheduleHeaderRowIndex(rawRows);
  const hasHeader = headerRowIdx >= 0;
  const header = hasHeader ? (rawRows[headerRowIdx] || []).map((c) => normalizeArabicName(c)) : [];
  const findColExcluding = (excluded, ...aliases) =>
    header.findIndex((col, idx) => !excluded.has(idx) && aliases.some((a) => col === a || col.includes(a)));

  const dayIdx = hasHeader ? findColExcluding(new Set(), 'اليوم', 'day') : -1;
  const secIdx = hasHeader
    ? findColExcluding(new Set([dayIdx]), 'السكشن', 'النطاق', 'الشعبه', 'section', 'scope')
    : -1;
  const titleIdx = hasHeader
    ? findColExcluding(new Set([dayIdx, secIdx]), 'الماده', 'العنوان', 'المقرر', 'title', 'course', 'subject')
    : -1;
  const typeIdx = hasHeader
    ? findColExcluding(new Set([dayIdx, secIdx, titleIdx]), 'النوع', 'نوع الحصه', 'type')
    : -1;
  const instIdx = hasHeader
    ? findColExcluding(
        new Set([dayIdx, secIdx, titleIdx, typeIdx]),
        'الدكتور',
        'المحاضر',
        'المعيد',
        'instructor',
        'doctor',
        'lecturer',
        'ta'
      )
    : -1;
  const locIdx = hasHeader
    ? findColExcluding(
        new Set([dayIdx, secIdx, titleIdx, typeIdx, instIdx]),
        'القاعه',
        'المدرج',
        'المعمل',
        'المكان',
        'location',
        'hall',
        'room',
        'lab'
      )
    : -1;
  const startIdx = hasHeader
    ? findColExcluding(new Set([dayIdx, secIdx, titleIdx]), 'من', 'البدايه', 'وقت البدء', 'start')
    : -1;
  const endIdx = hasHeader
    ? findColExcluding(new Set([dayIdx, secIdx, titleIdx]), 'الي', 'النهايه', 'وقت الانتهاء', 'end')
    : -1;
  const deptIdx = hasHeader
    ? findColExcluding(new Set([titleIdx]), 'القسم', 'التخصص', 'department', 'dept')
    : -1;
  const yearIdx = hasHeader
    ? findColExcluding(new Set([titleIdx]), 'الفرقه', 'السنه', 'year', 'academicyear')
    : -1;
  const urlIdx = hasHeader ? findColExcluding(new Set(), 'الرابط', 'رابط', 'link', 'url') : -1;

  const start = hasHeader ? headerRowIdx + 1 : 0;
  const cTitle = titleIdx >= 0 ? titleIdx : 0;
  const cType = typeIdx >= 0 ? typeIdx : hasHeader ? -1 : 1;
  const cDay = dayIdx >= 0 ? dayIdx : 2;
  const cStart = startIdx >= 0 ? startIdx : hasHeader ? -1 : 3;
  const cEnd = endIdx >= 0 ? endIdx : hasHeader ? -1 : 4;
  const cLoc = locIdx >= 0 ? locIdx : hasHeader ? -1 : 5;
  const cInst = instIdx >= 0 ? instIdx : hasHeader ? -1 : 6;
  const cDept = deptIdx >= 0 ? deptIdx : hasHeader ? -1 : 7;
  const cYear = yearIdx >= 0 ? yearIdx : hasHeader ? -1 : 8;
  const cSec = secIdx >= 0 ? secIdx : hasHeader ? -1 : 9;
  const cUrl = urlIdx >= 0 ? urlIdx : -1;

  const out = [];
  for (let i = start; i < rawRows.length; i++) {
    const r = rawRows[i] || [];
    if (isSummaryOrFooterRow(r)) continue;
    const title = String(r[cTitle] || '').trim();
    if (title.length < 2) continue;
    const parsedDay = parseDayOfWeekOrNull(r[cDay] || '');
    if (parsedDay === null && hasHeader) continue;
    const dayOfWeek = parsedDay === null ? 0 : parsedDay;
    const sectionName = cSec >= 0 && r[cSec] ? String(r[cSec]).trim().slice(0, 60) : null;
    const rawType = cType >= 0 ? String(r[cType] || '').trim() : '';
    const rawLoc = cLoc >= 0 ? String(r[cLoc] || '').trim() : '';
    const itemType = rawType ? parseScheduleType(rawType) : inferSlotType(sectionName || '', title, rawLoc);
    const startTimeText = cStart >= 0 ? normalizeArabicDigits(r[cStart] || '').trim() : '';
    const endTimeText = cEnd >= 0 ? normalizeArabicDigits(r[cEnd] || '').trim() : '';
    const locationOrMode = rawLoc || (itemType === 'SECTION' ? 'معمل / سكشن' : 'مدرج');
    const instructorName = cInst >= 0 && r[cInst] ? String(r[cInst]).trim().slice(0, 100) : null;
    const departmentName = cDept >= 0 && r[cDept] ? String(r[cDept]).trim().slice(0, 80) : null;
    const academicYear = cYear >= 0 && r[cYear] ? String(r[cYear]).trim().slice(0, 40) : null;
    const videoUrl =
      cUrl >= 0 && String(r[cUrl] || '').trim().startsWith('https://')
        ? String(r[cUrl]).trim()
        : null;

    out.push({
      title: title.slice(0, 120),
      itemType,
      dayOfWeek,
      startTimeText: startTimeText.slice(0, 30),
      endTimeText: endTimeText.slice(0, 30),
      locationOrMode: locationOrMode.slice(0, 100),
      instructorName,
      departmentName,
      academicYear,
      sectionName,
      videoUrl
    });
  }
  return out;
}

export function parseTimetableFromRows(
  rawRows = [],
  {
    defaultDepartment = OFFICIAL_RENEWABLE_DEPT,
    defaultYear = OFFICIAL_RENEWABLE_YEAR,
    defaultSeason = OFFICIAL_RENEWABLE_SEASON,
    defaultSectionScope = OFFICIAL_RENEWABLE_SECTION_SCOPE
  } = {}
) {
  const headerIdx = findScheduleHeaderRowIndex(rawRows);
  const bannerLines =
    headerIdx > 0
      ? rawRows
          .slice(0, headerIdx)
          .map((row) => (row || []).find((c) => String(c || '').trim().length > 0))
          .filter(Boolean)
          .map((c) => String(c).trim())
      : [];
  const parsedTitle =
    bannerLines[0] && bannerLines[0].length >= 4
      ? bannerLines[0]
      : `الجدول الدراسي — ${defaultYear} (${defaultDepartment})`;
  const parsedSubtitle = bannerLines[1] || '';

  const parsedRows = parseScheduleRows(rawRows).slice(0, 120);
  const inferredDept = parsedRows.find((r) => r.departmentName)?.departmentName || defaultDepartment;
  const inferredYear = parsedRows.find((r) => r.academicYear)?.academicYear || defaultYear;
  const nonAllScope = parsedRows.find(
    (r) => r.sectionName && normalizeSectionKey(r.sectionName) !== 'ALL'
  )?.sectionName;
  const inferredSectionScope = nonAllScope || defaultSectionScope;

  const entries = parsedRows.map((item, idx) => {
    const scopeText = item.sectionName || 'ALL';
    return {
      academicYear: item.academicYear || inferredYear,
      departmentName: item.departmentName || inferredDept,
      sectionScope: scopeText,
      sectionKey: normalizeSectionKey(scopeText),
      dayOfWeek: item.dayOfWeek,
      dayName: dayNameEnglish(item.dayOfWeek),
      slotType: item.itemType,
      subject: item.title,
      instructorName: item.instructorName || '-',
      roomOrLab: item.locationOrMode || '-',
      startTimeText: item.startTimeText || '',
      endTimeText: item.endTimeText || '',
      orderIndex: idx
    };
  });

  return {
    title: parsedTitle.slice(0, 160),
    universitySubtitle: parsedSubtitle.slice(0, 180),
    departmentName: String(inferredDept).slice(0, 80),
    academicYear: String(inferredYear).slice(0, 40),
    academicSeason: String(defaultSeason).slice(0, 30),
    sectionScope: String(inferredSectionScope).slice(0, 60),
    entries
  };
}

export function parseTimetableJsonText(
  rawJson = '',
  {
    defaultDepartment = OFFICIAL_RENEWABLE_DEPT,
    defaultYear = OFFICIAL_RENEWABLE_YEAR,
    defaultSeason = OFFICIAL_RENEWABLE_SEASON,
    defaultSectionScope = OFFICIAL_RENEWABLE_SECTION_SCOPE
  } = {}
) {
  const trimmed = String(rawJson || '').trim().replace(/^\uFEFF/, '');
  const parsed = JSON.parse(trimmed);
  const rootObj = Array.isArray(parsed) ? null : parsed;
  const arr = Array.isArray(parsed)
    ? parsed
    : rootObj?.entries || rootObj?.periods || rootObj?.slots || rootObj?.schedule || [];

  const departmentName = String(rootObj?.departmentName || '').trim() || defaultDepartment;
  const academicYear = String(rootObj?.academicYear || '').trim() || defaultYear;
  const academicSeason = String(rootObj?.academicSeason || '').trim() || defaultSeason;
  const sectionScope = String(rootObj?.sectionScope || '').trim() || defaultSectionScope;
  const title =
    String(rootObj?.title || '').trim() || `الجدول الدراسي — ${academicYear} (${departmentName})`;
  const universitySubtitle = String(rootObj?.universitySubtitle || '').trim();

  const entries = [];
  for (let i = 0; i < Math.min(arr.length, 120); i++) {
    const item = arr[i];
    if (!item || typeof item !== 'object') continue;
    const subject = String(item.subject || item.title || item.course || '').trim();
    if (subject.length < 2) continue;
    const dayRaw =
      item.dayOfWeek !== undefined && item.dayOfWeek !== null && item.dayOfWeek !== ''
        ? String(item.dayOfWeek)
        : String(item.dayName || item.day || '');
    const dayOfWeek = parseDayOfWeek(dayRaw);
    const slotSectionScope = String(
      item.sectionScope || item.sectionName || item.section || 'ALL'
    ).trim();
    const instructorName = String(
      item.instructorName || item.instructor || item.doctor || '-'
    ).trim() || '-';
    const roomOrLab = String(
      item.roomOrLab || item.locationOrMode || item.room || item.hall || '-'
    ).trim() || '-';
    const rawType = String(item.slotType || item.type || '').trim();
    const slotType = rawType
      ? parseScheduleType(rawType)
      : inferSlotType(slotSectionScope, subject, roomOrLab);

    entries.push({
      academicYear: String(item.academicYear || academicYear).slice(0, 40),
      departmentName: String(item.departmentName || departmentName).slice(0, 80),
      sectionScope: slotSectionScope.slice(0, 60),
      sectionKey: normalizeSectionKey(slotSectionScope),
      dayOfWeek,
      dayName: dayNameEnglish(dayOfWeek),
      slotType,
      subject: subject.slice(0, 120),
      instructorName: instructorName.slice(0, 100),
      roomOrLab: roomOrLab.slice(0, 100),
      startTimeText: String(item.startTimeText || item.start || '').slice(0, 30),
      endTimeText: String(item.endTimeText || item.end || '').slice(0, 30),
      orderIndex: Number.isInteger(item.orderIndex) ? item.orderIndex : i
    });
  }

  return {
    title: title.slice(0, 160),
    universitySubtitle: universitySubtitle.slice(0, 180),
    departmentName: departmentName.slice(0, 80),
    academicYear: academicYear.slice(0, 40),
    academicSeason: academicSeason.slice(0, 30),
    sectionScope: sectionScope.slice(0, 60),
    entries
  };
}

export function parseTimetableInput(rawText = '', defaults = {}) {
  const trimmed = String(rawText || '').trim().replace(/^\uFEFF/, '');
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    return parseTimetableJsonText(trimmed, defaults);
  }
  const rows = parseCsvText(trimmed);
  return parseTimetableFromRows(rows, defaults);
}

export function serializeTimetableToJson(timetable) {
  if (!timetable) return '[]';
  const payload = {
    title: timetable.title || '',
    universitySubtitle: timetable.universitySubtitle || '',
    departmentName: timetable.departmentName || '',
    academicYear: timetable.academicYear || '',
    academicSeason: timetable.academicSeason || '',
    sectionScope: timetable.sectionScope || 'ALL',
    entries: (timetable.entries || []).map((slot) => ({
      academicYear: slot.academicYear,
      departmentName: slot.departmentName,
      sectionScope: slot.sectionScope,
      dayOfWeek: slot.dayOfWeek,
      dayName: slot.dayName,
      slotType: slot.slotType,
      subject: slot.subject,
      instructorName: slot.instructorName,
      roomOrLab: slot.roomOrLab,
      ...(slot.startTimeText ? { startTimeText: slot.startTimeText } : {}),
      ...(slot.endTimeText ? { endTimeText: slot.endTimeText } : {})
    }))
  };
  return JSON.stringify(payload, null, 2);
}

export function serializeTimetableToCsv(timetable) {
  if (!timetable) return '';
  const q = (v) => {
    const s = String(v ?? '');
    return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  const lines = [`${q(timetable.title || '')},,,,`];
  if (timetable.universitySubtitle) {
    lines.push(`${q(timetable.universitySubtitle)},,,,`);
  }
  lines.push('اليوم,السكشن / النطاق,المادة / المعمل,المحاضر / المعيد,القاعة / المعمل');
  (timetable.entries || []).forEach((slot) => {
    lines.push(
      `${q(slot.dayName)},${q(slot.sectionScope)},${q(slot.subject)},${q(slot.instructorName)},${q(slot.roomOrLab)}`
    );
  });
  lines.push(`إجمالي الفترات الدراسية,,,,${(timetable.entries || []).length} فترة دراسية`);
  return lines.join('\n');
}

function neutralizeSpreadsheetCell(val) {
  const s = String(val ?? '');
  const trimmed = s.trimStart();
  if (trimmed && ['=', '+', '-', '@', '\t', '\r'].includes(trimmed[0])) {
    return `'${s}`;
  }
  return s;
}

function makeStyledCells(headers, rows) {
  const headerRow = headers.map((h) => ({
    value: String(h),
    type: String,
    fontWeight: 'bold',
    backgroundColor: '#13172A',
    color: '#F59E0B'
  }));
  const bodyRows = rows.map((row) =>
    row.map((val) => ({
      value: neutralizeSpreadsheetCell(val),
      type: String
    }))
  );
  return [headerRow, ...bodyRows];
}

export async function downloadScheduleTemplateXlsx() {
  const headers = ['المادة', 'النوع', 'اليوم', 'من', 'إلى', 'المدرج / المعمل', 'المحاضر / المعيد', 'القسم', 'الفرقة', 'السكشن'];
  const rows = [
    ['طاقة شمسية', 'محاضرة', 'السبت', '09:00', '11:00', 'مدرج 1', 'د. أحمد علي', 'طاقة متجددة', 'الفرقة الثالثة', 'ALL'],
    ['تطبيقات دوائر قوى', 'سكشن', 'الأحد', '11:30', '01:00', 'معمل 3', 'م. سارة محمود', 'طاقة متجددة', 'الفرقة الثالثة', 'سكشن 1']
  ];
  await writeXlsxFile(makeStyledCells(headers, rows), {
    fileName: 'unicore_schedule_template.xlsx',
    sheet: 'Schedule'
  });
}

export async function downloadRosterTemplateXlsx() {
  const headers = ['كود الطالب', 'اسم الطالب', 'القسم', 'الفرقة', 'السكشن'];
  const rows = [
    ['2023001', 'أحمد محمد علي', 'طاقة متجددة', 'الفرقة الثالثة', 'سكشن 1'],
    ['2023002', 'فاطمة حسن إبراهيم', 'طاقة متجددة', 'الفرقة الثالثة', 'سكشن 2']
  ];
  await writeXlsxFile(makeStyledCells(headers, rows), {
    fileName: 'unicore_student_roster_template.xlsx',
    sheet: 'Roster'
  });
}

export async function exportAttendanceReportXlsx({ session, records = [], isArabic = true }) {
  const safeCourse = String(session?.courseName || 'attendance')
    .replace(/[^A-Za-z0-9\u0600-\u06FF_-]/g, '_')
    .slice(0, 24);
  const stampDate = new Date(session?.startedAtMillis || Date.now());
  const datePart = stampDate.toISOString().slice(0, 10);
  const fileName = `UniCore_Attendance_${safeCourse}_${datePart}.xlsx`;

  const headers = isArabic
    ? ['كود الطالب', 'اسم الطالب', 'القسم', 'السكشن', 'المادة', 'التاريخ', 'وقت الحضور', 'الحالة']
    : ['Student Code', 'Student Name', 'Department', 'Section', 'Course', 'Date', 'Check-in Time', 'Status'];

  const rows = [...records]
    .sort((a, b) => (a.checkInAtMillis || 0) - (b.checkInAtMillis || 0))
    .map((rec) => {
      const dt = new Date(rec.checkInMillis || rec.checkInAtMillis || session?.startedAtMillis || Date.now());
      const dateStr = dt.toISOString().slice(0, 10);
      const timeStr = dt.toTimeString().slice(0, 8);
      const st = String(rec.status || 'PRESENT').toUpperCase();
      const statusLabel =
        st === 'LATE'
          ? isArabic ? 'متأخر' : 'Late'
          : st === 'EXCUSED'
            ? isArabic ? 'بعذر' : 'Excused'
            : isArabic ? 'حاضر' : 'Present';
      return [
        rec.studentCode || '-',
        rec.studentName || '-',
        rec.departmentName || session?.departmentName || '-',
        rec.sectionName || session?.sectionName || '-',
        session?.courseName || '-',
        dateStr,
        timeStr,
        statusLabel
      ];
    });

  await writeXlsxFile(makeStyledCells(headers, rows), {
    fileName,
    sheet: 'Attendance'
  });
  return fileName;
}

export function launchEmailDraft({
  recipientEmail = '',
  toEmail = '',
  session = null,
  attendeeCount = 0,
  fileName = '',
  isArabic = true,
  subject = '',
  body = ''
}) {
  const emailTarget = recipientEmail || toEmail || '';
  const resolvedSubject =
    subject ||
    (session
      ? isArabic
        ? `تقرير حضور ${session.courseName || ''} — ${session.sessionDateKey || ''}`
        : `Attendance Report: ${session.courseName || ''} (${session.sessionDateKey || ''})`
      : '');
  const resolvedBody =
    body ||
    (session
      ? isArabic
        ? `مرحباً دكتور،\n\nمرفق ملف الحضور: ${fileName || 'attendance.xlsx'}\nالمادة: ${session.courseName || '-'}\nالتاريخ: ${session.sessionDateKey || '-'}\nإجمالي الحضور: ${attendeeCount}\n\nيرجى إرفاق ملف Excel الذي تم تنزيله قبل الإرسال.`
        : `Hello Doctor,\n\nAttached is the attendance sheet: ${fileName || 'attendance.xlsx'}\nCourse: ${session.courseName || '-'}\nDate: ${session.sessionDateKey || '-'}\nTotal Attendees: ${attendeeCount}\n\nPlease attach the downloaded Excel file before sending.`
      : '');
  const params = new URLSearchParams();
  if (resolvedSubject) params.set('subject', resolvedSubject);
  if (resolvedBody) params.set('body', resolvedBody);
  const query = params.toString();
  const href = `mailto:${encodeURIComponent(emailTarget)}${query ? `?${query}` : ''}`;
  window.open(href, '_blank', 'noopener,noreferrer');
}
