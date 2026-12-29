package io.github.composefluent.background

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.awt.EventQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers

@OptIn(InternalComposeUiApi::class)
class AnimatedFillLayerTest {
    @Test
    fun semanticsTrackTheShapeAndLiveFillIncludingUnspecified() = EventQueue.invokeAndWait {
        registerSkikoComposeImplementation()
        lateinit var owner: SemanticsOwner
        val platform = object : PlatformContext.Empty() {
            override val semanticsOwnerListener = object : PlatformContext.SemanticsOwnerListener {
                override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                    owner = semanticsOwner
                }
                override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {}
                override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
                override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
            }
        }
        val recomposer = FrameRecomposer(Dispatchers.Unconfined)
        val scene = CanvasLayersComposeScene(recomposer, size = IntSize(32, 32), platformContext = platform)
        try {
            val fill = mutableStateOf(Color.Red)
            val shape = mutableStateOf(RoundedCornerShape(6.dp))
            val border = mutableStateOf<BorderStroke?>(BorderStroke(2.dp, Color.Black))
            scene.setContent {
                AnimatedFillLayer(
                    modifier = Modifier.size(32.dp),
                    shape = shape.value,
                    color = fill,
                    contentColor = Color.White,
                    border = border.value,
                    backgroundSizing = BackgroundSizing.InnerBorderEdge
                ) {}
            }
            var time = 0L
            fun centerPixel(): Color {
                recomposer.performFrame(++time * 16_000_000L)
                scene.measureAndLayout()
                val image = ImageBitmap(32, 32)
                scene.draw(Canvas(image))
                return image.toPixelMap()[16, 16]
            }
            fun semantics() = owner.getAllSemanticsNodes(mergingEnabled = false)
                .single { SemanticsProperties.BackgroundColor in it.config }.config

            assertEquals(Color.Red, centerPixel())
            // The outer border supplies the node's shape before the inset fill.
            assertEquals(shape.value, semantics()[SemanticsProperties.Shape])
            val background = semantics()[SemanticsProperties.BackgroundColor]
            assertEquals(Color.Red, background())
            fill.value = Color.Unspecified
            assertEquals(Color.Unspecified, background())
            assertEquals(0f, centerPixel().alpha)
            border.value = null
            shape.value = RoundedCornerShape(10.dp)
            fill.value = Color.Green
            assertEquals(Color.Green, centerPixel())
            assertEquals(shape.value, semantics()[SemanticsProperties.Shape])
            assertEquals(Color.Green, semantics()[SemanticsProperties.BackgroundColor]())
        } finally {
            scene.close()
            recomposer.close()
        }
    }
}
