package com.collector.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.collector.app.data.local.ItemStatus
import com.collector.app.ui.detail.TitleDetailScreen
import com.collector.app.ui.edit.EditItemScreen
import com.collector.app.ui.library.LibraryScreen
import com.collector.app.ui.person.PersonScreen
import com.collector.app.ui.scan.ScanScreen
import com.collector.app.ui.search.SearchScreen
import com.collector.app.ui.settings.SettingsScreen
import com.collector.app.ui.stats.StatsScreen

/** Optional pre-fill values for a new copy (from a barcode scan). */
data class ItemPrefill(
    val barcode: String? = null,
    val format: String? = null,
    val edition: String? = null,
    val seasons: String? = null,
    val complete: Boolean = false,
    val region: String? = null,
)

object Routes {
    const val LIBRARY = "library"
    const val WISHLIST = "wishlist"
    const val SCAN = "scan"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val SEARCH = "search?status={status}&query={query}&barcode={barcode}&format={format}&edition={edition}&seasons={seasons}&complete={complete}&region={region}"
    const val TITLE = "title/{key}"
    const val EDIT = "edit?titleKey={titleKey}&itemId={itemId}&status={status}&barcode={barcode}&format={format}&edition={edition}&seasons={seasons}&complete={complete}&region={region}"
    const val PERSON = "person/{id}"

    fun search(
        status: ItemStatus = ItemStatus.OWNED,
        query: String? = null,
        barcode: String? = null,
        prefill: ItemPrefill = ItemPrefill(),
    ) = "search?status=${status.name}" + q("query", query) + q("barcode", barcode) +
        q("format", prefill.format) + q("edition", prefill.edition) +
        q("seasons", prefill.seasons) + "&complete=${prefill.complete}" + q("region", prefill.region)

    fun title(key: String) = "title/${Uri.encode(key)}"
    fun person(id: Int) = "person/$id"

    fun newItem(titleKey: String, status: ItemStatus, prefill: ItemPrefill = ItemPrefill()) =
        "edit?titleKey=${Uri.encode(titleKey)}&status=${status.name}" +
            q("barcode", prefill.barcode) + q("format", prefill.format) + q("edition", prefill.edition) +
            q("seasons", prefill.seasons) + "&complete=${prefill.complete}" + q("region", prefill.region)

    fun editItem(itemId: String) = "edit?itemId=${Uri.encode(itemId)}"

    private fun q(name: String, value: String?) = if (value.isNullOrBlank()) "" else "&$name=${Uri.encode(value)}"
}

private data class TopDest(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val topDestinations = listOf(
    TopDest(Routes.LIBRARY, "Library", Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
    TopDest(Routes.WISHLIST, "Wishlist", Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    TopDest(Routes.SCAN, "Scan", Icons.Outlined.QrCodeScanner, Icons.Filled.QrCodeScanner),
    TopDest(Routes.STATS, "Stats", Icons.Outlined.Insights, Icons.Filled.Insights),
    TopDest(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Composable
fun CollectorNavHost(nav: NavHostController = rememberNavController()) {
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = topDestinations.any { it.route == currentRoute }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != dest.route) {
                                    if (!nav.popBackStack(dest.route, inclusive = false)) {
                                        nav.navigate(dest.route) {
                                            popUpTo(nav.graph.findStartDestination().id) {
                                                inclusive = false
                                            }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            },
                            icon = { Icon(if (selected) dest.selectedIcon else dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.LIBRARY,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            composable(Routes.LIBRARY) { LibraryScreen(nav, ItemStatus.OWNED) }
            composable(Routes.WISHLIST) { LibraryScreen(nav, ItemStatus.WISHLIST) }
            composable(Routes.SCAN) { ScanScreen(nav) }
            composable(Routes.STATS) { StatsScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(
                Routes.SEARCH,
                arguments = listOf(
                    navArgument("status") { type = NavType.StringType; defaultValue = ItemStatus.OWNED.name },
                    navArgument("query") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("barcode") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("format") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("edition") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("seasons") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("region") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("complete") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { SearchScreen(nav) }
            composable(Routes.TITLE, arguments = listOf(navArgument("key") { type = NavType.StringType })) {
                TitleDetailScreen(nav)
            }
            composable(
                Routes.EDIT,
                arguments = listOf("titleKey", "itemId", "status", "barcode", "format", "edition", "seasons", "region").map { name ->
                    navArgument(name) { type = NavType.StringType; nullable = true; defaultValue = null }
                } + navArgument("complete") { type = NavType.BoolType; defaultValue = false },
            ) { EditItemScreen(nav) }
            composable(Routes.PERSON, arguments = listOf(navArgument("id") { type = NavType.IntType })) {
                PersonScreen(nav)
            }
        }
    }
}
