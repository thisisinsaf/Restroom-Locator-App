package com.restroomfinder.app.di

import com.restroomfinder.app.data.local.DraftRepositoryImpl
import com.restroomfinder.app.data.local.ThemePreferencesRepositoryImpl
import com.restroomfinder.app.data.repository.AuthRepositoryImpl
import com.restroomfinder.app.data.repository.LocationRepositoryImpl
import com.restroomfinder.app.data.repository.NotificationRepositoryImpl
import com.restroomfinder.app.data.repository.ReviewRepositoryImpl
import com.restroomfinder.app.data.repository.UserRepositoryImpl
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.DraftRepository
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.domain.repository.NotificationRepository
import com.restroomfinder.app.domain.repository.ReviewRepository
import com.restroomfinder.app.domain.repository.ThemePreferencesRepository
import com.restroomfinder.app.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesModule {

    @Binds
    @Singleton
    abstract fun bindThemePreferencesRepository(
        impl: ThemePreferencesRepositoryImpl
    ): ThemePreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: AuthRepositoryImpl
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(
        impl: UserRepositoryImpl
    ): UserRepository

    @Binds
    @Singleton
    abstract fun bindLocationRepository(
        impl: LocationRepositoryImpl
    ): LocationRepository

    @Binds
    @Singleton
    abstract fun bindDraftRepository(
        impl: DraftRepositoryImpl
    ): DraftRepository

    @Binds
    @Singleton
    abstract fun bindReviewRepository(
        impl: ReviewRepositoryImpl
    ): ReviewRepository

    @Binds
    @Singleton
    abstract fun bindNotificationRepository(
        impl: NotificationRepositoryImpl
    ): NotificationRepository
}
