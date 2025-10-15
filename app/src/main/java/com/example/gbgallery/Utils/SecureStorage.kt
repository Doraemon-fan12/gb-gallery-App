package com.example.gbgallery.Utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/**
 * Secure storage utility using EncryptedSharedPreferences for sensitive data
 * This class provides encrypted storage for GitHub tokens and other secrets
 */
object SecureStorage {
    
    private const val TAG = "SecureStorage"
    private const val PREFERENCES_NAME = "gb_gallery_secure_prefs"
    private const val GITHUB_TOKEN_KEY = "github_token"
    private const val GITHUB_USERNAME_KEY = "github_username"
    private const val GITHUB_REPO_KEY = "github_repo"
    private const val DEFAULT_CONFIG_KEY = "default_config_initialized"
    
    // Default repository settings
    private const val DEFAULT_USERNAME = "Doraemon-fan12"
    private const val DEFAULT_REPO = "gb-gallery"
    
    private var encryptedPreferences: SharedPreferences? = null
    
    /**
     * Initialize encrypted shared preferences
     */
    private fun getEncryptedPreferences(context: Context): SharedPreferences {
        if (encryptedPreferences == null) {
            try {
                val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
                
                encryptedPreferences = EncryptedSharedPreferences.create(
                    PREFERENCES_NAME,
                    masterKeyAlias,
                    context,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create encrypted preferences", e)
                // Fallback to regular SharedPreferences in case of encryption failure
                encryptedPreferences = context.getSharedPreferences(
                    "${PREFERENCES_NAME}_fallback", 
                    Context.MODE_PRIVATE
                )
            }
        }
        return encryptedPreferences!!
    }
    
    /**
     * Store GitHub token securely
     */
    fun storeGitHubToken(context: Context, token: String): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.edit().putString(GITHUB_TOKEN_KEY, token).apply()
            Log.d(TAG, "GitHub token stored successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to store GitHub token", e)
            false
        }
    }
    
    /**
     * Retrieve GitHub token securely
     */
    fun getGitHubToken(context: Context): String? {
        return try {
            val prefs = getEncryptedPreferences(context)
            val token = prefs.getString(GITHUB_TOKEN_KEY, null)
            if (token.isNullOrBlank()) {
                Log.w(TAG, "No GitHub token found in secure storage")
                null
            } else {
                Log.d(TAG, "GitHub token retrieved successfully")
                token
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve GitHub token", e)
            null
        }
    }
    
    /**
     * Check if GitHub token is stored
     */
    fun hasGitHubToken(context: Context): Boolean {
        return !getGitHubToken(context).isNullOrBlank()
    }
    
    /**
     * Remove GitHub token from secure storage
     */
    fun clearGitHubToken(context: Context): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.edit().remove(GITHUB_TOKEN_KEY).apply()
            Log.d(TAG, "GitHub token cleared successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear GitHub token", e)
            false
        }
    }
    
    /**
     * Validate GitHub token format
     */
    fun isValidGitHubToken(token: String?): Boolean {
        return !token.isNullOrBlank() && 
               (token.startsWith("ghp_") || token.startsWith("github_pat_")) &&
               token.length >= 40
    }
    
    /**
     * Store GitHub username
     */
    fun storeGitHubUsername(context: Context, username: String): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.edit().putString(GITHUB_USERNAME_KEY, username).apply()
            Log.d(TAG, "GitHub username stored successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to store GitHub username", e)
            false
        }
    }
    
    /**
     * Get GitHub username with fallback to default
     */
    fun getGitHubUsername(context: Context): String {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.getString(GITHUB_USERNAME_KEY, null) ?: DEFAULT_USERNAME
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve GitHub username, using default", e)
            DEFAULT_USERNAME
        }
    }
    
    /**
     * Store GitHub repository name
     */
    fun storeGitHubRepo(context: Context, repo: String): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.edit().putString(GITHUB_REPO_KEY, repo).apply()
            Log.d(TAG, "GitHub repository stored successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to store GitHub repository", e)
            false
        }
    }
    
    /**
     * Get GitHub repository with fallback to default
     */
    fun getGitHubRepo(context: Context): String {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.getString(GITHUB_REPO_KEY, null) ?: DEFAULT_REPO
        } catch (e: Exception) {
            Log.e(TAG, "Failed to retrieve GitHub repository, using default", e)
            DEFAULT_REPO
        }
    }
    
    /**
     * Initialize default repository settings (without token - token provided by user)
     */
    fun initializeDefaultRepoSettings(context: Context, username: String, repo: String): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            val isRepoInitialized = prefs.getBoolean("${DEFAULT_CONFIG_KEY}_repo", false)
            
            if (!isRepoInitialized) {
                prefs.edit().apply {
                    putString(GITHUB_USERNAME_KEY, username)
                    putString(GITHUB_REPO_KEY, repo)
                    putBoolean("${DEFAULT_CONFIG_KEY}_repo", true)
                    apply()
                }
                Log.d(TAG, "Default repository settings initialized successfully")
            } else {
                Log.d(TAG, "Default repository settings already exist")
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize default repository settings", e)
            false
        }
    }
    
    /**
     * Setup default configuration with user-provided token
     */
    fun setupDefaultConfiguration(context: Context, userToken: String): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            val currentUsername = prefs.getString(GITHUB_USERNAME_KEY, null)
            val currentRepo = prefs.getString(GITHUB_REPO_KEY, null)
            
            prefs.edit().apply {
                putString(GITHUB_TOKEN_KEY, userToken)
                // Keep existing username/repo or use defaults
                if (currentUsername == null) {
                    putString(GITHUB_USERNAME_KEY, DEFAULT_USERNAME)
                }
                if (currentRepo == null) {
                    putString(GITHUB_REPO_KEY, DEFAULT_REPO)
                }
                apply()
            }
            Log.d(TAG, "Default configuration with user token setup successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to setup default configuration", e)
            false
        }
    }
    
    /**
     * Check if using default repository settings
     */
    fun isUsingDefaultRepo(context: Context): Boolean {
        return getGitHubUsername(context) == DEFAULT_USERNAME && 
               getGitHubRepo(context) == DEFAULT_REPO
    }
    
    /**
     * Clear all secure data (for logout/reset)
     */
    fun clearAllSecureData(context: Context): Boolean {
        return try {
            val prefs = getEncryptedPreferences(context)
            prefs.edit().clear().apply()
            Log.d(TAG, "All secure data cleared successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear secure data", e)
            false
        }
    }
}