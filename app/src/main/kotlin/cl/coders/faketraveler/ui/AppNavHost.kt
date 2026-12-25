package cl.coders.faketraveler.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import cl.coders.faketraveler.ui.main.MainScreen
import cl.coders.faketraveler.ui.main.MainViewModel

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppNavHost(main: MainViewModel) {
    val nav = rememberNavController()
    // Resolved out here so every ViewModel is owned by the activity, whose factory is Hilt's.
    val library: LibraryViewModel = viewModel()
    val settings: SettingsViewModel = viewModel()
    val back: () -> Unit = { nav.popBackStack(Screen.MAIN.name, inclusive = false) }
    val open: (Screen) -> Unit = { nav.navigate(it.name) { launchSingleTop = true } }

    // A geo: link can arrive while another screen is open; it belongs on the map.
    val linkOpened by main.linkOpened.collectAsStateWithLifecycle()
    LaunchedEffect(linkOpened) {
        if (linkOpened) back()
        main.onLinkShown()
    }

    NavHost(
        navController = nav,
        startDestination = Screen.MAIN.name,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
    ) {
        composable(Screen.MAIN.name) { MainScreen(main, open) }
        composable(Screen.BOOKMARKS.name) {
            BookmarksScreen(library, onBack = back) {
                main.select(it)
                back()
            }
        }
        composable(Screen.ROUTES.name) {
            RoutesScreen(library, onBack = back) {
                main.select(it)
                back()
            }
        }
        composable(Screen.SETTINGS.name) { SettingsScreen(settings, onBack = back, onOpen = open) }
        composable(Screen.SETUP.name) { SetupScreen(onBack = back) }
        composable(
            Screen.ABOUT.name
        ) { AboutScreen(onBack = { nav.popBackStack(Screen.ABOUT.name, inclusive = true) }) }
    }
}

enum class Screen { MAIN, BOOKMARKS, ROUTES, SETTINGS, SETUP, ABOUT }
