package io.github.composefluent.gallery.screen.basicinput

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.composefluent.component.*
import io.github.composefluent.gallery.annotation.Component
import io.github.composefluent.gallery.annotation.Sample
import io.github.composefluent.gallery.component.ComponentPagePath
import io.github.composefluent.gallery.component.GalleryPage
import io.github.composefluent.source.generated.FluentSourceFile
import kotlin.math.roundToInt

@Component(
    index = 12,
    description = "A control that lets the user select from a range of values by moving a Thumb control along a track."
)
@Composable
fun SliderScreen() {
    GalleryPage(
        title = "Slider",
        description = "Use a Slider when you want your users to be able to set defined, contiguous values (such as volume or brightness) or a range of discrete values (such as screen resolution settings).",
        componentPath = FluentSourceFile.Slider,
        galleryPath = ComponentPagePath.SliderScreen
    ) {
        val (value, onValueChanged) = remember { mutableFloatStateOf(0f) }
        Section(
            title = "A simple Slider.",
            sourceCode = sourceCodeOfSliderSample,
            content = { SliderSample(value, onValueChanged) },
            output = {
                Text(value.roundToInt().toString())
            }
        )

        val (rangeValue, setRangeValue) = remember { mutableFloatStateOf(800f) }
        val (reversed, setReversed) = remember { mutableStateOf(false) }
        val (useLargerArrowStep, setUseLargerArrowStep) = remember { mutableStateOf(true) }
        Section(
            title = "A Slider from 500 to 1000 with a step size of 10.",
            sourceCode = sourceCodeOfSliderRangeSample,
            content = {
                SliderRangeSample(
                    value = rangeValue,
                    onValueChanged = setRangeValue,
                    isDirectionReversed = reversed,
                    smallChange = if (useLargerArrowStep) 50f else 10f
                )
            },
            options = {
                CheckBox(
                    checked = reversed,
                    onCheckStateChange = setReversed,
                    label = "Reverse direction"
                )
                CheckBox(
                    checked = useLargerArrowStep,
                    onCheckStateChange = setUseLargerArrowStep,
                    label = "Arrow keys move by 50"
                )
            },
            output = {
                Text(rangeValue.roundToInt().toString())
            }
        )

        Section(
            title = "A Slider with tick marks.",
            sourceCode = sourceCodeOfSliderTickMarkSample,
            content = { SliderTickMarkSample() }
        )

        val (confirmValue, setConfirmValue) = remember { mutableFloatStateOf(0f) }
        val stepsSliderState = remember {
            SliderState(
                value = 0f,
                steps = 4,
                snap = true,
                onValueChangeFinished = setConfirmValue,
                valueRange = 0f..100f
            )
        }

        Section(
            title = "A Slider that snaps to tick marks and shows a custom tooltip.",
            sourceCode = sourceCodeOfSliderStepsSample,
            content = { SliderStepsSample(stepsSliderState) },
            output = {
                Text("Current value ${stepsSliderState.value.roundToInt()}")
                Text("Confirmed value ${confirmValue.roundToInt()}")
            }
        )

        Section(
            title = "Customize slider by using BasicSlider.",
            sourceCode = sourceCodeOfBasicSliderSample,
            content = { BasicSliderSample(remember { SliderState(valueRange = 0f..100f) }) },
        )

        Section(
            title = "A vertical slider with range and tick marks specified.",
            sourceCode = sourceCodeOfVerticalSliderSample,
            content = { VerticalSliderSample() }
        )
    }
}

@Sample
@Composable
private fun SliderSample(value: Float, onValueChanged: (Float) -> Unit) {
    Slider(
        modifier = Modifier.width(200.dp),
        value = value,
        valueRange = 0f..100f,
        steps = 99,
        showTickMark = false,
        onValueChange = onValueChanged
    )
}

@Sample
@Composable
private fun SliderRangeSample(
    value: Float,
    onValueChanged: (Float) -> Unit,
    isDirectionReversed: Boolean,
    smallChange: Float
) {
    Column {
        Text("Control header")
        Slider(
            modifier = Modifier.width(290.dp),
            value = value,
            onValueChange = onValueChanged,
            valueRange = 500f..1000f,
            steps = 49,
            showTickMark = false,
            smallChange = smallChange,
            isDirectionReversed = isDirectionReversed
        )
    }
}

@Sample
@Composable
private fun SliderTickMarkSample() {
    val (value, setValue) = remember { mutableFloatStateOf(0f) }
    Slider(
        modifier = Modifier.width(290.dp),
        valueRange = 0f..100f,
        value = value,
        steps = 99,
        tickSteps = 4,
        showTickMark = true,
        onValueChange = setValue,
    )
}

@Sample
@Composable
private fun SliderStepsSample(state: SliderState) {
    Slider(
        modifier = Modifier.width(290.dp),
        state = state,
        tooltipContent = {
            Text("${it.nearestValue().roundToInt()}%")
        },
    )
}

@Sample
@Composable
private fun BasicSliderSample(state: SliderState) {
    BasicSlider(
        modifier = Modifier.width(200.dp),
        state = state,
        rail = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .requiredHeight(12.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.White.copy(0f),
                            1f to Color.Red.copy(1f)
                        )
                    )
            )
        },
        track = {
        },
        thumb = {
            SliderDefaults.Thumb(state)
        }
    )
}

@Sample
@Composable
private fun VerticalSliderSample() {
    val state = remember { SliderState(value = 50f, steps = 9, valueRange = 0f..100f) }
    Slider(
        state = state,
        modifier = Modifier.height(200.dp),
        orientation = Orientation.Vertical,
        tickSteps = 4
    )
}
