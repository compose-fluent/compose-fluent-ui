@file:Suppress("UNCHECKED_CAST", "INVISIBLE_MEMBER", "INVISIBLE_REFERENCE", "DEPRECATED")

package io.github.composefluent.window.windows

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.HitTestResult
import androidx.compose.ui.node.LayoutNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.RootNodeOwner
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.scene.CopiedList
import androidx.compose.ui.scene.LocalComposeScene
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.round
import androidx.compose.ui.util.fastForEachReversed

@OptIn(InternalComposeUiApi::class)
@Composable
internal fun rememberLayoutHitTestOwner(): LayoutHitTestOwner {
    // TODO Remove LocalComposeScene
    val scene = LocalComposeScene.current ?: error("no compose scene")
    return remember(scene) {
        when(scene::class.qualifiedName) {
            "androidx.compose.ui.scene.CanvasLayersComposeSceneImpl" -> {
                CanvasLayersLayoutHitTestOwner(scene)
            }
            "androidx.compose.ui.scene.PlatformLayersComposeSceneImpl" -> {
                PlatformLayersLayoutHitTestOwner(scene)
            }
            else -> error("unsupported compose scene")
        }
    }
}

internal interface LayoutHitTestOwner {

    fun hitTest(x: Float, y: Float): Boolean {
        return false
    }
}

/*
* reflect implementation for compose 1.8
 */
internal abstract class ReflectLayoutHitTestOwner: LayoutHitTestOwner {

    @OptIn(InternalComposeUiApi::class)
    protected val classLoader = ComposeScene::class.java.classLoader!!

    protected fun getLayoutNode(rootNodeOwner: RootNodeOwner): LayoutNode {
        return rootNodeOwner.owner.root
    }

    protected fun LayoutNode.layoutNodeHitTest(x: Float, y: Float, ignoreScrim: Boolean = false): Boolean {
        try {
            val result = HitTestResult()
            this.hitTest(pointerPosition = Offset(x, y), hitTestResult = result)
            val lastNode = result.lastOrNull() as? PointerInputModifierNode ?: return false
            if (!ignoreScrim) return true
            // A modal popup's full-window input sink blocks background clicks, but
            // should not turn the entire caption into client content.
            val target = lastNode.requireLayoutCoordinates().size
            return target.width < width || target.height < height
        } catch (e: Exception) {
            // If anything goes wrong, return false to be safe
            return false
        }
    }
}

@OptIn(InternalComposeUiApi::class)
internal class PlatformLayersLayoutHitTestOwner(scene: ComposeScene) : ReflectLayoutHitTestOwner() {
    private val sceneClass = classLoader.loadClass("androidx.compose.ui.scene.PlatformLayersComposeSceneImpl")

    private val mainOwnerRef = sceneClass.getDeclaredMethod("getMainOwner").let {
        it.trySetAccessible()
        it.invoke(scene) as RootNodeOwner
    }

    override fun hitTest(x: Float, y: Float): Boolean {
        return mainOwnerRef.owner.root.layoutNodeHitTest(x, y)
    }
}

@OptIn(InternalComposeUiApi::class)
internal class CanvasLayersLayoutHitTestOwner(private val scene: ComposeScene) : ReflectLayoutHitTestOwner() {
    private val sceneClass = classLoader.loadClass("androidx.compose.ui.scene.CanvasLayersComposeSceneImpl")

    private val layerClass = sceneClass.classLoader.loadClass($$"androidx.compose.ui.scene.CanvasLayersComposeSceneImpl$AttachedComposeSceneLayer")

    private val mainOwnerRef = sceneClass.getDeclaredField("mainOwner").let {
        it.trySetAccessible()
        it.get(scene) as RootNodeOwner
    }

    private val _layers = sceneClass.getDeclaredField("_layersCopyCache").let {
        it.trySetAccessible()
        it.get(scene)
    } as CopiedList<*>

    private val focusedLayerField = sceneClass.getDeclaredField("focusedLayer").apply {
        trySetAccessible()
    }

    private val layerOwnerField = layerClass
        .getDeclaredField("owner").apply {
            trySetAccessible()
        }

    private val boundsInWindow = layerClass
        .declaredMethods.first {
            it.name.startsWith("getBoundsInWindow")
        }.apply {
            trySetAccessible()
        }

    override fun hitTest(x: Float, y: Float): Boolean {
        _layers.withCopy {
            it.fastForEachReversed { layer ->
                val bounds = boundsInWindow.invoke(layer) as IntRect
                if (bounds.contains(Offset(x, y).round())) {
                    val main = scene.size
                    val coversWindow = main != null && bounds.left <= 0 && bounds.top <= 0 &&
                        bounds.right >= main.width && bounds.bottom >= main.height
                    return getLayoutNode(layerOwnerField.get(layer) as RootNodeOwner)
                        .layoutNodeHitTest(x, y, ignoreScrim = coversWindow && layer == focusedLayerField.get(scene))
                } else if (layer == focusedLayerField.get(scene)) {
                    return false
                }
            }
        }
        return getLayoutNode(mainOwnerRef).layoutNodeHitTest(x, y)
    }

}
