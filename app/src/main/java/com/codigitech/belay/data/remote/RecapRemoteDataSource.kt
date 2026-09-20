package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.RecapEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Read-only path for the `recaps` table (DATA_MODEL.md). Recaps are written only by the
 * weekly-recap Edge Function; the app mirrors them into Room so the Recap tab has something to
 * show — until this existed nothing ever put a recap on a device.
 */
interface RecapRemoteDataSource {
  fun observeForChallenge(challengeId: String): Flow<List<RecapEntity>>
}

private const val TABLE = "recaps"

class SupabaseRecapRemoteDataSource
@Inject
constructor(private val supabase: SupabaseClient, private val liveQuery: SupabaseLiveQuery) : RecapRemoteDataSource {

  override fun observeForChallenge(challengeId: String): Flow<List<RecapEntity>> =
    liveQuery
      .observe(TABLE, "challenge_id", challengeId) {
        supabase.from(TABLE).select { filter { eq("challenge_id", challengeId) } }.decodeList<RecapRow>()
      }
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
