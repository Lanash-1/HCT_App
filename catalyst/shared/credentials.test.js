const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  normalizeEmail,
  validateCredentials,
  hashPassword,
  verifyPassword,
  isLockedOut,
  afterFailedLogin,
  MAX_FAILED_ATTEMPTS,
  LOCKOUT_MILLIS,
} = require("./credentials.js");

test("normalizes email by trimming and lower-casing", () => {
  assert.equal(normalizeEmail("  Arun@Example.COM "), "arun@example.com");
});

test("normalizeEmail tolerates non-strings", () => {
  assert.equal(normalizeEmail(undefined), "");
  assert.equal(normalizeEmail(42), "");
});

// Same rules as the client's domain/auth/validateSignup (min 6 chars), plus the server-only
// guards the client can't be trusted with.
test("validation table", () => {
  const cases = [
    ["", "secret1", "BLANK_EMAIL"],
    ["   ", "secret1", "BLANK_EMAIL"],
    ["arun.example.com", "secret1", "INVALID_EMAIL"],
    ["arun@", "secret1", "INVALID_EMAIL"],
    ["@example.com", "secret1", "INVALID_EMAIL"],
    ["ar un@example.com", "secret1", "INVALID_EMAIL"],
    ["ar'un@example.com", "secret1", "INVALID_EMAIL"],
    [`${"a".repeat(250)}@example.com`, "secret1", "INVALID_EMAIL"],
    ["arun@example.com", "12345", "PASSWORD_TOO_SHORT"],
    ["arun@example.com", "x".repeat(129), "PASSWORD_TOO_LONG"],
    ["arun@example.com", undefined, "PASSWORD_TOO_SHORT"],
    ["arun@example.com", "123456", null],
    ["Arun.K+belay@mail.example.co.in", "correct horse", null],
  ];
  for (const [email, password, expected] of cases) {
    assert.equal(validateCredentials(email, password), expected, `${email} / ${password}`);
  }
});

test("a hashed password verifies, a wrong one does not", async () => {
  const stored = await hashPassword("correct horse");
  assert.equal(await verifyPassword("correct horse", stored), true);
  assert.equal(await verifyPassword("correct hors", stored), false);
});

test("hashing the same password twice gives different salts and hashes", async () => {
  const a = await hashPassword("same");
  const b = await hashPassword("same");
  assert.notEqual(a.salt, b.salt);
  assert.notEqual(a.passwordHash, b.passwordHash);
});

test("the stored hash names its algorithm so it can be upgraded later", async () => {
  const { passwordHash } = await hashPassword("pw1234");
  assert.match(passwordHash, /^scrypt\$/);
});

test("verify rejects a malformed stored record instead of throwing", async () => {
  assert.equal(await verifyPassword("pw1234", { salt: "zz", passwordHash: "garbage" }), false);
  assert.equal(await verifyPassword("pw1234", null), false);
});

test("not locked with no record of failures", () => {
  assert.equal(isLockedOut({ locked_until: null }, 1_000), false);
});

test("locked while locked_until is in the future, unlocked after", () => {
  assert.equal(isLockedOut({ locked_until: 2_000 }, 1_999), true);
  assert.equal(isLockedOut({ locked_until: "2000" }, 1_999), true);
  assert.equal(isLockedOut({ locked_until: 2_000 }, 2_000), false);
});

test("failures below the limit only count up", () => {
  assert.deepEqual(afterFailedLogin({ failed_attempts: 0 }, 1_000), { failed_attempts: 1, locked_until: null });
  assert.deepEqual(afterFailedLogin({ failed_attempts: "3" }, 1_000), { failed_attempts: 4, locked_until: null });
});

test("the failure that reaches the limit locks the account and resets the count", () => {
  assert.deepEqual(afterFailedLogin({ failed_attempts: MAX_FAILED_ATTEMPTS - 1 }, 1_000), {
    failed_attempts: 0,
    locked_until: 1_000 + LOCKOUT_MILLIS,
  });
});
