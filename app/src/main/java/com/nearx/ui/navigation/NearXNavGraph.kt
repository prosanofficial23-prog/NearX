package com.nearx.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nearx.ui.screens.AboutScreen
import com.nearx.ui.screens.DiagnosticsScreen
import com.nearx.ui.screens.DirectChatScreen
import com.nearx.ui.screens.GroupChatScreen
import com.nearx.ui.screens.HomeScreen
import com.nearx.ui.screens.OnboardingScreen
import com.nearx.ui.screens.PermissionsScreen
import com.nearx.ui.screens.PrivacySettingsScreen
import com.nearx.ui.screens.ProfileScreen
import com.nearx.ui.screens.QrGeneratorScreen
import com.nearx.ui.screens.QrScannerScreen
import com.nearx.ui.screens.SettingsScreen
import com.nearx.ui.screens.StorageSettingsScreen
import com.nearx.ui.viewmodel.MainViewModel

object Routes {
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS = "permissions"
    const val HOME = "home"
    const val CHAT = "chat/{conversationId}/{title}"
    const val GROUP_CHAT = "group/{groupId}/{title}"
    const val PROFILE = "profile"
    const val QR_GENERATE = "qr/generate"
    const val QR_SCAN = "qr/scan"
    const val SETTINGS = "settings"
    const val PRIVACY = "settings/privacy"
    const val DIAGNOSTICS = "settings/diagnostics"
    const val STORAGE = "settings/storage"
    const val ABOUT = "settings/about"
}

@Composable
fun NearXNavGraph(mainViewModel: MainViewModel) {
    val navController = rememberNavController()
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val startDestination = if (settings.onboardingCompleted) Routes.HOME else Routes.ONBOARDING

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onContinue = { name, about ->
                    mainViewModel.completeOnboarding(name, about)
                    navController.navigate(Routes.PERMISSIONS) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.PERMISSIONS) {
            PermissionsScreen(
                onDone = {
                    mainViewModel.startBluetoothLayer()
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.PERMISSIONS) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                viewModel = mainViewModel,
                onOpenChat = { id, title, isGroup ->
                    val encoded = java.net.URLEncoder.encode(title, "UTF-8")
                    if (isGroup) navController.navigate("group/$id/$encoded")
                    else navController.navigate("chat/$id/$encoded")
                },
                onOpenProfile = { navController.navigate(Routes.PROFILE) },
                onOpenQrGenerate = { navController.navigate(Routes.QR_GENERATE) },
                onOpenQrScan = { navController.navigate(Routes.QR_SCAN) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }
        composable(
            route = Routes.CHAT,
            arguments = listOf(
                navArgument("conversationId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType }
            )
        ) { entry ->
            val id = entry.arguments?.getString("conversationId").orEmpty()
            val title = java.net.URLDecoder.decode(entry.arguments?.getString("title").orEmpty(), "UTF-8")
            DirectChatScreen(
                conversationId = id,
                title = title,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.GROUP_CHAT,
            arguments = listOf(
                navArgument("groupId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType }
            )
        ) { entry ->
            val id = entry.arguments?.getString("groupId").orEmpty()
            val title = java.net.URLDecoder.decode(entry.arguments?.getString("title").orEmpty(), "UTF-8")
            GroupChatScreen(
                groupId = id,
                title = title,
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.PROFILE) {
            ProfileScreen(
                viewModel = mainViewModel,
                onOpenQr = { navController.navigate(Routes.QR_GENERATE) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.QR_GENERATE) {
            QrGeneratorScreen(
                viewModel = mainViewModel,
                onOpenScanner = { navController.navigate(Routes.QR_SCAN) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.QR_SCAN) {
            QrScannerScreen(
                viewModel = mainViewModel,
                onPaired = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                viewModel = mainViewModel,
                onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                onOpenStorage = { navController.navigate(Routes.STORAGE) },
                onOpenAbout = { navController.navigate(Routes.ABOUT) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.PRIVACY) {
            PrivacySettingsScreen(viewModel = mainViewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(viewModel = mainViewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.STORAGE) {
            StorageSettingsScreen(viewModel = mainViewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { navController.popBackStack() })
        }
    }
}
