package com.soundryn.music.core.player

import com.soundryn.music.core.domain.PlayerController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlayerModule {
    @Binds
    @Singleton
    abstract fun playerController(impl: MediaControllerPlayerController): PlayerController
}
