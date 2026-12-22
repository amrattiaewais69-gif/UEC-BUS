import { useEffect, useRef, useState } from 'react';
import { Camera, CameraOff } from 'lucide-react';
import { Html5Qrcode } from 'html5-qrcode';
import { useTranslation } from 'react-i18next';

interface QrCameraScannerProps {
  /** Called with every decoded token (already cooldown-guarded). */
  onDecode: (token: string) => void;
  disabled?: boolean;
}

const REGION_ID = 'qr-camera-region';
const COOLDOWN_MS = 2500;

/**
 * Live camera QR decoding for the boarding scanner. Decoded tokens stream to
 * the parent, which submits them like typed codes (same result panel).
 * Requires a secure context (localhost or HTTPS) for camera access.
 */
export function QrCameraScanner({ onDecode, disabled }: QrCameraScannerProps) {
  const { t } = useTranslation();
  const [running, setRunning] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);
  const scannerRef = useRef<Html5Qrcode | null>(null);
  const lastDecodeRef = useRef<{ text: string; at: number }>({ text: '', at: 0 });
  const onDecodeRef = useRef(onDecode);
  onDecodeRef.current = onDecode;

  const secure = typeof window !== 'undefined' && window.isSecureContext;

  const stop = async () => {
    const scanner = scannerRef.current;
    scannerRef.current = null;
    setRunning(false);
    if (scanner) {
      try {
        if (scanner.isScanning) await scanner.stop();
      } catch {
        /* already stopped */
      }
      try {
        scanner.clear();
      } catch {
        /* view already gone */
      }
    }
  };

  useEffect(() => {
    if (disabled) void stop();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [disabled]);

  useEffect(
    () => () => {
      const scanner = scannerRef.current;
      scannerRef.current = null;
      if (scanner) {
        scanner.stop().catch(() => {});
        try {
          scanner.clear();
        } catch {
          /* ignore */
        }
      }
    },
    [],
  );

  const start = async () => {
    setError(null);
    setStarting(true);
    try {
      const devices = await Html5Qrcode.getCameras();
      if (!devices || devices.length === 0) {
        setError(t('scan.camera.unavailable'));
        return;
      }
      const back =
        devices.find((d) => /back|rear|environment/i.test(d.label)) ??
        devices[devices.length - 1];
      const scanner = new Html5Qrcode(REGION_ID, { verbose: false });
      scannerRef.current = scanner;
      await scanner.start(
        { deviceId: { exact: back.id } },
        { fps: 10, qrbox: { width: 250, height: 250 } },
        (decodedText) => {
          const now = Date.now();
          const last = lastDecodeRef.current;
          if (decodedText === last.text && now - last.at < COOLDOWN_MS) return;
          lastDecodeRef.current = { text: decodedText, at: now };
          onDecodeRef.current(decodedText.trim());
        },
        () => {},
      );
      setRunning(true);
    } catch (err) {
      const name = err instanceof Error ? err.name : '';
      setError(
        name === 'NotAllowedError'
          ? t('scan.camera.denied')
          : t('scan.camera.failed'),
      );
      await stop();
    } finally {
      setStarting(false);
    }
  };

  return (
    <div className="rounded-xl border border-gray-200 bg-gray-50 p-3">
      <div className="mb-2 flex items-center justify-between gap-2">
        <p className="flex items-center gap-2 text-sm font-semibold text-gray-700">
          <Camera className="h-4 w-4" aria-hidden="true" />
          {t('scan.camera.title')}
        </p>
        {running ? (
          <button type="button" className="btn-secondary px-3 py-1.5 text-xs" onClick={() => void stop()}>
            <CameraOff className="h-4 w-4" aria-hidden="true" />
            {t('scan.camera.stop')}
          </button>
        ) : (
          <button
            type="button"
            className="btn-primary px-3 py-1.5 text-xs"
            disabled={disabled || starting || !secure}
            onClick={() => void start()}
          >
            <Camera className="h-4 w-4" aria-hidden="true" />
            {starting ? t('common.submitting') : t('scan.camera.start')}
          </button>
        )}
      </div>
      <div
        id={REGION_ID}
        dir="ltr"
        className="h-64 w-full overflow-hidden rounded-lg border border-gray-200 bg-black"
      />
      {!secure ? (
        <p className="mt-2 text-xs text-amber-700" role="note">
          {t('scan.camera.insecure')}
        </p>
      ) : null}
      {error ? (
        <p className="mt-2 text-xs text-red-600" role="alert">
          {error}
        </p>
      ) : null}
      {running ? (
        <p className="mt-2 text-xs text-gray-500">{t('scan.camera.hint')}</p>
      ) : null}
    </div>
  );
}

export default QrCameraScanner;
