package com.gnuplatz.ui

import android.widget.Toast
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gnuplatz.content.GnuplotExample
import com.gnuplatz.content.ReferenceSnippet
import com.gnuplatz.data.ScriptEntity
import com.gnuplatz.ui.components.ConfirmDialog
import com.gnuplatz.ui.examples.ExamplesScreen
import com.gnuplatz.ui.library.LibraryRoute
import com.gnuplatz.ui.playground.GraphRoute
import com.gnuplatz.ui.playground.PlaygroundRoute
import com.gnuplatz.ui.playground.PlaygroundViewModel
import com.gnuplatz.ui.reference.ReferenceScreen
import com.gnuplatz.ui.theme.LocalGnuplatzDark

private object Routes {
    const val PLAYGROUND = "playground"
    const val GRAPH = "graph"
    const val EXAMPLES = "examples"
    const val LIBRARY = "library"
    const val SYNTAX = "syntax"
}

private enum class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    PLAYGROUND(Routes.PLAYGROUND, "Playground", Icons.Rounded.Edit),
    GRAPH(Routes.GRAPH, "Graph", Icons.AutoMirrored.Rounded.ShowChart),
    EXAMPLES(Routes.EXAMPLES, "Examples", Icons.Rounded.AutoAwesome),
    LIBRARY(Routes.LIBRARY, "Library", Icons.Rounded.FolderOpen),
    SYNTAX(Routes.SYNTAX, "Syntax", Icons.Rounded.Code),
}

@Composable
fun GnuplatzApp() {
    val navController = rememberNavController()
    val playgroundViewModel: PlaygroundViewModel = viewModel()
    val context = LocalContext.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.PLAYGROUND
    val lifecycleOwner = LocalLifecycleOwner.current
    val darkTheme = LocalGnuplatzDark.current

    // Keep gnuplot's SVG background/palette in sync with the app theme even
    // when the user runs from the Playground tab before opening Graph.
    LaunchedEffect(darkTheme) {
        playgroundViewModel.setGraphDark(darkTheme)
    }

    DisposableEffect(lifecycleOwner, playgroundViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) playgroundViewModel.flushDraft()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingExample by remember { mutableStateOf<GnuplotExample?>(null) }
    var pendingScript by remember { mutableStateOf<ScriptEntity?>(null) }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun busyWithRun(): Boolean {
        if (!playgroundViewModel.state.value.running) return false
        Toast.makeText(context, "Wait for the current run to finish.", Toast.LENGTH_SHORT).show()
        return true
    }

    val openExample: (GnuplotExample) -> Unit = { example ->
        if (!busyWithRun()) {
            if (playgroundViewModel.state.value.isDirty) {
                pendingExample = example
            } else {
                playgroundViewModel.loadExample(example)
                navigateTo(Routes.PLAYGROUND)
            }
        }
    }

    val openSavedScript: (ScriptEntity) -> Unit = { script ->
        if (!busyWithRun()) {
            if (playgroundViewModel.state.value.isDirty) {
                pendingScript = script
            } else {
                playgroundViewModel.loadSavedScript(script)
                navigateTo(Routes.PLAYGROUND)
            }
        }
    }

    val insertSnippet: (ReferenceSnippet) -> Unit = { snippet ->
        if (!busyWithRun()) {
            playgroundViewModel.insertSnippet(snippet.syntax, snippet.title)
            navigateTo(Routes.PLAYGROUND)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = { navigateTo(destination.route) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(destination.label) },
                        modifier = Modifier.testTag("nav-${destination.route}"),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.PLAYGROUND,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
            composable(Routes.PLAYGROUND) {
                PlaygroundRoute(
                    viewModel = playgroundViewModel,
                    onOpenExamples = { navigateTo(Routes.EXAMPLES) },
                    onShowGraph = { navigateTo(Routes.GRAPH) },
                    onOpenSyntax = { navigateTo(Routes.SYNTAX) },
                )
            }
            composable(Routes.GRAPH) {
                GraphRoute(
                    viewModel = playgroundViewModel,
                    onOpenPlayground = { navigateTo(Routes.PLAYGROUND) },
                )
            }
            composable(Routes.EXAMPLES) {
                ExamplesScreen(onOpenExample = openExample)
            }
            composable(Routes.LIBRARY) {
                LibraryRoute(onOpen = openSavedScript)
            }
            composable(Routes.SYNTAX) {
                ReferenceScreen(onInsertSnippet = insertSnippet)
            }
        }
    }

    pendingExample?.let { example ->
        ConfirmDialog(
            title = "Open example?",
            text = "\"${example.title}\" will replace your current script and data files. " +
                "Unsaved changes to this draft will be lost.",
            confirmLabel = "Replace",
            destructive = true,
            confirmTestTag = "confirm-open-example",
            onConfirm = {
                pendingExample = null
                playgroundViewModel.loadExample(example)
                navigateTo(Routes.PLAYGROUND)
            },
            onDismiss = { pendingExample = null },
        )
    }

    pendingScript?.let { script ->
        ConfirmDialog(
            title = "Open saved script?",
            text = "\"${script.title}\" will replace your current script and data files. " +
                "Unsaved changes to this draft will be lost.",
            confirmLabel = "Replace",
            destructive = true,
            confirmTestTag = "confirm-open-script",
            onConfirm = {
                pendingScript = null
                playgroundViewModel.loadSavedScript(script)
                navigateTo(Routes.PLAYGROUND)
            },
            onDismiss = { pendingScript = null },
        )
    }
}
