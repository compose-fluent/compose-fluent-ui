package io.github.composefluent.gallery.screen.basicinput

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.coerceIn
import androidx.compose.ui.unit.dp
import io.github.composefluent.component.*
import io.github.composefluent.gallery.annotation.Component
import io.github.composefluent.gallery.annotation.Sample
import io.github.composefluent.gallery.component.ComponentPagePath
import io.github.composefluent.gallery.component.GalleryPage
import io.github.composefluent.source.generated.FluentSourceFile

@Component(
    index = 5,
    description = "A two-part button that displays a flyout when its secondary part is clicked."
)
@Composable
fun SplitButtonScreen() {
    GalleryPage(
        title = "SplitButton",
        description = "The SplitButton is a dropdown button, but with an addition execution hit target.",
        componentPath = FluentSourceFile.Button,
        galleryPath = ComponentPagePath.SplitButtonScreen
    ) {
        val textState = rememberSaveable(saver = TextFieldState.Saver) {
            TextFieldState(
                initialText = "Lorem ipsum dolor sit amet, consectetur adipiscing elit, " +
                    "sed do eiusmod tempor incididunt ut labore et dolore magna aliqua." +
                    " Tempor commodo ullamcorper a lacus.",
                initialSelection = TextRange.Zero
            ).apply { edit { addStyle(SpanStyle(color = colors.first()), 0, length) } }
        }
        var editorFocused by remember { mutableStateOf(false) }
        var editorSelection by remember { mutableStateOf(textState.selection) }
        LaunchedEffect(textState) {
            // Opening the color flyout moves focus and collapses the field's selection.
            snapshotFlow { if (editorFocused) textState.selection else null }.collect { selection ->
                if (selection != null) editorSelection = selection
            }
        }
        Section(
            title = "A SplitButton controlling text color in a RichEditBox",
            sourceCode = sourceCodeOfBasicSplitButtonSample,
            content = {
                BasicSplitButtonSample { color ->
                    val range = if (editorFocused) textState.selection
                    else editorSelection.coerceIn(0, textState.text.length)
                    if (!range.collapsed) {
                        textState.edit {
                            addStyle(SpanStyle(color = color), range.min, range.max)
                        }
                    }
                }
            },
            options = {
                TextField(
                    state = textState,
                    modifier = Modifier.width(200.dp).onFocusChanged { editorFocused = it.isFocused }
                )
            }
        )
        Section(
            title = "A SplitButton with text",
            sourceCode = sourceCodeOfSplitButtonWithTextSample,
            content = { SplitButtonWithTextSample() }
        )
    }
}

@Sample
@Composable
private fun BasicSplitButtonSample(onColorSelected: (color: Color) -> Unit) {
    var currentColor by remember { mutableStateOf(colors.first()) }
    FlyoutContainer(
        flyout = {
            ColorList {
                currentColor = it
                onColorSelected(it)
                isFlyoutVisible = false
            }
        },
        adaptivePlacement = true,
        placement = FlyoutPlacement.Bottom
    ) {
        SplitButton(
            flyoutClick = { isFlyoutVisible = true },
            onClick = { onColorSelected(currentColor) }
        ) {
            Box(modifier = Modifier.size(32.dp).background(currentColor))
        }
    }
}

@Sample
@Composable
private fun SplitButtonWithTextSample() {
    var currentColor by remember { mutableStateOf(colors.first()) }
    FlyoutContainer(
        flyout = {
            ColorList {
                currentColor = it
                isFlyoutVisible = false
            }
        },
        adaptivePlacement = true,
        placement = FlyoutPlacement.Bottom
    ) {
        SplitButton(
            flyoutClick = { isFlyoutVisible = true },
            onClick = {}
        ) {
            Text("Choose color", modifier = Modifier.padding(horizontal = 2.dp))
        }
    }
}

@Composable
private fun ColorList(
    onColorSelected: (color: Color) -> Unit
) {
    FlexBox(
        config = {
            wrap(FlexWrap.Wrap)
            maxItemsInEachLine(3)
            gap(8.dp)
        }
    ) {
        colors.forEach {
            SubtleButton(
                onClick = {
                    onColorSelected(it)
                },
                iconOnly = true
            ) {
                Box(modifier = Modifier.size(32.dp).background(it, RoundedCornerShape(2.dp)))
            }
        }
    }
}

private val colors =
    listOf(Color.Red, Color.Blue, Color.Cyan, Color.Magenta, Color.Yellow, Color.Green, Color.Gray)
