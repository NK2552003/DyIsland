package com.example.feature

import com.example.domain.model.IslandSignal
import kotlinx.coroutines.flow.Flow

/**
 * Contract for every independent Island feature module.
 * Each module emits a Flow<IslandSignal> and cleanly manages its own system listeners/callbacks.
 */
interface IslandFeatureModule {
    val signals: Flow<IslandSignal>
    fun start()
    fun stop()
}
