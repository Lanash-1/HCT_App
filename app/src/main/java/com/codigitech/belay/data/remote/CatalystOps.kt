package com.codigitech.belay.data.remote

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** Runs an `api` op and decodes its `data` into [T] (the same snake_case row DTOs the wire carries). */
internal suspend inline fun <reified T> CatalystApi.fetch(op: String, args: JsonObject): T = BelayJson.decodeFromJsonElement(call(op, args))

internal inline fun <reified T> T.toJson(): JsonElement = BelayJson.encodeToJsonElement(this)
