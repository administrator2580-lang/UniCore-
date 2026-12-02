import { safeUserErrorMessage, validateOptionalHttpsUrl } from '../security/validators';

/**
 * Validates an optional/external HTTPS URL and opens it safely via Electron IPC
 * on Windows Desktop or via window.open(..., 'noopener,noreferrer') in browsers.
 */
export async function openExternalHttpsUrl(url, onError) {
  const check = validateOptionalHttpsUrl(url);
  if (!check.valid || !check.value) {
    onError?.(check.reason || 'Invalid HTTPS URL');
    return false;
  }
  try {
    if (window.unicoreDesktop?.openExternalUrl) {
      await window.unicoreDesktop.openExternalUrl(check.value);
    } else {
      window.open(check.value, '_blank', 'noopener,noreferrer');
    }
    return true;
  } catch (err) {
    onError?.(safeUserErrorMessage(err, 'Failed to open link'));
    return false;
  }
}
