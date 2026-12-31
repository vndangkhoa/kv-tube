package com.kvtube.tv.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kvtube.tv.ui.screens.*

@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
fun TvNavHost(currentTheme: String = "youtube") {
    val nav = rememberNavController()
    val authState by com.kvtube.tv.data.auth.TvYouTubeAuth.authState.collectAsState()
    androidx.compose.runtime.LaunchedEffect(authState.loaded, authState.signedIn, authState.skipped) {
        if (authState.loaded && !authState.signedIn && !authState.skipped) {
            nav.navigate("google_login") { launchSingleTop = true }
        }
    }
    CompositionLocalProvider(LocalTvNav provides nav) {
        NavHost(navController = nav, startDestination = "home") {
            composable("google_login") {
                GoogleLoginScreen(onDone = {
                    if (!nav.popBackStack()) {
                        nav.navigate("home") { popUpTo("google_login") { inclusive = true } }
                    }
                })
            }
            composable("home") {
                HomeScreen(
                    onVideoClick = { id -> nav.navigate("player/$id") },
                    onChannelClick = { cid -> if (cid.isNotBlank()) nav.navigate("channel/$cid") },
                )
            }
            composable("latest") {
                LatestScreen(onVideoClick = { id -> nav.navigate("player/$id") })
            }
            composable("search") {
                SearchScreen(onVideoClick = { id -> nav.navigate("player/$id") })
            }
            composable("library") {
                LibraryScreen(onVideoClick = { id -> nav.navigate("player/$id") })
            }
            composable("settings") { SettingsScreen() }
            composable("watch/{videoId}", arguments = listOf(navArgument("videoId") { type = NavType.StringType })) { backStack ->
                val id = backStack.arguments?.getString("videoId") ?: return@composable
                PlayerScreen(
                    videoId = id,
                    onBack = { nav.popBackStack() },
                    onChannelClick = { cid -> if (cid.isNotBlank()) nav.navigate("channel/$cid") },
                )
            }
            composable("player/{videoId}", arguments = listOf(navArgument("videoId") { type = NavType.StringType })) { backStack ->
                val id = backStack.arguments?.getString("videoId") ?: return@composable
                PlayerScreen(
                    videoId = id,
                    onBack = { nav.popBackStack() },
                    onChannelClick = { cid -> if (cid.isNotBlank()) nav.navigate("channel/$cid") },
                )
            }
            composable("channel/{channelId}", arguments = listOf(navArgument("channelId") { type = NavType.StringType })) { backStack ->
                val cid = backStack.arguments?.getString("channelId") ?: return@composable
                ChannelScreen(channelId = cid, onVideoClick = { id -> nav.navigate("player/$id") })
            }
        }
    }
}

val LocalTvNav = staticCompositionLocalOf<androidx.navigation.NavHostController> { error("No NavController") }
