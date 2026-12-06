import readXlsxFile from 'read-excel-file/browser';
import writeXlsxFile from 'write-excel-file/browser';
import { normalizeArabicDigits, normalizeArabicName, normalizeStudentCode } from './arabicNormalize';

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

function parseDayOfWeek(raw = '') {
  const norm = normalizeArabicName(raw);
  const num = Number(norm);
  if (Number.isInteger(num) && num >= 0 && num <= 6) return num;
  if (norm.includes('سبت') || norm.includes('sat')) return 0;
  if (norm.includes('احد') || norm.includes('sun')) return 1;
  if (norm.includes('اثنين') || norm.includes('mon')) return 2;
  if (norm.includes('ثلاث') || norm.includes('tue')) return 3;
  if (norm.includes('اربع') || norm.includes('wed')) return 4;
  if (norm.includes('خميس') || norm.includes('thu')) return 5;
  if (norm.includes('جمع') || norm.includes('fri')) return 6;
  return 0;
}

export function parseScheduleRows(rawRows = []) {
  if (!rawRows.length) return [];
  const header = rawRows[0].map((c) => normalizeArabicName(c));
  const findCol = (...aliases) =>
    header.findIndex((col) => aliases.some((a) => col === a || col.includes(a)));

  const titleIdx = findCol('الماده', 'المادة', 'العنوان', 'المقرر', 'title', 'course', 'subject');
  const typeIdx = findCol('النوع', 'نوع الحصه', 'type');
  const dayIdx = findCol('اليوم', 'day');
  const startIdx = findCol('من', 'البدايه', 'البداية', 'وقت البدء', 'start');
  const endIdx = findCol('الي', 'إلى', 'النهايه', 'النهاية', 'وقت الانتهاء', 'end');
  const locIdx = findCol('المدرج', 'المعمل', 'المكان', 'القاعه', 'القاعة', 'location', 'hall', 'room');
  const instIdx = findCol('الدكتور', 'المحاضر', 'المعيد', 'instructor', 'doctor', 'lecturer', 'ta');
  const deptIdx = findCol('القسم', 'التخصص', 'department', 'dept');
  const yearIdx = findCol('الفرقه', 'الفرقة', 'year', 'academicyear');
  const secIdx = findCol('السكشن', 'الشعبه', 'الشعبة', 'section');
  const urlIdx = findCol('الرابط', 'رابط', 'link', 'url');

  const hasHeader = titleIdx >= 0 || dayIdx >= 0 || startIdx >= 0;
  const start = hasHeader ? 1 : 0;
  const cTitle = titleIdx >= 0 ? titleIdx : 0;
  const cType = typeIdx >= 0 ? typeIdx : hasHeader ? -1 : 1;
  const cDay = dayIdx >= 0 ? dayIdx : 2;
  const cStart = startIdx >= 0 ? startIdx : 3;
  const cEnd = endIdx >= 0 ? endIdx : 4;
  const cLoc = locIdx >= 0 ? locIdx : 5;
  const cInst = instIdx >= 0 ? instIdx : 6;
  const cDept = deptIdx >= 0 ? deptIdx : hasHeader ? -1 : 7;
  const cYear = yearIdx >= 0 ? yearIdx : hasHeader ? -1 : 8;
  const cSec = secIdx >= 0 ? secIdx : hasHeader ? -1 : 9;
  const cUrl = urlIdx >= 0 ? urlIdx : -1;

  const out = [];
  for (let i = start; i < rawRows.length; i++) {
    const r = rawRows[i] || [];
    const title = String(r[cTitle] || '').trim();
    if (title.length < 2) continue;
    const itemType = parseScheduleType(cType >= 0 ? r[cType] : '');
    const dayOfWeek = parseDayOfWeek(r[cDay] || '');
    const startTimeText = normalizeArabicDigits(r[cStart] || '').trim() || '09:00';
    const endTimeText = normalizeArabicDigits(r[cEnd] || '').trim() || '11:00';
    const locationOrMode =
      String(r[cLoc] || '').trim() || (itemType === 'SECTION' ? 'معمل / سكشن' : 'مدرج');
    const instructorName = r[cInst] ? String(r[cInst]).trim().slice(0, 80) : null;
    const departmentName = cDept >= 0 && r[cDept] ? String(r[cDept]).trim().slice(0, 80) : null;
    const academicYear = cYear >= 0 && r[cYear] ? String(r[cYear]).trim().slice(0, 40) : null;
    const sectionName = cSec >= 0 && r[cSec] ? String(r[cSec]).trim().slice(0, 40) : null;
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
