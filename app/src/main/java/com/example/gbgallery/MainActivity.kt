package com.example.gbgallery

import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.gbgallery.NavHost.Navigation
import com.example.gbgallery.Screens.GalleryScreen
import com.example.gbgallery.Screens.SplashScreen
import com.example.gbgallery.Utils.NotificationPermissionHelper
import com.example.gbgallery.Utils.SecureStorage
import com.example.gbgallery.ViewModels.RepoViewModel
import com.example.gbgallery.ViewModels.authenticationViewModel
import com.example.gbgallery.ui.theme.GbGalleryTheme

class MainActivity : ComponentActivity() {
    private val repoviewModel: RepoViewModel by viewModels()
    private val authviewModel: authenticationViewModel by viewModels()
    
    override fun onCreate(savedInstanceState: Bundle?) {
        // Install splash screen before super.onCreate()
        val splashScreen = installSplashScreen()
        
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Initialize default token from BuildConfig if not already set
        initializeDefaultToken()
        
        // Request notification permission for Android 13+
        requestNotificationPermissionIfNeeded()
        
        setContent {
            GbGalleryTheme {
                var showCustomSplash by remember { mutableStateOf(true) }
                
                if (showCustomSplash) {
                    // Custom animated splash that replaces the system one
                    SplashScreen(
                        onSplashFinished = { 
                            showCustomSplash = false
                        }
                    )
                } else {
                    // Main app content
                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        Navigation(
                            repoviewModel = repoviewModel,
                            authenticationViewModel = authviewModel,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }
    
    /**
     * Initialize default GitHub token from BuildConfig into SecureStorage
     * This runs once on app startup to ensure token is available
     */
    private fun initializeDefaultToken() {
        try {
            // Check if token is already stored
            if (!SecureStorage.hasGitHubToken(this)) {
                // Get token from BuildConfig (injected at build time from keystore.properties)
                val buildConfigToken = BuildConfig.GITHUB_TOKEN
                
                if (buildConfigToken.isNotEmpty() && SecureStorage.isValidGitHubToken(buildConfigToken)) {
                    // Store the token securely
                    val success = SecureStorage.storeGitHubToken(this, buildConfigToken)
                    if (success) {
                        Log.d("MainActivity", "Default GitHub token initialized successfully")
                        
                        // Also initialize default repository settings
                        SecureStorage.initializeDefaultRepoSettings(
                            this,
                            "Doraemon-fan12",
                            "gb-gallery"
                        )
                    } else {
                        Log.e("MainActivity", "Failed to store default GitHub token")
                    }
                } else {
                    Log.w("MainActivity", "No valid GitHub token found in BuildConfig")
                }
            } else {
                Log.d("MainActivity", "GitHub token already configured")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error initializing default token", e)
        }
    }
    
    private fun requestNotificationPermissionIfNeeded() {
        if (!NotificationPermissionHelper.hasNotificationPermission(this)) {
            Log.d("MainActivity", "Requesting notification permission")
            NotificationPermissionHelper.requestNotificationPermission(this)
        } else {
            Log.d("MainActivity", "Notification permission already granted")
        }
    }
    
    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        when (requestCode) {
            NotificationPermissionHelper.NOTIFICATION_PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Log.d("MainActivity", "Notification permission granted")
                    Toast.makeText(
                        this,
                        "Notification permission granted. Backup progress will be shown.",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Log.d("MainActivity", "Notification permission denied")
                    Toast.makeText(
                        this,
                        "Notification permission denied. You won't see backup progress notifications.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    GbGalleryTheme {
        Greeting("Android")
    }
}