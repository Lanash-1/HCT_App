"use strict";
/**
 * Thin Data Store wiring over an admin-scoped Catalyst app. Glue only — every value interpolated
 * into ZCQL here has already been through shared/zcql.js, and every row written has already been
 * through shared/apiRules.js.
 */
const { unwrapZcql } = require("./rows.js");

const PAGE_SIZE = 200;

/** Runs a SELECT, following LIMIT pages until a short page comes back. */
async function select(app, table, whereClause, { orderBy } = {}) {
  const rows = [];
  for (let offset = 0; ; offset += PAGE_SIZE) {
    const sql = `SELECT * FROM ${table}${whereClause ? ` WHERE ${whereClause}` : ""}${orderBy ? ` ORDER BY ${orderBy}` : ""} LIMIT ${offset}, ${PAGE_SIZE}`;
    const page = unwrapZcql(await app.zcql().executeZCQLQuery(sql), table);
    rows.push(...page);
    if (page.length < PAGE_SIZE) return rows;
  }
}

async function selectOne(app, table, whereClause) {
  const sql = `SELECT * FROM ${table} WHERE ${whereClause} LIMIT 0, 1`;
  return unwrapZcql(await app.zcql().executeZCQLQuery(sql), table)[0] || null;
}

async function insert(app, table, row) {
  return app.datastore().table(table).insertRow(row);
}

async function update(app, table, rowId, row) {
  return app.datastore().table(table).updateRow({ ...row, ROWID: String(rowId) });
}

async function remove(app, table, rowId) {
  return app.datastore().table(table).deleteRow(String(rowId));
}

/**
 * Insert-or-update keyed on one unique column. Returns the stored row as it was *before* the write
 * (null for an insert), which is what push decisions like "did this check-in just become done?"
 * are made from.
 */
async function upsertBy(app, table, whereClause, row) {
  const before = await selectOne(app, table, whereClause);
  if (before) await update(app, table, before.ROWID, row);
  else await insert(app, table, row);
  return before;
}

module.exports = { select, selectOne, insert, update, remove, upsertBy };
