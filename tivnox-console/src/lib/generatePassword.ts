const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%";

export function generatePassword(length = 16): string {
  const size = Math.max(12, length);
  const bytes = new Uint8Array(size);
  crypto.getRandomValues(bytes);
  let value = "";
  for (const byte of bytes) {
    value += ALPHABET[byte % ALPHABET.length];
  }
  return value;
}
