import React, { useEffect, useRef, useState } from 'react';
import QRCode from 'qrcode';
import jsQR from 'jsqr';
import { QrCode, ScanLine, RefreshCw, Download, UserPlus, CheckCircle2, X } from 'lucide-react';
import { encodeQrPayload } from '../utils/arabicNormalize';
import { exportAttendanceReportXlsx, launchEmailDraft } from '../utils/excelUtils';

export function HostAttendanceQrModal({
  session,
  records = [],
  t,
  onRotateToken,
  onManualAdd,
  onEndSession,
  onResolveHostEmail,
  onClose
}) {
  const [secondsLeft, setSecondsLeft] = useState(20);
  const [qrDataUrl, setQrDataUrl] = useState('');
  const [manualCode, setManualCode] = useState('');
  const [manualName, setManualName] = useState('');
  const [manualStatus, setManualStatus] = useState('PRESENT');
  const [exporting, setExporting] = useState(false);

  const isLive = session?.status === 'active';

  useEffect(() => {
    if (!session || !isLive || !session.activeToken) {
      setQrDataUrl('');
      return;
    }
    const payload = encodeQrPayload(
      session.id,
      session.activeToken,
      session.tokenExpiresAtMillis
    );
    QRCode.toDataURL(payload, { width: 260, margin: 1 })
      .then(setQrDataUrl)
      .catch(() => setQrDataUrl(''));
  }, [session?.id, session?.activeToken, session?.tokenSeq, session?.tokenExpiresAtMillis, isLive]);

  useEffect(() => {
    if (!session?.id || !isLive) return undefined;
    setSecondsLeft(20);
    const id = setInterval(() => {
      setSecondsLeft((prev) => {
        if (prev <= 1) {
          onRotateToken?.(session);
          return 20;
        }
        return prev - 1;
      });
    }, 1000);
    return () => clearInterval(id);
  }, [session?.id, isLive, session?.tokenSeq]);

  if (!session) return null;

  const handleEndAndExport = async () => {
    setExporting(true);
    try {
      const archiveName = `attendance_${(session.courseName || 'course')
        .replace(/[^a-zA-Z0-9\u0600-\u06FF_-]+/g, '_')
        .slice(0, 30)}_${session.sessionDateKey || new Date().toISOString().slice(0, 10)}.xlsx`;
      if (isLive && onEndSession) {
        await onEndSession(session, records.length, archiveName);
      }
      const downloaded = await exportAttendanceReportXlsx({
        session,
        records,
        isArabic: t.language === 'ARABIC'
      });
      const hostEmail = (await onResolveHostEmail?.(session)) || session.hostEmail || '';
      launchEmailDraft({
        recipientEmail: hostEmail,
        session,
        attendeeCount: records.length,
        fileName: downloaded,
        isArabic: t.language === 'ARABIC'
      });
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-panel" style={{ maxWidth: 640, width: '95%' }} onClick={(e) => e.stopPropagation()}>
        <div className="row-between">
          <div className="row-gap" style={{ minWidth: 0 }}>
            <QrCode size={22} color="#F59E0B" />
            <div style={{ minWidth: 0 }}>
              <h3 style={{ margin: 0 }}>{session.courseName || t.attendanceSessionTitle}</h3>
              <p className="muted" style={{ margin: 0, fontSize: '0.78rem' }}>
                {[session.sessionDateKey, session.academicYear, session.sectionName].filter(Boolean).join(' • ')}
              </p>
            </div>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label={t.cancelAction}>
            <X size={18} />
          </button>
        </div>

        {isLive && qrDataUrl ? (
          <div className="m3-subsurface" style={{ alignItems: 'center', gap: 10, padding: '16px 12px' }}>
            <div style={{ background: '#ffffff', padding: 10, borderRadius: 14 }}>
              <img src={qrDataUrl} alt={t.attendanceQrCodeDesc} style={{ width: 210, height: 210, display: 'block' }} />
            </div>
            <div className="m3-progress-track" style={{ width: '78%' }}>
              <div
                className="m3-progress-fill"
                style={{ width: `${(secondsLeft / 20) * 100}%`, background: 'var(--gold)' }}
              />
            </div>
            <div className="row-gap" style={{ fontSize: '0.82rem', color: 'var(--gold)', fontWeight: 700 }}>
              <span>{t.qrAutoRotateNote} ({secondsLeft}s • #{session.tokenSeq || 1})</span>
              <button
                type="button"
                className="icon-btn tonal"
                style={{ width: 32, height: 32 }}
                onClick={() => onRotateToken?.(session)}
                title={t.refreshQrAction}
              >
                <RefreshCw size={14} />
              </button>
            </div>
          </div>
        ) : null}

        <div className="row-between">
          <div className="row-gap" style={{ fontWeight: 700 }}>
            <CheckCircle2 size={18} color="#10B981" />
            <span>{t.attendeesCountLabel}: {records.length}</span>
          </div>
          <span className={`pill ${isLive ? 'pill-primary' : 'pill-secondary'}`}>
            {isLive ? t.lectureStatusLive : t.lectureStatusEnded}
          </span>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1.2fr auto auto', gap: 8, alignItems: 'center' }}>
          <input
            className="m3-input"
            value={manualCode}
            onChange={(e) => setManualCode(e.target.value)}
            placeholder={t.studentCodeLabel}
          />
          <input
            className="m3-input"
            value={manualName}
            onChange={(e) => setManualName(e.target.value)}
            placeholder={t.inviteNameLabel}
          />
          <select className="m3-input" style={{ width: 'auto' }} value={manualStatus} onChange={(e) => setManualStatus(e.target.value)}>
            <option value="PRESENT">{t.statusPresent}</option>
            <option value="LATE">{t.statusLate}</option>
            <option value="EXCUSED">{t.statusExcused}</option>
          </select>
          <button
            type="button"
            className="btn btn-primary"
            style={{ padding: '8px 12px', minHeight: 42 }}
            disabled={!manualCode.trim() || !manualName.trim()}
            onClick={() => {
              onManualAdd?.(session, manualCode, manualName, manualStatus);
              setManualCode('');
              setManualName('');
            }}
            title={t.manualCheckInAction}
          >
            <UserPlus size={16} />
          </button>
        </div>

        <div style={{ maxHeight: 195, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 6 }}>
          {records.length === 0 ? (
            <p className="muted" style={{ fontSize: '0.84rem', margin: '4px 0' }}>{t.noAttendeesYet}</p>
          ) : (
            records.map((rec) => (
              <div key={rec.id} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', padding: '8px 12px' }}>
                <div>
                  <strong style={{ fontSize: '0.86rem' }}>{rec.studentName} ({rec.studentCode})</strong>
                  <div className="muted" style={{ fontSize: '0.74rem' }}>
                    {[rec.departmentName, rec.sectionName, new Date(rec.checkInMillis || Date.now()).toLocaleTimeString()].filter(Boolean).join(' • ')}
                  </div>
                </div>
                <span className={`pill ${rec.status === 'LATE' ? 'pill-tertiary' : rec.status === 'EXCUSED' ? 'pill-secondary' : 'pill-primary'}`}>
                  {rec.status === 'LATE' ? t.statusLate : rec.status === 'EXCUSED' ? t.statusExcused : t.statusPresent}
                </span>
              </div>
            ))
          )}
        </div>

        <div className="row-gap" style={{ justifyContent: 'flex-end', flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {t.cancelAction}
          </button>
          <button type="button" className="btn btn-primary" disabled={exporting} onClick={handleEndAndExport}>
            <Download size={16} />
            <span>{isLive ? t.endAndExportAttendanceAction : t.exportAttendanceReportAction}</span>
          </button>
        </div>
      </div>
    </div>
  );
}

export function StudentQrScannerModal({ t, onQrScanned, onClose }) {
  const videoRef = useRef(null);
  const canvasRef = useRef(null);
  const [cameraError, setCameraError] = useState('');
  const [manualInput, setManualInput] = useState('');
  const scannedRef = useRef(false);

  useEffect(() => {
    let stream = null;
    let rafId = null;

    async function startCamera() {
      try {
        if (!navigator.mediaDevices?.getUserMedia) {
          setCameraError(t.cameraPermissionDeniedNote);
          return;
        }
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: { ideal: 'environment' } },
          audio: false
        });
        if (!videoRef.current) return;
        videoRef.current.srcObject = stream;
        await videoRef.current.play();

        const tick = () => {
          if (scannedRef.current) return;
          const video = videoRef.current;
          const canvas = canvasRef.current;
          if (video && canvas && video.readyState === video.HAVE_ENOUGH_DATA) {
            canvas.width = video.videoWidth || 480;
            canvas.height = video.videoHeight || 360;
            const ctx = canvas.getContext('2d', { willReadFrequently: true });
            ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
            const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height);
            const code = jsQR(imageData.data, imageData.width, imageData.height, {
              inversionAttempts: 'dontInvert'
            });
            if (code?.data) {
              scannedRef.current = true;
              onQrScanned?.(code.data);
              return;
            }
          }
          rafId = requestAnimationFrame(tick);
        };
        rafId = requestAnimationFrame(tick);
      } catch {
        setCameraError(t.cameraPermissionDeniedNote);
      }
    }

    startCamera();

    return () => {
      if (rafId) cancelAnimationFrame(rafId);
      if (stream) {
        stream.getTracks().forEach((tr) => tr.stop());
      }
    };
  }, []);

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-panel" style={{ maxWidth: 460, width: '94%' }} onClick={(e) => e.stopPropagation()}>
        <div className="row-between">
          <div className="row-gap">
            <ScanLine size={20} color="#F59E0B" />
            <h3 style={{ margin: 0 }}>{t.scanAttendanceQrAction}</h3>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label={t.cancelAction}>
            <X size={18} />
          </button>
        </div>

        <p className="muted" style={{ fontSize: '0.84rem', margin: 0 }}>{t.scanQrInstructions}</p>

        {cameraError ? (
          <div className="m3-card accent-error" style={{ padding: '10px 12px', color: 'var(--on-error-container)', fontSize: '0.84rem' }}>
            {cameraError}
          </div>
        ) : (
          <div style={{ position: 'relative', borderRadius: 14, overflow: 'hidden', border: '2px solid rgba(245,158,11,0.55)' }}>
            <video ref={videoRef} playsInline muted style={{ width: '100%', maxHeight: 260, objectFit: 'cover', display: 'block' }} />
            <canvas ref={canvasRef} style={{ display: 'none' }} />
          </div>
        )}

        <div className="row-gap">
          <input
            className="m3-input"
            value={manualInput}
            onChange={(e) => setManualInput(e.target.value)}
            placeholder={t.qrPasteFallbackHint}
          />
          <button
            type="button"
            className="btn btn-primary"
            style={{ flexShrink: 0 }}
            disabled={!manualInput.trim()}
            onClick={() => onQrScanned?.(manualInput.trim())}
          >
            {t.confirmAction}
          </button>
        </div>
      </div>
    </div>
  );
}
