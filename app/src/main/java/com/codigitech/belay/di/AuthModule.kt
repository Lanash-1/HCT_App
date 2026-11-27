package com.codigitech.belay.di

import com.codigitech.belay.data.repository.AuthRepository
import com.codigitech.belay.data.repository.CatalystAuthRepositoryImpl
import com.codigitech.belay.data.repository.SessionStore
import com.codigitech.belay.data.repository.SharedPreferencesSessionStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
  @Binds abstract fun bindAuthRepository(impl: CatalystAuthRepositoryImpl): AuthRepository

  @Binds abstract fun bindSessionStore(impl: SharedPreferencesSessionStore): SessionStore
}
