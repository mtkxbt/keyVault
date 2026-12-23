import {useCallback, useEffect, useRef, useState} from 'react';
import {clearDerivedAddressCache} from '../crypto/bip39Engine';
import {
  VaultCorruptionError,
  createVaultEnvelope,
  encryptVaultWithKey,
  rotateVaultPin,
  unlockVaultEnvelope,
} from '../crypto/vaultCrypto';
import {
  loadVaultEnvelope,
  saveVaultEnvelope,
  wipeVaultEnvelope,
} from '../storage/vaultStorage';
import type {
  ImportMode,
  ImportVaultResult,
  SealedVaultEnvelope,
  SecuritySettings,
  VaultSecret,
} from '../types/vault';

const CLIPBOARD_DURATION_SEC = 30;

function seedFingerprint(secret: VaultSecret): string | null {
  if (secret.type !== 'seedphrase') return null;
  const normalizedWords = secret.words
    .map((word) => word.trim().toLowerCase())
    .join(' ');
  return `seedphrase|${normalizedWords}|${secret.passphrase}`;
}

function mergeVaultSecrets(
  existing: VaultSecret[],
  incoming: VaultSecret[],
): {merged: VaultSecret[]; addedCount: number; skippedCount: number} {
  const existingIds = new Set(existing.map((item) => item.id));
  const existingSeeds = new Set(
    existing
      .map(seedFingerprint)
      .filter((fp): fp is string => fp !== null),
  );
  const toAdd: VaultSecret[] = [];
  let skippedCount = 0;

  for (const candidate of incoming) {
    const fp = seedFingerprint(candidate);
    if (existingIds.has(candidate.id) || (fp !== null && existingSeeds.has(fp))) {
      skippedCount += 1;
      continue;
    }
    existingIds.add(candidate.id);
    if (fp !== null) {
      existingSeeds.add(fp);
    }
    toAdd.push(candidate);
  }

  return {
    merged: [...existing, ...toAdd],
    addedCount: toAdd.length,
    skippedCount,
  };
}

export function useVaultSession() {
  const [isLoadingStorage, setIsLoadingStorage] = useState(true);
  const [envelope, setEnvelope] = useState<SealedVaultEnvelope | null>(null);
  const [derivedKey, setDerivedKey] = useState<CryptoKey | null>(null);
  const [secrets, setSecrets] = useState<VaultSecret[]>([]);
  const [authError, setAuthError] = useState<string | null>(null);
  const [isProcessing, setIsProcessing] = useState(false);
  const [clipboardExpiresAt, setClipboardExpiresAt] = useState<number | null>(
    null,
  );
  const [clipboardSeconds, setClipboardSeconds] = useState(0);
  const [clipboardTag, setClipboardTag] = useState<string | null>(null);
  const clipboardTimerRef = useRef<number | null>(null);
  const sessionVersionRef = useRef(0);

  useEffect(() => {
    let mounted = true;
    void loadVaultEnvelope().then((loaded) => {
      if (!mounted) return;
      setEnvelope(loaded);
      setIsLoadingStorage(false);
    });
    return () => {
      mounted = false;
    };
  }, []);

  const clearClipboard = useCallback(async () => {
    if (clipboardTimerRef.current !== null) {
      window.clearTimeout(clipboardTimerRef.current);
      clipboardTimerRef.current = null;
    }
    setClipboardExpiresAt(null);
    setClipboardSeconds(0);
    setClipboardTag(null);
    try {
      await navigator.clipboard?.writeText('');
    } catch {
      // Ignore clipboard write failure
    }
  }, []);

  const copySensitive = useCallback(async (text: string, tag?: string) => {
    try {
      await navigator.clipboard.writeText(text);
    } catch {
      return;
    }
    const expiresAt = Date.now() + CLIPBOARD_DURATION_SEC * 1000;
    setClipboardExpiresAt(expiresAt);
    setClipboardSeconds(CLIPBOARD_DURATION_SEC);
    setClipboardTag(tag ?? null);
    if (clipboardTimerRef.current !== null) {
      window.clearTimeout(clipboardTimerRef.current);
    }
    clipboardTimerRef.current = window.setTimeout(() => {
      clipboardTimerRef.current = null;
      setClipboardExpiresAt(null);
      setClipboardSeconds(0);
      setClipboardTag(null);
      void navigator.clipboard?.writeText('').catch(() => {});
    }, CLIPBOARD_DURATION_SEC * 1000);
  }, []);

  useEffect(() => {
    if (clipboardExpiresAt === null) {
      setClipboardSeconds(0);
      return;
    }
    const tick = () => {
      const remaining = Math.max(
        0,
        Math.ceil((clipboardExpiresAt - Date.now()) / 1000),
      );
      setClipboardSeconds(remaining);
    };
    tick();
    const interval = window.setInterval(tick, 1000);
    return () => window.clearInterval(interval);
  }, [clipboardExpiresAt]);

  useEffect(() => {
    return () => {
      if (clipboardTimerRef.current !== null) {
        window.clearTimeout(clipboardTimerRef.current);
      }
    };
  }, []);

  const lockVault = useCallback(() => {
    sessionVersionRef.current += 1;
    clearDerivedAddressCache();
    setDerivedKey(null);
    setSecrets([]);
    setAuthError(null);
    void clearClipboard();
  }, [clearClipboard]);

  // Auto-lock on inactivity
  useEffect(() => {
    if (!derivedKey || !envelope) return;
    const timeoutMs = (envelope.securityState.autoLockMinutes || 5) * 60_000;
    let timer = window.setTimeout(lockVault, timeoutMs);

    const resetTimer = () => {
      window.clearTimeout(timer);
      timer = window.setTimeout(lockVault, timeoutMs);
    };

    const events: Array<keyof WindowEventMap> = [
      'pointerdown',
      'keydown',
      'touchstart',
    ];
    events.forEach((evt) =>
      window.addEventListener(evt, resetTimer, {passive: true}),
    );

    return () => {
      window.clearTimeout(timer);
      events.forEach((evt) => window.removeEventListener(evt, resetTimer));
    };
  }, [derivedKey, envelope, lockVault]);

  const createVault = useCallback(
    async (pin: string, settings: SecuritySettings) => {
      setIsProcessing(true);
      setAuthError(null);
      try {
        const {envelope: nextEnv, key} = await createVaultEnvelope(
          pin,
          [],
          settings,
        );
        const saved = await saveVaultEnvelope(nextEnv);
        if (!saved) {
          throw new Error('Unable to persist encrypted vault.');
        }
        setEnvelope(nextEnv);
        setDerivedKey(key);
        setSecrets([]);
      } catch {
        setAuthError('Failed to initialize encrypted storage.');
      } finally {
        setIsProcessing(false);
      }
    },
    [],
  );

  const unlockVault = useCallback(
    async (pin: string) => {
      if (!envelope) return null;
      const lockedUntil = envelope.securityState.lockedUntilTimestamp;
      if (lockedUntil && lockedUntil > Date.now()) {
        return null;
      }
      const sessionVersion = sessionVersionRef.current;
      setIsProcessing(true);
      setAuthError(null);

      try {
        const {secrets: decrypted, key} = await unlockVaultEnvelope(pin, envelope);
        if (sessionVersionRef.current !== sessionVersion) {
          return null;
        }
        const resetEnvelope: SealedVaultEnvelope = {
          ...envelope,
          securityState: {
            ...envelope.securityState,
            failedAttempts: 0,
            lockedUntilTimestamp: null,
          },
        };
        const saved = await saveVaultEnvelope(resetEnvelope);
        if (!saved) {
          setAuthError(
            'Unable to save vault state. Check browser storage and try again.',
          );
          return null;
        }
        if (sessionVersionRef.current !== sessionVersion) {
          return null;
        }
        sessionVersionRef.current += 1;
        setEnvelope(resetEnvelope);
        setDerivedKey(key);
        setSecrets(decrypted);
        return decrypted;
      } catch (error) {
        if (sessionVersionRef.current !== sessionVersion) {
          return null;
        }
        if (error instanceof VaultCorruptionError) {
          setAuthError(
            'Vault data appears corrupted and could not be decrypted. Restore a backup if available.',
          );
          return null;
        }
        const nextFailed = envelope.securityState.failedAttempts + 1;
        const maxAllowed = envelope.securityState.maxAttempts;

        if (nextFailed >= maxAllowed) {
          sessionVersionRef.current += 1;
          await clearClipboard();
          await wipeVaultEnvelope();
          setEnvelope(null);
          setDerivedKey(null);
          setSecrets([]);
          setAuthError(
            'Maximum failed PIN attempts reached. Local encrypted vault has been wiped.',
          );
        } else {
          const cooldownSeconds =
            nextFailed >= 3 ? Math.pow(2, nextFailed - 2) * 15 : 0;
          const lockedUntil =
            cooldownSeconds > 0 ? Date.now() + cooldownSeconds * 1000 : null;
          const updatedEnvelope: SealedVaultEnvelope = {
            ...envelope,
            securityState: {
              ...envelope.securityState,
              failedAttempts: nextFailed,
              lockedUntilTimestamp: lockedUntil,
            },
          };
          const saved = await saveVaultEnvelope(updatedEnvelope);
          if (sessionVersionRef.current !== sessionVersion) {
            return null;
          }
          if (saved) {
            setEnvelope(updatedEnvelope);
          }
          const remaining = maxAllowed - nextFailed;
          setAuthError(
            `Incorrect PIN. ${remaining} ${remaining === 1 ? 'try' : 'tries'} left.`,
          );
        }
        return null;
      } finally {
        setIsProcessing(false);
      }
    },
    [clearClipboard, envelope],
  );

  const importEnvelope = useCallback(
    async (
      importedEnvelope: SealedVaultEnvelope,
      pin: string,
      mode: ImportMode = 'replace',
    ): Promise<ImportVaultResult> => {
      if (mode === 'merge' && (!derivedKey || !envelope)) {
        throw new Error('Unlock the vault before merging backups.');
      }
      const sessionVersion = sessionVersionRef.current;
      setIsProcessing(true);
      setAuthError(null);
      try {
        const {secrets: decrypted, key} = await unlockVaultEnvelope(
          pin,
          importedEnvelope,
        );
        if (sessionVersionRef.current !== sessionVersion) {
          throw new Error('Vault was locked. Please try again.');
        }
        if (mode === 'merge' && derivedKey && envelope) {
          const {merged, addedCount, skippedCount} = mergeVaultSecrets(
            secrets,
            decrypted,
          );
          if (addedCount > 0) {
            const updatedEnv = await encryptVaultWithKey(
              derivedKey,
              merged,
              envelope,
            );
            if (sessionVersionRef.current !== sessionVersion) {
              throw new Error('Vault was locked. Please try again.');
            }
            const saved = await saveVaultEnvelope(updatedEnv);
            if (!saved) {
              throw new Error('Failed to save merged vault.');
            }
            setEnvelope(updatedEnv);
            if (sessionVersionRef.current === sessionVersion) {
              setSecrets(merged);
            }
          }
          return {
            mode: 'merge',
            addedCount,
            skippedCount,
            totalCount: merged.length,
          };
        }
        if (sessionVersionRef.current !== sessionVersion) {
          throw new Error('Vault was locked. Please try again.');
        }
        const cleanEnvelope: SealedVaultEnvelope = {
          ...importedEnvelope,
          securityState: {
            ...importedEnvelope.securityState,
            failedAttempts: 0,
            lockedUntilTimestamp: null,
          },
        };
        const saved = await saveVaultEnvelope(cleanEnvelope);
        if (!saved) {
          throw new Error('Failed to save imported vault.');
        }
        clearDerivedAddressCache();
        setEnvelope(cleanEnvelope);
        if (sessionVersionRef.current === sessionVersion) {
          sessionVersionRef.current += 1;
          setDerivedKey(key);
          setSecrets(decrypted);
        } else {
          setDerivedKey(null);
          setSecrets([]);
        }
        return {
          mode: 'replace',
          addedCount: decrypted.length,
          skippedCount: 0,
          totalCount: decrypted.length,
        };
      } catch (error) {
        if (
          error instanceof Error &&
          (error.message === 'Vault was locked. Please try again.' ||
            error.message === 'Failed to save merged vault.' ||
            error.message === 'Failed to save imported vault.')
        ) {
          throw error;
        }
        if (!derivedKey) {
          setAuthError(
            'Backup decryption failed. Verify the backup PIN and try again.',
          );
        }
        throw new Error('Backup decryption failed. Verify the backup PIN.');
      } finally {
        setIsProcessing(false);
      }
    },
    [derivedKey, envelope, secrets],
  );

  const persistSecrets = useCallback(
    async (nextSecrets: VaultSecret[]) => {
      const key = derivedKey;
      const currentEnvelope = envelope;
      if (!key || !currentEnvelope) return;
      const sessionVersion = sessionVersionRef.current;
      setIsProcessing(true);
      try {
        const updatedEnv = await encryptVaultWithKey(
          key,
          nextSecrets,
          currentEnvelope,
        );
        if (sessionVersionRef.current !== sessionVersion) return;
        const saved = await saveVaultEnvelope(updatedEnv);
        if (!saved) {
          throw new Error('Failed to save encrypted vault.');
        }
        setEnvelope(updatedEnv);
        if (sessionVersionRef.current === sessionVersion) {
          setSecrets(nextSecrets);
        }
      } finally {
        setIsProcessing(false);
      }
    },
    [derivedKey, envelope],
  );

  const saveSecret = useCallback(
    async (saved: VaultSecret) => {
      const exists = secrets.some((s) => s.id === saved.id);
      const nextSecrets = exists
        ? secrets.map((s) => (s.id === saved.id ? saved : s))
        : [saved, ...secrets];
      await persistSecrets(nextSecrets);
      clearDerivedAddressCache(saved.id);
      return nextSecrets;
    },
    [secrets, persistSecrets],
  );

  const deleteSecret = useCallback(
    async (id: string) => {
      const nextSecrets = secrets.filter((s) => s.id !== id);
      await persistSecrets(nextSecrets);
      clearDerivedAddressCache(id);
      return nextSecrets;
    },
    [secrets, persistSecrets],
  );

  const rotatePin = useCallback(
    async (currentPin: string, newPin: string) => {
      if (!envelope) return;
      const sessionVersion = sessionVersionRef.current;
      setIsProcessing(true);
      try {
        try {
          await unlockVaultEnvelope(currentPin, envelope);
        } catch (error) {
          if (error instanceof VaultCorruptionError) throw error;
          throw new Error('Current PIN is incorrect.');
        }
        if (sessionVersionRef.current !== sessionVersion) {
          throw new Error('Vault was locked. Please try again.');
        }
        const {envelope: nextEnv, key} = await rotateVaultPin(newPin, secrets, {
          maxAttempts: envelope.securityState.maxAttempts,
          autoLockMinutes: envelope.securityState.autoLockMinutes,
        });
        if (sessionVersionRef.current !== sessionVersion) {
          throw new Error('Vault was locked. Please try again.');
        }
        const saved = await saveVaultEnvelope(nextEnv);
        if (!saved) {
          throw new Error('Failed to save updated PIN.');
        }
        setEnvelope(nextEnv);
        if (sessionVersionRef.current === sessionVersion) {
          sessionVersionRef.current += 1;
          setDerivedKey(key);
        }
      } finally {
        setIsProcessing(false);
      }
    },
    [envelope, secrets],
  );

  const updateSettings = useCallback(
    async (settings: SecuritySettings) => {
      if (!envelope) return;
      const sessionVersion = sessionVersionRef.current;
      const updatedEnv: SealedVaultEnvelope = {
        ...envelope,
        securityState: {
          ...envelope.securityState,
          maxAttempts: settings.maxAttempts,
          autoLockMinutes: settings.autoLockMinutes,
        },
      };
      if (sessionVersionRef.current !== sessionVersion) {
        throw new Error('Vault was locked. Please try again.');
      }
      const saved = await saveVaultEnvelope(updatedEnv);
      if (!saved) {
        throw new Error('Failed to save security policy.');
      }
      setEnvelope((current) => (current === null ? current : updatedEnv));
    },
    [envelope],
  );

  const wipeVault = useCallback(async () => {
    sessionVersionRef.current += 1;
    await clearClipboard();
    await wipeVaultEnvelope();
    setEnvelope(null);
    lockVault();
  }, [clearClipboard, lockVault]);

  return {
    isLoadingStorage,
    envelope,
    isUnlocked: Boolean(derivedKey && envelope),
    secrets,
    authError,
    isProcessing,
    clipboardSeconds,
    clipboardTag,
    copySensitive,
    clearClipboard,
    lockVault,
    createVault,
    unlockVault,
    importEnvelope,
    saveSecret,
    deleteSecret,
    rotatePin,
    updateSettings,
    wipeVault,
  };
}
