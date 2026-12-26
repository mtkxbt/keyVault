const ZOOM_STORAGE_KEY = 'keyvault_zoom';
const DEFAULT_ZOOM = 1;
const MIN_ZOOM = 0.2;
const MAX_ZOOM = 10;
const ZOOM_STEP = 0.2;

interface TauriInternals {
  invoke: (command: string, args?: Record<string, unknown>) => Promise<unknown>;
}

function getTauriInternals(): TauriInternals | null {
  if (typeof window === 'undefined') return null;
  const internals = (
    window as unknown as {__TAURI_INTERNALS__?: TauriInternals}
  ).__TAURI_INTERNALS__;
  if (internals && typeof internals.invoke === 'function') {
    return internals;
  }
  return null;
}

function clampZoom(level: number): number {
  const rounded = Math.round(level * 10) / 10;
  return Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, rounded));
}

function readStoredZoom(): number {
  try {
    const raw = window.localStorage.getItem(ZOOM_STORAGE_KEY);
    if (raw === null) return DEFAULT_ZOOM;
    const parsed = Number(raw);
    if (!Number.isFinite(parsed)) return DEFAULT_ZOOM;
    return clampZoom(parsed);
  } catch {
    return DEFAULT_ZOOM;
  }
}

function persistZoom(level: number) {
  try {
    window.localStorage.setItem(ZOOM_STORAGE_KEY, String(level));
  } catch {
    // Ignore storage write errors; zoom still applies for this session.
  }
}

function applyZoom(internals: TauriInternals, level: number) {
  void internals
    .invoke('plugin:webview|set_webview_zoom', {value: level})
    .catch(() => {
      // Ignore zoom errors when the host webview does not support it.
    });
}

/**
 * Persists the Tauri desktop webview zoom level across restarts.
 *
 * Replaces Tauri's built-in zoom hotkey polyfill (disabled in tauri.conf.json)
 * because that polyfill keeps its zoom level in ephemeral module state and
 * would reset to 100% on every launch.
 */
export function initTauriZoomPersistence() {
  const internals = getTauriInternals();
  if (!internals) return;

  let zoomLevel = readStoredZoom();
  if (zoomLevel !== DEFAULT_ZOOM) {
    applyZoom(internals, zoomLevel);
  }

  const updateZoom = (nextLevel: number) => {
    const next = clampZoom(nextLevel);
    if (next === zoomLevel) return;
    zoomLevel = next;
    persistZoom(zoomLevel);
    applyZoom(internals, zoomLevel);
  };

  const isMac = /mac/i.test(navigator.platform || navigator.userAgent);

  window.addEventListener('keydown', (event) => {
    const hasModifier = isMac ? event.metaKey : event.ctrlKey;
    if (!hasModifier) return;

    if (event.key === '-') {
      event.preventDefault();
      updateZoom(zoomLevel - ZOOM_STEP);
    } else if (event.key === '=' || event.key === '+') {
      event.preventDefault();
      updateZoom(zoomLevel + ZOOM_STEP);
    } else if (event.key === '0') {
      event.preventDefault();
      updateZoom(DEFAULT_ZOOM);
    }
  });

  window.addEventListener(
    'wheel',
    (event) => {
      if (!event.ctrlKey) return;
      event.preventDefault();
      const direction = event.deltaY < 0 ? 1 : -1;
      updateZoom(zoomLevel + direction * ZOOM_STEP);
    },
    {passive: false},
  );
}
