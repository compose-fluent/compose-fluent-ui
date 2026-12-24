package io.github.composefluent.background

import kotlinx.coroutines.runBlocking

internal actual val materialNoise: MaterialNoise? by lazy {
    runBlocking { loadMaterialNoise() }
}
