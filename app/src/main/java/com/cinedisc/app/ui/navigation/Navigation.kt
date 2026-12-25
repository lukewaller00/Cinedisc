package com.cinedisc.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cinedisc.app.data.local.ItemStatus
import com.cinedisc.app.ui.detail.TitleDetailScreen
import com.cinedisc.app.ui.edit.EditItemScreen
import com.cinedisc.app.ui.library.LibraryScreen
import com.cinedisc.app.ui.person.PersonScreen
import com.cinedisc.app.ui.scan.ScanScreen
import com.cinedisc.app.ui.search.SearchScreen
import com.cinedisc.app.ui.settings.SettingsScreen
import com.cinedisc.app.ui.stats.StatsScreen
import com.cinedisc.app.ui.theme.WindowWidthTier
import com.cinedisc.app.ui.theme.rememberWindowWidthTier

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

private fun navigateTopLevel(nav: NavHostController, currentRoute: String?, destRoute: String) {
    if (currentRoute != destRoute) {
        if (!nav.popBackStack(destRoute, inclusive = false)) {
            nav.navigate(destRoute) {
                popUpTo(nav.graph.findStartDestination().id) {
                    inclusive = false
                }
                launchSingleTop = true
            }
        }
    }
}

@Composable
fun CinediscNavHost(nav: NavHostController = rememberNavController()) {
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showTopChrome = topDestinations.any { it.route == currentRoute }
    val widthTier = rememberWindowWidthTier()
    val useRail = widthTier != WindowWidthTier.COMPACT

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showTopChrome && !useRail) {
                Column {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(nav, currentRoute, dest.route) },
                                icon = {
                                    Icon(
                                        if (selected) dest.selectedIcon else dest.icon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            if (showTopChrome && useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Spacer(Modifier.weight(1f))
                    topDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(nav, currentRoute, dest.route) },
                            icon = {
                                Icon(
                                    if (selected) dest.selectedIcon else dest.icon,
                                    contentDescription = dest.label,
                                )
                            },
                            label = { Text(dest.label, maxLines = 1) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
            }

            NavHost(
                navController = nav,
                startDestination = Routes.LIBRARY,
                modifier = Modifier.weight(1f).fillMaxHeight(),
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
}
