"use strict";
/** Request/response glue for the Advanced I/O functions (plain Node http objects). */
const { ApiError } = require("./apiRules.js");
const { UnsafeValueError } = require("./zcql.js");

const MAX_BODY_BYTES = 256 * 1024;

function readJson(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        reject(new ApiError(413, "TOO_LARGE", "Request body too large."));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (chunks.length === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        reject(new ApiError(400, "BAD_JSON", "Body is not valid JSON."));
      }
    });
    req.on("error", reject);
  });
}

function send(res, status, body) {
  res.writeHead(status, { "Content-Type": "application/json" });
  res.end(JSON.stringify(body));
}

/** Maps any thrown error to a JSON error response; unexpected ones are logged, never leaked. */
function sendError(res, error) {
  if (error instanceof ApiError) return send(res, error.status, { error: { code: error.code, message: error.message } });
  if (error instanceof UnsafeValueError) return send(res, 400, { error: { code: "BAD_REQUEST", message: "Invalid identifier." } });
  console.error(error);
  const detail = process.env.BELAY_DEBUG_ERRORS === "1" ? String((error && (error.message || error)) || "").slice(0, 500) : undefined;
  return send(res, 500, { error: { code: "INTERNAL", message: "Something went wrong.", detail } });
}

module.exports = { readJson, send, sendError };
