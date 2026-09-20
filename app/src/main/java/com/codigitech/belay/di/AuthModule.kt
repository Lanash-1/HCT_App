package com.codigitech.belay.di

import com.codigitech.belay.data.repository.AuthRepository
import com.codigitech.belay.data.repository.SupabaseAuthRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
  @Binds abstract fun bindAuthRepository(impl: SupabaseAuthRepositoryImpl): AuthRepository
}
