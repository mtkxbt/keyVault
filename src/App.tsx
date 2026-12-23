import React, {useCallback, useEffect, useMemo, useState} from 'react';
import {BackToTopButton} from './components/BackToTopButton';
import {BackupSecurityView} from './components/BackupSecurityView';
import {LockSetupScreen} from './components/LockSetupScreen';
import {OfflineIndicator} from './components/OfflineIndicator';
import {SearchAddBar} from './components/SearchAddBar';
import {SecretCardGrid, secretSummaryLine} from './components/SecretCardGrid';
import {SecretComposer} from './components/SecretComposer';
import {SecretInspector} from './components/SecretInspector';
import {VaultHeader} from './components/VaultHeader';
import {PageStartupSkeleton} from './components/VaultSkeletons';
import {deriveWalletAddressesCached} from './crypto/bip39Engine';
import {useTheme} from './hooks/useTheme';
import {useVaultSession} from './hooks/useVaultSession';
import type {
  ImportMode,
  ImportVaultResult,
  SealedVaultEnvelope,
  VaultSecret,
  VaultTab,
} from './types/vault';

export default function App() {
  const {resolvedTheme, toggleTheme} = useTheme();

  const {
    isLoadingStorage,
    envelope,
    isUnlocked,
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
  } = useVaultSession();

  const [activeTab, setActiveTab] = useState<VaultTab>('vault');
  const [searchQuery, setSearchQuery] = useState('');
  const [inspectedId, setInspectedId] = useState<string | null>(null);
  const [editingSecret, setEditingSecret] = useState<VaultSecret | null>(null);
  const [isComposerOpen, setIsComposerOpen] = useState(false);

  const seedSecrets = useMemo(
    () => secrets.filter((item) => item.type === 'seedphrase'),
    [secrets],
  );

  const filteredSecrets = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return seedSecrets;
    return seedSecrets.filter((item) => {
      if (item.title.toLowerCase().includes(q)) return true;
      if (secretSummaryLine(item).toLowerCase().includes(q)) return true;
      if (item.type === 'seedphrase') {
        const derived = deriveWalletAddressesCached(
          item.id,
          item.words.join(' '),
          item.passphrase,
          item.derivationHint,
        );
        if (
          derived &&
          (derived.ethAddress.toLowerCase().includes(q) ||
            derived.btcAddress.toLowerCase().includes(q))
        ) {
          return true;
        }
      }
      return false;
    });
  }, [seedSecrets, searchQuery]);

  const inspectedSecret = useMemo(
    () =>
      inspectedId
        ? seedSecrets.find((s) => s.id === inspectedId) ?? null
        : null,
    [seedSecrets, inspectedId],
  );

  useEffect(() => {
    const handlePopState = (event: PopStateEvent) => {
      const state = event.state as {vaultTab?: VaultTab} | null;
      if (state?.vaultTab === 'settings') {
        setInspectedId(null);
        setIsComposerOpen(false);
        setActiveTab('settings');
      } else {
        setActiveTab('vault');
      }
    };
    window.addEventListener('popstate', handlePopState);
    return () => window.removeEventListener('popstate', handlePopState);
  }, []);

  const resetHistoryToVault = useCallback((preferBack: boolean) => {
    const state = window.history.state as {vaultTab?: VaultTab} | null;
    if (state?.vaultTab !== 'settings') return;
    if (preferBack) {
      window.history.back();
    } else {
      window.history.replaceState({vaultTab: 'vault'}, '');
    }
  }, []);

  useEffect(() => {
    if (isUnlocked) return;
    setInspectedId(null);
    setEditingSecret(null);
    setIsComposerOpen(false);
    setActiveTab('vault');
    setSearchQuery('');
    resetHistoryToVault(false);
  }, [isUnlocked, resetHistoryToVault]);

  const navigateToTab = (tab: VaultTab) => {
    if (tab === 'create') {
      setInspectedId(null);
      setEditingSecret(null);
      setIsComposerOpen(true);
      setActiveTab('vault');
      resetHistoryToVault(true);
      return;
    }
    if (tab === 'settings') {
      if (activeTab !== 'settings') {
        window.history.pushState({vaultTab: 'settings'}, '');
      }
      setInspectedId(null);
      setIsComposerOpen(false);
      setActiveTab('settings');
      return;
    }
    setInspectedId(null);
    setIsComposerOpen(false);
    setActiveTab('vault');
    resetHistoryToVault(true);
  };

  const handleLock = () => {
    lockVault();
    setInspectedId(null);
    setEditingSecret(null);
    setIsComposerOpen(false);
    setActiveTab('vault');
    setSearchQuery('');
    resetHistoryToVault(false);
  };

  const handleUnlock = async (pin: string) => {
    const decrypted = await unlockVault(pin);
    if (decrypted) {
      setInspectedId(null);
    }
  };

  const handleImport = async (
    env: SealedVaultEnvelope,
    pin: string,
    mode: ImportMode = 'replace',
  ): Promise<ImportVaultResult> => {
    const result = await importEnvelope(env, pin, mode);
    if (result.mode === 'replace') {
      setInspectedId(null);
      setEditingSecret(null);
      setIsComposerOpen(false);
      setSearchQuery('');
      setActiveTab('vault');
      resetHistoryToVault(false);
    }
    return result;
  };

  const handleSave = async (secret: VaultSecret) => {
    await saveSecret(secret);
    setInspectedId(null);
    setEditingSecret(null);
    setIsComposerOpen(false);
    setActiveTab('vault');
  };

  const handleDelete = async (id: string) => {
    await deleteSecret(id);
    if (inspectedId === id) {
      setInspectedId(null);
    }
  };

  if (isLoadingStorage) {
    return <PageStartupSkeleton />;
  }

  if (!isUnlocked || !envelope) {
    return (
      <>
        <LockSetupScreen
          hasExistingVault={Boolean(envelope)}
          envelope={envelope}
          errorMessage={authError}
          isProcessing={isProcessing}
          resolvedTheme={resolvedTheme}
          onToggleTheme={toggleTheme}
          onCreateVault={createVault}
          onUnlockVault={handleUnlock}
          onImportEnvelope={async (env, pin) => {
            await handleImport(env, pin, 'replace');
          }}
          onWipeVault={wipeVault}
        />
        <OfflineIndicator />
      </>
    );
  }

  return (
    <div className="min-h-screen bg-canvas text-ink flex flex-col">
      <VaultHeader
        activeTab={activeTab}
        seedCount={seedSecrets.length}
        resolvedTheme={resolvedTheme}
        onSelectTab={navigateToTab}
        onToggleTheme={toggleTheme}
        onLock={handleLock}
      />

      {/* Main Container (max-w-[1440px]) */}
      <main className="flex-1 flex flex-col w-full max-w-[1440px] mx-auto px-4 sm:px-6 lg:px-8 pt-6 pb-10">
        {activeTab === 'vault' && (
          <div className="flex-1 flex flex-col">
            <div className="flex justify-end">
              <SearchAddBar
                value={searchQuery}
                onChange={setSearchQuery}
                onAdd={() => navigateToTab('create')}
                addLabel="Add Seed"
                placeholder="Search seeds..."
              />
            </div>

            {seedSecrets.length === 0 ? (
              <p className="flex-1 flex items-center justify-center text-center text-[14px] text-ink-muted">
                Vault empty yet
              </p>
            ) : (
              <SecretCardGrid
                secrets={filteredSecrets}
                onSelect={(item) => setInspectedId(item.id)}
              />
            )}
          </div>
        )}

        {activeTab === 'vault' && inspectedSecret && (
          <div
            className="fixed inset-0 z-40 overflow-y-auto bg-backdrop animate-modal-backdrop"
            onClick={() => setInspectedId(null)}
          >
            <div className="min-h-full flex items-center justify-center p-4">
              <div
                className="w-full max-w-2xl rounded-[18px] shadow-md animate-modal-panel"
                onClick={(e) => e.stopPropagation()}
              >
                <SecretInspector
                  secret={inspectedSecret}
                  clipboardSeconds={clipboardSeconds}
                  clipboardTag={clipboardTag}
                  onCopySensitive={copySensitive}
                  onClearClipboard={clearClipboard}
                  onEdit={(target) => {
                    setInspectedId(null);
                    setEditingSecret(target);
                    setIsComposerOpen(true);
                  }}
                  onDelete={handleDelete}
                  onClose={() => setInspectedId(null)}
                />
              </div>
            </div>
          </div>
        )}

        {activeTab === 'vault' && isComposerOpen && (
          <div
            className="fixed inset-0 z-40 overflow-y-auto bg-backdrop animate-modal-backdrop"
            onClick={() => {
              if (isProcessing) return;
              setEditingSecret(null);
              setIsComposerOpen(false);
            }}
          >
            <div className="min-h-full flex items-center justify-center p-4">
              <div
                className="w-full max-w-2xl rounded-[18px] shadow-md animate-modal-panel"
                onClick={(e) => e.stopPropagation()}
              >
                <SecretComposer
                  key={editingSecret?.id ?? 'new-seedphrase'}
                  editingSecret={editingSecret}
                  defaultType="seedphrase"
                  isSaving={isProcessing}
                  onCopySensitive={copySensitive}
                  onSave={handleSave}
                  onCancel={() => {
                    setEditingSecret(null);
                    setIsComposerOpen(false);
                  }}
                />
              </div>
            </div>
          </div>
        )}

        {activeTab === 'settings' && (
          <div className="animate-view-enter">
            <BackupSecurityView
              envelope={envelope}
              seedCount={seedSecrets.length}
              isProcessing={isProcessing}
              onRotatePin={rotatePin}
              onUpdateSettings={updateSettings}
              onImportEnvelope={handleImport}
              onWipeVault={async () => {
                await wipeVault();
                resetHistoryToVault(false);
              }}
            />
          </div>
        )}
      </main>

      <BackToTopButton />
      <OfflineIndicator />
    </div>
  );
}
