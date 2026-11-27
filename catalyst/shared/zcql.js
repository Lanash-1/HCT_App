"use strict";
/**
 * ZCQL literal builders. ZCQL has no bound parameters, so every value that reaches a query string
 * goes through one of these — and each one *refuses* a value outside its narrow shape rather than
 * trying to escape it. Ids are device-minted UUIDs (core/IdGenerator.kt), dates are ISO days,
 * pair codes are 4 alphanumerics; nothing legitimate ever needs a quote.
 */

class UnsafeValueError extends Error {
  constructor(kind, value) {
    super(`Refusing unsafe ${kind} value in ZCQL: ${JSON.stringify(value)}`);
    this.name = "UnsafeValueError";
  }
}

function literal(kind, pattern, value) {
  if (typeof value !== "string" || !pattern.test(value)) throw new UnsafeValueError(kind, value);
  return `'${value}'`;
}

const id = (value) => literal("id", /^[A-Za-z0-9-]{1,64}$/, value);
const isoDate = (value) => literal("date", /^\d{4}-\d{2}-\d{2}$/, value);
const pairCode = (value) => literal("pair code", /^[A-Z0-9]{1,8}$/, typeof value === "string" ? value.toUpperCase() : value);
const fcmToken = (value) => literal("FCM token", /^[A-Za-z0-9:_-]{1,255}$/, value);
const email = (value) => literal("email", /^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$/, value);

function inList(values, builder) {
  if (!Array.isArray(values) || values.length === 0) throw new UnsafeValueError("list", values);
  return `(${values.map(builder).join(",")})`;
}

module.exports = { id, isoDate, pairCode, email, fcmToken, inList, UnsafeValueError };
