package com.codigitech.belay.di

import com.codigitech.belay.BuildConfig
import com.codigitech.belay.core.backend.BackendHealth
import com.codigitech.belay.core.backend.BackendHealthMonitor
import com.codigitech.belay.core.backend.BackendProbe
import com.codigitech.belay.data.remote.AuthEndpoint
import com.codigitech.belay.data.remote.CATALYST_FUNCTIONS_URL
import com.codigitech.belay.data.remote.CatalystApi
import com.codigitech.belay.data.remote.CatalystSession
import com.codigitech.belay.data.remote.OkHttpAuthEndpoint
import com.codigitech.belay.data.remote.OkHttpCatalystApi
import com.codigitech.belay.data.remote.PortalOAuthSession
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

/**
 * The one HTTP client for the backend (docs/TECH_STACK.md §3). Every call to the Catalyst `api` and
 * `auth` functions goes through it, which is what lets a single OkHttp interceptor see every
 * response the backend sends and flip the app into its unavailable state when the project can't
 * serve it — including the session's token exchange and refresh at the project's Zoho Accounts
 * portal (data/remote/CatalystSession.kt).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BackendModule {
  @Binds abstract fun bindBackendHealth(impl: BackendHealthMonitor): BackendHealth

  @Binds abstract fun bindBackendProbe(impl: CatalystBackendProbe): BackendProbe

  @Binds abstract fun bindCatalystApi(impl: OkHttpCatalystApi): CatalystApi

  @Binds abstract fun bindAuthEndpoint(impl: OkHttpAuthEndpoint): AuthEndpoint

  @Binds abstract fun bindCatalystSession(impl: PortalOAuthSession): CatalystSession

  companion object {
    /** Keeps the client constructible on a checkout with no config; every request then fails, visibly. */
    private const val PLACEHOLDER_URL = "https://not-configured.invalid/server"

    @Provides
    @Named(CATALYST_FUNCTIONS_URL)
    fun provideFunctionsUrl(health: BackendHealth): String {
      val url = BuildConfig.CATALYST_FUNCTIONS_URL
      if (url.isBlank() || !BuildConfig.CATALYST_AUTH_CONFIGURED) health.markNotConfigured()
      return url.ifBlank { PLACEHOLDER_URL }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(health: BackendHealth): OkHttpClient =
      OkHttpClient.Builder()
        .addInterceptor(BackendHealthInterceptor(health))
        // Catalyst's own limit for an Advanced I/O function is 30 s; waiting longer is pointless.
        // Check-ins keep their own, much tighter 3 s bound in CheckInRepositoryImpl.
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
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
 * The cheapest request there is: the `api` function's `ping`, which needs no session. Its *status
 * code* is the point — the interceptor above records it before any exception reaches
 * [BackendHealth.retry].
 */
class CatalystBackendProbe @Inject constructor(private val api: Lazy<CatalystApi>) : BackendProbe {
  override suspend fun probe() {
    api.get().call("ping")
  }
}
