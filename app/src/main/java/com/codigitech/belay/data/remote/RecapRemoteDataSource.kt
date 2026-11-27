package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.RecapEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Read-only path for the `recaps` table (DATA_MODEL.md). Recaps are written only by the
 * weekly_recap job; the app mirrors them into Room so the Recap tab has something to
 * show — until this existed nothing ever put a recap on a device.
 */
interface RecapRemoteDataSource {
  fun observeForChallenge(challengeId: String): Flow<List<RecapEntity>>
}

class CatalystRecapRemoteDataSource
@Inject
constructor(private val api: CatalystApi, private val liveQuery: CatalystLiveQuery) : RecapRemoteDataSource {

  override fun observeForChallenge(challengeId: String): Flow<List<RecapEntity>> =
    liveQuery
      .observe { api.fetch<List<RecapRow>>("recaps.forChallenge", buildJsonObject { put("challenge_id", challengeId) }) }
      .map { rows -> rows.mapNotNull { it.toEntity() } }
}

@Serializable
internal data class RecapRow(
  @SerialName("recap_id") val recapId: String,
  @SerialName("challenge_id") val challengeId: String,
  @SerialName("week_start") val weekStart: String,
  @SerialName("week_end") val weekEnd: String,
  @SerialName("check_ins_total") val checkInsTotal: Int,
  @SerialName("check_ins_possible") val checkInsPossible: Int,
  @SerialName("perfect_days") val perfectDays: Int,
  /** jsonb on the server; the entity keeps it as the raw JSON string the recap screen parses. */
  @SerialName("per_habit_summary") val perHabitSummary: JsonElement,
  @SerialName("generated_at") val generatedAt: Long,
)

internal fun RecapRow.toEntity(): RecapEntity? {
  val start = parseIsoDate(weekStart) ?: return null
  val end = parseIsoDate(weekEnd) ?: return null
  return RecapEntity(
    recapId = recapId,
    challengeId = challengeId,
    weekStart = start,
    weekEnd = end,
    checkInsTotal = checkInsTotal,
    checkInsPossible = checkInsPossible,
    perfectDays = perfectDays,
    perHabitSummaryJson = perHabitSummary.toString(),
    generatedAt = generatedAt,
  )
}
