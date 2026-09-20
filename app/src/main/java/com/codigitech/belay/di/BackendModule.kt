package com.codigitech.belay.di

import com.codigitech.belay.BuildConfig
import com.codigitech.belay.core.backend.BackendHealth
import com.codigitech.belay.core.backend.BackendHealthMonitor
import com.codigitech.belay.core.backend.BackendProbe
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.realtime.Realtime
import io.ktor.client.engine.okhttp.OkHttp
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import okhttp3.Interceptor
import okhttp3.Response

/**
 * The one Supabase client (docs/TECH_STACK.md §3). Every remote class gets this instance, which is
 * what lets a single OkHttp interceptor see every response the backend sends — including the 402
 * "over quota" and 540 "paused" answers that flip the app into its unavailable state.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BackendModule {
  @Binds abstract fun bindBackendHealth(impl: BackendHealthMonitor): BackendHealth

  @Binds abstract fun bindBackendProbe(impl: SupabaseBackendProbe): BackendProbe

  companion object {
    /** Keeps the client constructible on a checkout with no `supabase.properties`; every request then fails, visibly. */
    private const val PLACEHOLDER_URL = "https://not-configured.supabase.co"
    private const val PLACEHOLDER_KEY = "not-configured"

    @Provides
    @Singleton
    fun provideSupabaseClient(health: BackendHealth): SupabaseClient {
      val url = BuildConfig.SUPABASE_URL
      val key = BuildConfig.SUPABASE_ANON_KEY
      if (url.isBlank() || key.isBlank()) health.markNotConfigured()
      return createSupabaseClient(
        supabaseUrl = url.ifBlank { PLACEHOLDER_URL },
        supabaseKey = key.ifBlank { PLACEHOLDER_KEY },
      ) {
        httpEngine = OkHttp.create { addInterceptor(BackendHealthInterceptor(health)) }
        // The free tier's auth service was measured answering the same login in 0.4 s one moment
        // and 12 s the next; supabase-kt's 10 s default turned that jitter into failed logins.
        // Check-ins keep their own, much tighter 3 s bound in CheckInRepositoryImpl.
        requestTimeout = 30.seconds
        install(Auth)
        install(Postgrest)
        install(Realtime)
        install(Functions)
      }
    }
  }
}

/** Reports every backend status code, on the way through, without changing the response. */
class BackendHealthInterceptor(private val health: BackendHealth) : Interceptor {
  override fun intercept(chain: Interceptor.Chain): Response {
    val response = chain.proceed(chain.request())
    health.onHttpStatus(response.code)
    return response
  }
}

/**
 * The cheapest request there is: a zero-row select. Its *status code* is the point — a 401 from
 * an unauthenticated probe is a perfectly good "the project is serving again", and the
 * interceptor above records it before the exception ever reaches [BackendHealth.retry].
 */
class SupabaseBackendProbe @Inject constructor(private val client: Lazy<SupabaseClient>) : BackendProbe {
  override suspend fun probe() {
    client.get().from("users").select { limit(1) }
  }
}
