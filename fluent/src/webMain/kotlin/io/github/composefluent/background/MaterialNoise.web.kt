package io.github.composefluent.background

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

// The browser fetches the tile asynchronously. All materials share one request.
private val noiseState by lazy {
    val state = mutableStateOf<MaterialNoise?>(null)
    MainScope().launch { state.value = loadMaterialNoise() }
    state
}

internal actual val materialNoise: MaterialNoise? get() = noiseState.value
internal actual val loadedMaterialNoise: MaterialNoise? get() = noiseState.value
