package com.rkbapps.gdealz.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import com.rkbapps.gdealz.ui.screens.MainScreen
import com.rkbapps.gdealz.ui.screens.free_game_details.FreeGameDetailsScreen
import com.rkbapps.gdealz.ui.screens.free_game_details.FreeGameDetailsScreenExpressive
import com.rkbapps.gdealz.ui.tab.settings.SettingsScreen
import com.rkbapps.gdealz.ui.tab.settings.SettingsScreenExpressive
import com.rkbapps.gdealz.ui.tab.settings.notification.NotificationSettingsScreen
import com.rkbapps.gdealz.ui.tab.settings.notification.NotificationSettingsScreenExpressive
import com.rkbapps.gdealz.ui.screens.splash.SplashScreen
import com.rkbapps.gdealz.ui.screens.stores.StoresScreen
import com.rkbapps.gdealz.ui.tab.free.FreeDealsTab
import com.rkbapps.gdealz.ui.tab.free.FreeDealsTabExpressive
import com.rkbapps.gdealz.ui.tab.library.LibraryTab
import com.rkbapps.gdealz.ui.theme.LocalClassicUi


@Composable
fun NavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Routes.Splash,
        enterTransition = navEnterTransition,
        exitTransition = navExitTransition,
        popEnterTransition = navPopEnterTransition,
        popExitTransition = navPopExitTransition,
        predictivePopEnterTransition = navPredictivePopEnterTransition,
        predictivePopExitTransition = navPredictivePopExitTransition,
    ) {
        destinations(navController)
    }
}

@Composable
fun BottomNavigationNavGraph(
    navController: NavHostController,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.FreeDeals,
        enterTransition = navEnterTransition,
        exitTransition = navExitTransition,
        popEnterTransition = navPopEnterTransition,
        popExitTransition = navPopExitTransition,
        predictivePopEnterTransition = navPredictivePopEnterTransition,
        predictivePopExitTransition = navPredictivePopExitTransition,
    ) {
        destinations(navController)
    }
}


fun NavGraphBuilder.destinations(navController: NavHostController) {
    composable<Routes.Splash> {
        SplashScreen(navController)
    }
    composable<Routes.Stores> {
        StoresScreen(navController, isFirstRun = it.toRoute<Routes.Stores>().isFirstRun)
    }
    composable<Routes.FreeDeals> {
        if (LocalClassicUi.current) FreeDealsTab(navController) else FreeDealsTabExpressive(navController)
    }

    composable<Routes.Library> {
        LibraryTab(navController)
    }

    composable<Routes.Main> {
        MainScreen(navController)
    }

    composable<Routes.FreeGameDetails>(
        deepLinks = listOf(
            navDeepLink <Routes.FreeGameDetails>(basePath = DeepLinkBasePaths.FREE_GAME_DETAILS)
        )
    ) {
        if (LocalClassicUi.current) {
            FreeGameDetailsScreen(navController)
        } else {
            FreeGameDetailsScreenExpressive(navController)
        }
    }

    composable<Routes.Settings> {
        if (LocalClassicUi.current) SettingsScreen(navController) else SettingsScreenExpressive(navController)
    }

    composable<Routes.NotificationSettings> {
        if (LocalClassicUi.current) NotificationSettingsScreen(navController) else NotificationSettingsScreenExpressive(navController)
    }


}
