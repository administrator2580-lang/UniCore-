import React, { useEffect, useState } from 'react';
import {
  Globe,
  LogIn,
  Moon,
  Sun,
  SunMoon
} from 'lucide-react';
import {
  fetchPublicSystemSettings,
  getCachedPublicSystemSettings
} from '../data/firestoreService';
import {
  formatAuthError,
  getFirebaseRuntimeConfig,
  reinitializeFirebaseClients,
  saveFirebaseOverrideConfig,
  signInWithGoogleUnified
} from '../firebase/config';
/* global __UNICORE_IS_PROD__ */
import { safeUserErrorMessage } from '../security/validators';
import CreditsBanner from './CreditsBanner';
import { UniCoreEmblem, UniCoreWordmark } from './UniCoreLogo';

export default function AuthView({
  strings,
  language,
  themeMode,
  onToggleLanguage,
  onCycleTheme,
  clients,
  onClientsUpdated,
  onShowToast
}) {
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [publicSettings, setPublicSettings] = useState(() => getCachedPublicSystemSettings());
  const [showConfigModal, setShowConfigModal] = useState(() => !clients);
  const initialCfg = getFirebaseRuntimeConfig();
  const [apiKeyInput, setApiKeyInput] = useState(initialCfg.apiKey);
  const [appIdInput, setAppIdInput] = useState(initialCfg.appId);
  const [projectIdInput, setProjectIdInput] = useState(initialCfg.projectId);
  const [dbIdInput, setDbIdInput] = useState(initialCfg.firestoreDatabaseId);
  const [appCheckTokenInput, setAppCheckTokenInput] = useState(initialCfg.appCheckDebugToken || '');
  const [webRecaptchaInput, setWebRecaptchaInput] = useState(initialCfg.webRecaptchaKey || '');

  useEffect(() => {
    let active = true;
    fetchPublicSystemSettings(clients?.db).then((loaded) => {
      if (active && loaded) setPublicSettings(loaded);
    });
    return () => {
      active = false;
    };
  }, [clients?.db]);

  const isDesktop = Boolean(window.unicoreDesktop?.isElectron);

  const handleGoogleSignIn = async () => {
    if (!clients?.auth) {
      setShowConfigModal(true);
      setErrorMsg(strings.firebaseSetupMissing);
      return;
    }
    setLoading(true);
    setErrorMsg('');
    try {
      await signInWithGoogleUnified(clients.auth);
    } catch (err) {
      setErrorMsg(formatAuthError(err));
    } finally {
      setLoading(false);
    }
  };

  const handleSaveConfig = async (e) => {
    e.preventDefault();
    try {
      saveFirebaseOverrideConfig({
        apiKey: apiKeyInput.trim(),
        appId: appIdInput.trim(),
        projectId: projectIdInput.trim() || 'gen-lang-client-0870704520',
        firestoreDatabaseId:
          dbIdInput.trim() || 'ai-studio-android-unicore-9b169dd7-0f78-40f7-9411-0587832d12de',
        ...((typeof __UNICORE_IS_PROD__ !== 'undefined' && __UNICORE_IS_PROD__) ? {} : { appCheckDebugToken: appCheckTokenInput.trim() }),
        webRecaptchaKey: webRecaptchaInput.trim()
      });
      const nextClients = await reinitializeFirebaseClients();
      onClientsUpdated(nextClients);
      setShowConfigModal(false);
      onShowToast(language === 'ARABIC' ? 'تم حفظ إعدادات الربط' : 'Connection settings saved');
    } catch (err) {
      setErrorMsg(safeUserErrorMessage(err, 'Failed to apply Firebase settings'));
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-container">
        <div className="row-between">
          <button
            type="button"
            className="btn btn-outlined"
            onClick={() => onToggleLanguage(language === 'ARABIC' ? 'ENGLISH' : 'ARABIC')}
          >
            <Globe size={18} style={{ color: 'var(--gold)' }} />
            <span>{strings.switchLanguageShort}</span>
          </button>

          <div className="row-gap">
            <span className="pill pill-primary">
              {isDesktop ? strings.desktopModeBadge : strings.webModeBadge}
            </span>
            <button
              type="button"
              className="top-action-circle"
              onClick={onCycleTheme}
              title={strings.themeLabel}
              aria-label={strings.themeLabel}
            >
              {themeMode === 'SYSTEM' ? (
                <SunMoon size={19} style={{ color: 'var(--gold)' }} />
              ) : themeMode === 'DARK' ? (
                <Moon size={19} style={{ color: 'var(--gold)' }} />
              ) : (
                <Sun size={19} style={{ color: 'var(--gold)' }} />
              )}
            </button>
          </div>
        </div>

        <div className="auth-brand-stage">
          <UniCoreEmblem size={126} showHalo />
          <UniCoreWordmark size="lg" showTagline />
          <p
            style={{
              margin: '6px 0 0',
              textAlign: 'center',
              color: 'rgba(255,255,255,0.82)',
              fontSize: '0.96rem',
              lineHeight: 1.55
            }}
          >
            {strings.appSubtitle}
          </p>
        </div>

        {errorMsg ? (
          <div className="m3-card accent-error" style={{ padding: '14px', color: 'var(--on-error-container)' }}>
            {errorMsg}
          </div>
        ) : null}

        <button
          type="button"
          className="btn btn-primary"
          disabled={loading}
          onClick={handleGoogleSignIn}
          style={{ width: '100%', minHeight: '54px', fontSize: '1rem' }}
        >
          {loading ? (
            <span className="spinner" />
          ) : (
            <>
              <LogIn size={20} />
              <span>{strings.continueWithGoogle}</span>
            </>
          )}
        </button>

        <CreditsBanner
          systemSettings={publicSettings}
          placement="LOGIN"
          animateTypewriterOnce
        />
      </div>

      {showConfigModal ? (
        <div className="modal-backdrop" onClick={() => setShowConfigModal(false)}>
          <form
            className="modal-panel"
            onClick={(e) => e.stopPropagation()}
            onSubmit={handleSaveConfig}
          >
            <h3 style={{ margin: 0 }}>{strings.firebaseSetupTitle}</h3>
            {!clients ? (
              <div className="pill pill-tertiary" style={{ padding: '10px', borderRadius: '10px' }}>
                {strings.firebaseSetupMissing}
              </div>
            ) : null}
            <div className="field-group">
              <label className="field-label">Firebase Web API Key</label>
              <input
                className="m3-input"
                value={apiKeyInput}
                onChange={(e) => setApiKeyInput(e.target.value)}
                placeholder="AIza..."
                required
              />
            </div>
            <div className="field-group">
              <label className="field-label">Firebase Web App ID (AI Tutor)</label>
              <input
                className="m3-input"
                value={appIdInput}
                onChange={(e) => setAppIdInput(e.target.value)}
                placeholder="1:324526157499:web:..."
              />
            </div>
            <div className="field-group">
              <label className="field-label">Project ID</label>
              <input
                className="m3-input"
                value={projectIdInput}
                onChange={(e) => setProjectIdInput(e.target.value)}
              />
            </div>
            <div className="field-group">
              <label className="field-label">Firestore Database ID</label>
              <input
                className="m3-input"
                value={dbIdInput}
                onChange={(e) => setDbIdInput(e.target.value)}
              />
            </div>
            {!(typeof __UNICORE_IS_PROD__ !== 'undefined' && __UNICORE_IS_PROD__) ? (
              <div className="field-group">
                <label className="field-label">App Check Debug Token (اختياري)</label>
                <input
                  className="m3-input"
                  value={appCheckTokenInput}
                  onChange={(e) => setAppCheckTokenInput(e.target.value)}
                  placeholder="UUID من Firebase App Check -> Manage debug tokens"
                />
              </div>
            ) : null}
            <div className="field-group">
              <label className="field-label">Web reCAPTCHA v3 Site Key (اختياري)</label>
              <input
                className="m3-input"
                value={webRecaptchaInput}
                onChange={(e) => setWebRecaptchaInput(e.target.value)}
                placeholder="6L..."
              />
            </div>
            <div className="row-between" style={{ justifyContent: 'flex-end' }}>
              <button type="button" className="btn btn-text" onClick={() => setShowConfigModal(false)}>
                {strings.cancelAction}
              </button>
              <button type="submit" className="btn btn-primary">
                {strings.savePolicyButton}
              </button>
            </div>
          </form>
        </div>
      ) : null}
    </div>
  );
}
