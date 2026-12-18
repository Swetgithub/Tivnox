import { t } from "./strings";

export function digitsOnly(value: string): string {
  return value.replace(/\D/g, "").slice(0, 6);
}

export function pairingCodeError(value: string): string | null {
  if (value.length === 0) {
    return null;
  }
  if (!/^\d{6}$/.test(value)) {
    return t.pairingCodeInvalid;
  }
  return null;
}
