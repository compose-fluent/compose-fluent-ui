package io.github.composefluent.background

import kotlinx.coroutines.runBlocking

private val noise = lazy {
    runBlocking { loadMaterialNoise() }
}

internal actual val materialNoise: MaterialNoise? get() = noise.value
internal actual val loadedMaterialNoise: MaterialNoise?
    get() = if (noise.isInitialized()) noise.value else null
