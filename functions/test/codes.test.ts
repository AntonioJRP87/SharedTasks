import { test } from "node:test";
import assert from "node:assert/strict";
import { CODE_ALPHABET, CODE_LENGTH, CODE_VALID_HOURS, expiryOf, generateCode, hashCode, isValidAt, normalizeCode } from "../src/core/codes";

test("a code has 8 characters of an alphabet of 32 without 0, O, 1 and I (FR-7)", () => {
  assert.equal(CODE_LENGTH, 8);
  assert.equal(CODE_ALPHABET.length, 32);
  assert.equal(new Set(CODE_ALPHABET).size, 32);
  for (const forbidden of "0O1I") assert.equal(CODE_ALPHABET.includes(forbidden), false, forbidden);
  assert.match(CODE_ALPHABET, /^[A-Z2-9]+$/);
});

test("generated codes use only the alphabet and are not all the same", () => {
  const codes = Array.from({ length: 200 }, () => generateCode());
  for (const code of codes) {
    assert.equal(code.length, 8);
    for (const ch of code) assert.ok(CODE_ALPHABET.includes(ch), `${ch} in ${code}`);
  }
  assert.ok(new Set(codes).size > 190);
});

test("every character of the alphabet can come out of the generator", () => {
  const seen = new Set<string>();
  for (let i = 0; i < 400; i++) for (const ch of generateCode()) seen.add(ch);
  assert.equal(seen.size, 32);
});

test("normalizing puts the text in capitals and drops spaces and dashes, so it does not matter how it was typed (FR-7)", () => {
  assert.equal(normalizeCode(" abcd-2345 "), "ABCD2345");
  assert.equal(normalizeCode("ab cd\t23-45"), "ABCD2345");
  assert.equal(normalizeCode("ABCD2345"), "ABCD2345");
});

test("the hash of a typed text is the same however it was typed and different for different codes", () => {
  assert.equal(hashCode(normalizeCode("abcd-2345")), hashCode(normalizeCode("ABCD 2345")));
  assert.notEqual(hashCode("ABCD2345"), hashCode("ABCD2346"));
  assert.match(hashCode("ABCD2345"), /^[0-9a-f]{64}$/);
  assert.ok(!hashCode("ABCD2345").includes("ABCD2345"));
});

test("a code is valid for less than 24 hours exactly, by the system clock (FR-7)", () => {
  assert.equal(CODE_VALID_HOURS, 24);
  const created = new Date("2026-12-16T10:00:00Z");
  const expires = expiryOf(created);
  assert.equal(expires.toISOString(), "2026-12-17T10:00:00.000Z");
  assert.equal(isValidAt(expires, new Date("2026-12-17T09:59:59.999Z")), true);
  assert.equal(isValidAt(expires, new Date("2026-12-17T10:00:00Z")), false);
});
