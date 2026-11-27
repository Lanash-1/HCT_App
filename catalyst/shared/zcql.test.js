const { test } = require("node:test");
const assert = require("node:assert/strict");
const { id, isoDate, pairCode, email, fcmToken, inList, UnsafeValueError } = require("./zcql.js");

test("ids are quoted literals", () => {
  assert.equal(id("3f2b0c1e-9a7d-4c1b-8e2f-0a1b2c3d4e5f"), "'3f2b0c1e-9a7d-4c1b-8e2f-0a1b2c3d4e5f'");
});

test("anything that could break out of a literal is refused, never escaped", () => {
  for (const bad of ["x' OR '1'='1", "a b", "", "a;b", "a\\b", null, undefined, 12, "x".repeat(65)]) {
    assert.throws(() => id(bad), UnsafeValueError, String(bad));
  }
});

test("iso dates must look like yyyy-MM-dd", () => {
  assert.equal(isoDate("2026-11-27"), "'2026-11-27'");
  assert.throws(() => isoDate("2026-11-27' --"), UnsafeValueError);
  assert.throws(() => isoDate("27-11-2026"), UnsafeValueError);
});

test("pair codes are short alphanumerics, upper-cased", () => {
  assert.equal(pairCode("7k42"), "'7K42'");
  assert.throws(() => pairCode("7K4'"), UnsafeValueError);
  assert.throws(() => pairCode("123456789"), UnsafeValueError);
});

test("emails go through the same narrow pattern signup enforces", () => {
  assert.equal(email("arun.k+belay@example.co.in"), "'arun.k+belay@example.co.in'");
  assert.throws(() => email("a'b@example.com"), UnsafeValueError);
});

test("inList joins already-safe literals", () => {
  assert.equal(inList(["a1", "b2"], id), "('a1','b2')");
});

test("inList refuses an empty list (IN () is a syntax error)", () => {
  assert.throws(() => inList([], id), UnsafeValueError);
});

test("FCM tokens allow their real alphabet (letters, digits, colon, dash, underscore) and nothing else", () => {
  assert.equal(fcmToken("dGVzdA:APA91b-x_Y"), "'dGVzdA:APA91b-x_Y'");
  assert.throws(() => fcmToken("abc' OR 1=1"), UnsafeValueError);
  assert.throws(() => fcmToken("x".repeat(256)), UnsafeValueError);
});
