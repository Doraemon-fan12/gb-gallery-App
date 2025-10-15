package com.example.gbgallery.Cache

import android.content.Context
import android.content.SharedPreferences
import com.example.gbgallery.FileUploadLogics.RepoFile
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * PhotoCacheManager provides caching for GitHub repository files.
 * This helps reduce UI flickering by showing cached data while fresh data is being fetched.
 * Cache is used for initial display, but is always refreshed in the background.
 */
object PhotoCacheManager {
    private const val PREFS_NAME = "photo_cache_prefs"
    private const val KEY_CACHE_DATA = "cached_photos"
    private const val KEY_LAST_FETCH = "last_fetch_time"
    private const val KEY_LAST_APP_OPEN = "last_app_open_time"
    
    // Cache validity: 5 minutes (GitHub tokens expire after ~1 hour, refresh frequently)
    private const val CACHE_VALIDITY_MS = 5 * 60 * 1000L
    
    // Clear cache if app not opened for 1 day (tokens will be expired anyway)
    private const val CACHE_EXPIRY_MS = 24 * 60 * 60 * 1000L
    
    private val gson = Gson()
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Save photos to cache
     */
    suspend fun cachePhotos(context: Context, userId: String, photos: List<RepoFile>) = withContext(Dispatchers.IO) {
        try {
            val prefs = getPrefs(context)
            val json = gson.toJson(photos)
            val currentTime = System.currentTimeMillis()
            
            prefs.edit()
                .putString("${KEY_CACHE_DATA}_$userId", json)
                .putLong("${KEY_LAST_FETCH}_$userId", currentTime)
                .apply()
        } catch (e: Exception) {
            android.util.Log.e("PhotoCache", "Error caching photos", e)
        }
    }
    
    /**
     * Get cached photos (returns null if cache is invalid or expired)
     */
    suspend fun getCachedPhotos(context: Context, userId: String): List<RepoFile>? = withContext(Dispatchers.IO) {
        try {
            val prefs = getPrefs(context)
            val currentTime = System.currentTimeMillis()
            
            // Update last app open time
            prefs.edit().putLong(KEY_LAST_APP_OPEN, currentTime).apply()
            
            // Check if cache should be cleared (app not opened for CACHE_EXPIRY_MS)
            val lastAppOpen = prefs.getLong(KEY_LAST_APP_OPEN, 0L)
            if (lastAppOpen > 0 && (currentTime - lastAppOpen) > CACHE_EXPIRY_MS) {
                // Clear cache if app hasn't been opened in a while
                android.util.Log.d("PhotoCache", "Clearing old cache (last open > 1 day ago)")
                clearCache(context, userId)
                return@withContext null
            }
            
            // Get cached data
            val json = prefs.getString("${KEY_CACHE_DATA}_$userId", null) ?: return@withContext null
            val lastFetch = prefs.getLong("${KEY_LAST_FETCH}_$userId", 0L)
            
            // Clear cache if tokens are likely expired (> 1 hour old)
            val ONE_HOUR_MS = 60 * 60 * 1000L
            if ((currentTime - lastFetch) > ONE_HOUR_MS) {
                android.util.Log.d("PhotoCache", "Clearing cache with expired GitHub tokens (> 1 hour old)")
                clearCache(context, userId)
                return@withContext null
            }
            
            // Parse cached photos
            val type = object : TypeToken<List<RepoFile>>() {}.type
            val photos: List<RepoFile> = gson.fromJson(json, type)
            
            // Return cached data (caller can decide if it needs refresh based on isCacheStale)
            photos
        } catch (e: Exception) {
            android.util.Log.e("PhotoCache", "Error reading cache", e)
            null
        }
    }
    
    /**
     * Check if cache needs refresh (older than CACHE_VALIDITY_MS)
     */
    fun isCacheStale(context: Context, userId: String): Boolean {
        val prefs = getPrefs(context)
        val lastFetch = prefs.getLong("${KEY_LAST_FETCH}_$userId", 0L)
        val currentTime = System.currentTimeMillis()
        return (currentTime - lastFetch) > CACHE_VALIDITY_MS
    }
    
    /**
     * Clear cache for specific user
     */
    suspend fun clearCache(context: Context, userId: String) = withContext(Dispatchers.IO) {
        val prefs = getPrefs(context)
        prefs.edit()
            .remove("${KEY_CACHE_DATA}_$userId")
            .remove("${KEY_LAST_FETCH}_$userId")
            .apply()
    }
    
    /**
     * Clear all cache
     */
    suspend fun clearAllCache(context: Context) = withContext(Dispatchers.IO) {
        val prefs = getPrefs(context)
        prefs.edit().clear().apply()
    }
    
    /**
     * Get cache age in minutes
     */
    fun getCacheAgeMinutes(context: Context, userId: String): Long {
        val prefs = getPrefs(context)
        val lastFetch = prefs.getLong("${KEY_LAST_FETCH}_$userId", 0L)
        val currentTime = System.currentTimeMillis()
        return TimeUnit.MILLISECONDS.toMinutes(currentTime - lastFetch)
    }
}
