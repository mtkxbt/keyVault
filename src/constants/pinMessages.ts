import {PIN_MAX_LENGTH, PIN_MIN_LENGTH} from '../crypto/vaultCrypto';

export const PIN_RANGE = `${PIN_MIN_LENGTH}-${PIN_MAX_LENGTH}`;

export function pinDigitsMessage(subject = 'PIN'): string {
  return `${subject} must be ${PIN_RANGE} digits.`;
}
