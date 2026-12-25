import { createHash, randomBytes } from "node:crypto";

/** 32 characters, no 0/O/1/I so a code read aloud or typed by hand is not mistaken. 32 divides 256: no bias when drawing. */
export const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
export const CODE_LENGTH = 8;
/** A code is valid while less than this has passed since it was generated (FR-7). */
export const CODE_VALID_HOURS = 24;

/** A new random code from a cryptographic source (about 10^12 combinations). */
export function generateCode(random: (size: number) => Uint8Array = randomBytes): string {
  const bytes = random(CODE_LENGTH);
  return Array.from(bytes, (byte) => CODE_ALPHABET[byte & 31]).join("");
}

/** What is typed is compared after this: capitals, without spaces or dashes, however it was written (FR-7). */
export const normalizeCode = (text: string): string => text.replace(/[\s-]/g, "").toUpperCase();

/** Counters and locks are keyed by this hash, never by the code in clear (NFR-3). */
export const hashCode = (normalized: string): string => createHash("sha256").update(normalized).digest("hex");

export const expiryOf = (createdAt: Date): Date => new Date(createdAt.getTime() + CODE_VALID_HOURS * 3600 * 1000);

/** Valid while the system clock is strictly before the expiry: 24 hours exactly is already too late. */
export const isValidAt = (expiresAt: Date, now: Date): boolean => now < expiresAt;
