@file:OptIn(ExperimentalFluentApi::class)

package io.github.composefluent.gallery.screen.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.component.Icon
import io.github.composefluent.component.MenuItem
import io.github.composefluent.component.NavigationView
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.component.RadioButton
import io.github.composefluent.component.SideNav
import io.github.composefluent.component.SideNavHeader
import io.github.composefluent.component.SideNavItem
import io.github.composefluent.component.Text
import io.github.composefluent.component.TopNav
import io.github.composefluent.component.TopNavHeader
import io.github.composefluent.component.TopNavItem
import io.github.composefluent.component.menuGroup
import io.github.composefluent.component.rememberNavigationState
import io.github.composefluent.gallery.annotation.Component
import io.github.composefluent.gallery.annotation.Sample
import io.github.composefluent.gallery.component.ComponentPagePath
import io.github.composefluent.gallery.component.GalleryPage
import io.github.composefluent.gallery.component.components
import io.github.composefluent.gallery.component.rememberComponentNavigator
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.regular.Circle
import io.github.composefluent.source.generated.FluentSourceFile

@Component(
    description = "Common vertical layout for top-level areas of" +
            " your app via a collapsible navigation menu."
)
@Composable
fun NavigationViewScreen() {
    GalleryPage(
        title = "NavigationView",
        description = "The navigation view control provides a common vertical layout " +
                "for top-level areas of your app via a collapsible navigation menu.",
        componentPath = FluentSourceFile.NavigationView,
        galleryPath = ComponentPagePath.NavigationViewScreen
    ) {
        Section(
            title = "SideNav",
            sourceCode = sourceCodeOfSideNavSample,
            content = { SideNavSample() }
        )

        Section(
            title = "TopNav",
            sourceCode = sourceCodeOfTopNavSample,
            content = { TopNavSample() }
        )

        var displayMode by remember { mutableStateOf(NavigationDisplayMode.Top) }
        Section(
            title = "NavigationView",
            sourceCode = sourceCodeOfNavigationViewSample,
            content = { NavigationViewSample(displayMode) },
            options = {
                NavigationDisplayMode.entries.forEach {
                    RadioButton(
                        selected = displayMode == it,
                        onClick = { displayMode = it },
                        label = it.name
                    )
                }
            }
        )
    }
}

@Sample
@Composable
private fun SideNavSample() {
    var expanded by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableStateOf(0) }
    SideNav(
        expanded = expanded,
        onExpandStateChange = { expanded = it },
        modifier = Modifier.height(300.dp)
    ) {
        repeat(6) { index ->
            SideNavItem(
                selected = selectedIndex == index,
                onClick = { selectedIndex = index },
                content = { Text("Menu Item $index") },
                icon = {
                    Icon(imageVector = Icons.Default.Circle, contentDescription = null)
                }
            )
        }
    }
}

@Sample
@Composable
private fun TopNavSample() {
    Column(modifier = Modifier.height(100.dp)) {
        var selectedIndex by remember { mutableStateOf(0) }
        var expanded by remember { mutableStateOf(false) }
        TopNav(
            header = {
                TopNavHeader {
                    Text("Header")
                }
            },
            expanded = expanded,
            onExpandedChanged = { expanded = it }
        ) {

            items(6) { index ->
                if (isOverflow) {
                    SideNavItem(
                        selected = index == selectedIndex,
                        onClick = {
                            selectedIndex = index
                        },
                        content = {
                            Text(text = "Menu Item ${index + 1}")

                        },
                        icon = {
                            Icon(imageVector = Icons.Default.Circle, contentDescription = null)
                        }
                    )
                } else {
                    TopNavItem(
                        selected = index == selectedIndex,
                        onClick = {
                            selectedIndex = index
                        },
                        text = {
                            Text(text = "Menu Item ${index + 1}")
                        },
                        icon = {
                            Icon(imageVector = Icons.Default.Circle, contentDescription = null)
                        }
                    )
                }
            }
            item {

                if (isOverflow) {
                    Column {
                        SideNavHeader {
                            Text("Header")
                        }
                        SideNavItem(
                            selected = false,
                            onClick = {},
                            content = {
                                Text(text = "Menu Item")
                            },
                            icon = {
                                Icon(imageVector = Icons.Default.Circle, contentDescription = null)
                            }
                        )
                    }
                } else {
                    Row {
                        TopNavHeader {
                            Text("Header")
                        }
                        TopNavItem(
                            selected = false,
                            onClick = {},
                            text = {
                                Text(text = "Menu Item")
                            },
                            icon = {
                                Icon(imageVector = Icons.Default.Circle, contentDescription = null)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Sample
@Composable
private fun NavigationViewSample(displayMode: NavigationDisplayMode) {
    val navigator = rememberComponentNavigator()
    val navigationState = rememberNavigationState()
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    NavigationView(
        displayMode = displayMode,
        state = navigationState,
        menuItems = {
            components.forEach { entry ->
                val children = entry.items
                if (children.isNullOrEmpty()) {
                    item(key = entry.name) {
                        MenuItem(
                            selected = entry == navigator.latestBackEntry,
                            onClick = {
                                navigator.navigate(entry)
                                flyoutDismissRequest()
                            },
                            text = { Text(entry.name) },
                            icon = entry.icon?.let { { Icon(it, entry.description) } }
                        )
                    }
                } else {
                    val open = entry.name in expanded
                    menuGroup(
                        key = entry.name,
                        expanded = open,
                        header = { slot ->
                            MenuItem(
                                selected = entry == navigator.latestBackEntry,
                                onClick = {
                                    navigator.navigate(entry)
                                    expanded = if (open) expanded - entry.name else expanded + entry.name
                                },
                                text = { Text(entry.name) },
                                icon = entry.icon?.let { { Icon(it, entry.description) } },
                                expandItems = open,
                                items = slot
                            )
                        }
                    ) {
                        items(children.size, key = { "${entry.name}/${children[it].name}" }) { index ->
                            val child = children[index]
                            MenuItem(
                                selected = child == navigator.latestBackEntry,
                                onClick = {
                                    navigator.navigate(child)
                                    if (child.items.isNullOrEmpty()) flyoutDismissRequest()
                                },
                                text = { Text(child.name) },
                                icon = child.icon?.let { { Icon(it, child.description) } }
                            )
                        }
                    }
                }
            }
        },
        modifier = Modifier.height(600.dp)
    ) {
        navigator.latestBackEntry?.let {
            it.content?.invoke(it, navigator)
        }
    }
}
