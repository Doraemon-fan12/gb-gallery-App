package com.example.gbgallery.NavHost

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import com.example.gbgallery.Backup.UploadStateManager
import com.example.gbgallery.Models.UploadState
import com.example.gbgallery.Screens.BackupSettingsScreen
import com.example.gbgallery.Screens.FullScreenPhotoViewer
import com.example.gbgallery.Screens.GalleryScreen
import com.example.gbgallery.Screens.LoginSignupScreen
import com.example.gbgallery.Screens.ProfileScreen
import com.example.gbgallery.Screens.TokenSetupScreen
import com.example.gbgallery.Screens.UploadDetailsScreen
import com.example.gbgallery.Screens.WelcomeGuideScreen
import java.net.URLDecoder
import java.net.URLEncoder
import com.example.gbgallery.ViewModels.RepoViewModel
import com.example.gbgallery.ViewModels.authenticationViewModel
import com.example.gbgallery.Utils.SecureStorage
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.ui.platform.LocalContext

const val durationMillis = 320 // Slightly increased duration for smoother transitions

@Composable
fun Navigation(
    repoviewModel: RepoViewModel,
    authenticationViewModel: authenticationViewModel,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    // Shared upload state that can be accessed by multiple screens
    val uploadState = remember { mutableStateOf(UploadState()) }
    
    // Connect upload state to UploadStateManager for backup integration
    LaunchedEffect(Unit) {
        UploadStateManager.setUploadState(uploadState)
    }
    
    // Determine start destination based on authentication and token status
    var startDestination: String = ""
    val isUserLoggedIn = !FirebaseAuth.getInstance().currentUser?.email.isNullOrEmpty()
    val hasGitHubToken = SecureStorage.hasGitHubToken(context)
    
    startDestination = when {
        !isUserLoggedIn -> "login_screen"
        !hasGitHubToken -> "welcome_guide"
        else -> "home_screen"
    }
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = FastOutSlowInEasing
                )
            )
        },
        exitTransition = {
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = FastOutSlowInEasing
                )
            )
        },
        popEnterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = FastOutSlowInEasing
                )
            )
        },
        popExitTransition = {
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = FastOutSlowInEasing
                )
            )
        }
    ) {
        composable("login_screen") {
            LoginSignupScreen(
                navController = navController,
                viewModel = authenticationViewModel
            )
        }
        composable("welcome_guide") {
            WelcomeGuideScreen(
                onUseDefault = {
                    navController.navigate("home_screen") {
                        popUpTo("welcome_guide") { inclusive = true }
                    }
                },
                onCustomSetup = {
                    navController.navigate("token_setup") {
                        popUpTo("welcome_guide") { inclusive = true }
                    }
                }
            )
        }
        composable("token_setup") {
            TokenSetupScreen(
                onTokenConfigured = {
                    navController.navigate("home_screen") {
                        popUpTo("token_setup") { inclusive = true }
                    }
                },
                onSkip = {
                    navController.navigate("home_screen") {
                        popUpTo("token_setup") { inclusive = true }
                    }
                }
            )
        }
        composable("home_screen") {
            GalleryScreen(
                viewModel = repoviewModel,
                navController = navController,
                sharedUploadState = uploadState
            )
        }
        composable("profile_screen") {
            ProfileScreen(
                navController = navController
            )
        }
        composable("upload_details") {
            UploadDetailsScreen(
                navController = navController,
                uploadState = uploadState.value
            )
        }
        composable("photo_viewer/{photoUrl}") { backStackEntry ->
            val encodedUrl = backStackEntry.arguments?.getString("photoUrl") ?: ""
            val photoUrl = URLDecoder.decode(encodedUrl, "UTF-8")
            FullScreenPhotoViewer(
                navController = navController,
                photoUrl = photoUrl
            )
        }
        composable("backup_settings") {
            BackupSettingsScreen(navController = navController)
        }
    }
}
