import type {VaultSecret} from '../types/vault';

export function seedFingerprint(secret: VaultSecret): string | null {
  if (secret.type !== 'seedphrase') return null;
  const normalizedWords = secret.words
    .map((word) => word.trim().toLowerCase())
    .join(' ');
  return `seedphrase|${normalizedWords}|${secret.passphrase}`;
}

export function mergeVaultSecrets(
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
