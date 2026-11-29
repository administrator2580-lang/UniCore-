export function formatAssignmentCountdown(dueAtMillis, nowMillis = Date.now(), isArabic = true) {
  const dueMs = Number(dueAtMillis) || 0;
  if (dueMs <= 0) {
    return isArabic ? 'بدون موعد محدد' : 'No fixed deadline';
  }
  const diff = dueMs - nowMillis;
  const absSec = Math.floor(Math.abs(diff) / 1000);
  const days = Math.floor(absSec / 86400);
  const hours = Math.floor((absSec % 86400) / 3600);
  const minutes = Math.floor((absSec % 3600) / 60);

  let durationText;
  if (days > 0) {
    durationText = isArabic ? `${days} ي • ${hours} س • ${minutes} د` : `${days}d ${hours}h ${minutes}m`;
  } else if (hours > 0) {
    durationText = isArabic ? `${hours} س • ${minutes} د` : `${hours}h ${minutes}m`;
  } else if (minutes > 0) {
    durationText = isArabic ? `${minutes} د` : `${minutes}m`;
  } else {
    durationText = isArabic ? 'أقل من دقيقة' : '< 1m';
  }

  if (diff >= 0) {
    return isArabic ? `متبقي ${durationText}` : `${durationText} left`;
  }
  return isArabic ? `متأخر منذ ${durationText}` : `Overdue by ${durationText}`;
}
