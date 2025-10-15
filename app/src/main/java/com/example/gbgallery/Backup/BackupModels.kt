package com.example.gbgallery.Backup

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Represents a folder that can be backed up
 */
data class BackupFolder(
    val path: String,
    val name: String,
    val photoCount: Int = 0,
    val isCamera: Boolean = false,
    var isEnabled: Boolean = false,
    val lastBackupTime: Long = 0
)

/**
 * Image quality options for uploads
 */
enum class ImageQuality {
    ORIGINAL,   // Full resolution, no compression
    COMPRESSED  // Compressed for smaller file size
}

/**
 * Backup preferences and settings
 */
data class BackupPreferences(
    val isBackupEnabled: Boolean = false,
    val enabledFolders: List<String> = emptyList(), // List of folder paths
    val backupOnWifiOnly: Boolean = true,
    val backupOnChargingOnly: Boolean = false,
    val lastBackupTime: Long = 0,
    val backupImageQuality: ImageQuality = ImageQuality.COMPRESSED,
    val manualUploadImageQuality: ImageQuality = ImageQuality.COMPRESSED
)

/**
 * Manager for backup preferences using SharedPreferences
 */
object BackupPreferencesManager {
    private const val PREFS_NAME = "backup_preferences"
    private const val KEY_BACKUP_ENABLED = "backup_enabled"
    private const val KEY_ENABLED_FOLDERS = "enabled_folders"
    private const val KEY_WIFI_ONLY = "wifi_only"
    private const val KEY_CHARGING_ONLY = "charging_only"
    private const val KEY_LAST_BACKUP = "last_backup_time"
    private const val KEY_BACKED_UP_FILES = "backed_up_files"
    private const val KEY_BACKUP_IMAGE_QUALITY = "backup_image_quality"
    private const val KEY_MANUAL_UPLOAD_IMAGE_QUALITY = "manual_upload_image_quality"
    
    private val gson = Gson()
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Get current backup preferences
     */
    fun getPreferences(context: Context): BackupPreferences {
        val prefs = getPrefs(context)
        val enabledFoldersJson = prefs.getString(KEY_ENABLED_FOLDERS, "[]") ?: "[]"
        val type = object : TypeToken<List<String>>() {}.type
        val enabledFolders: List<String> = gson.fromJson(enabledFoldersJson, type)
        
        return BackupPreferences(
            isBackupEnabled = prefs.getBoolean(KEY_BACKUP_ENABLED, false),
            enabledFolders = enabledFolders,
            backupOnWifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
            backupOnChargingOnly = prefs.getBoolean(KEY_CHARGING_ONLY, false),
            lastBackupTime = prefs.getLong(KEY_LAST_BACKUP, 0),
            backupImageQuality = ImageQuality.valueOf(
                prefs.getString(KEY_BACKUP_IMAGE_QUALITY, ImageQuality.COMPRESSED.name) ?: ImageQuality.COMPRESSED.name
            ),
            manualUploadImageQuality = ImageQuality.valueOf(
                prefs.getString(KEY_MANUAL_UPLOAD_IMAGE_QUALITY, ImageQuality.COMPRESSED.name) ?: ImageQuality.COMPRESSED.name
            )
        )
    }
    
    /**
     * Save backup preferences
     */
    fun savePreferences(context: Context, preferences: BackupPreferences) {
        val prefs = getPrefs(context)
        val enabledFoldersJson = gson.toJson(preferences.enabledFolders)
        
        prefs.edit()
            .putBoolean(KEY_BACKUP_ENABLED, preferences.isBackupEnabled)
            .putString(KEY_ENABLED_FOLDERS, enabledFoldersJson)
            .putBoolean(KEY_WIFI_ONLY, preferences.backupOnWifiOnly)
            .putBoolean(KEY_CHARGING_ONLY, preferences.backupOnChargingOnly)
            .putLong(KEY_LAST_BACKUP, preferences.lastBackupTime)
            .putString(KEY_BACKUP_IMAGE_QUALITY, preferences.backupImageQuality.name)
            .putString(KEY_MANUAL_UPLOAD_IMAGE_QUALITY, preferences.manualUploadImageQuality.name)
            .apply()
    }
    
    /**
     * Enable/disable backup
     */
    fun setBackupEnabled(context: Context, enabled: Boolean) {
        val prefs = getPreferences(context)
        savePreferences(context, prefs.copy(isBackupEnabled = enabled))
    }
    
    /**
     * Add or remove folder from backup
     */
    fun setFolderEnabled(context: Context, folderPath: String, enabled: Boolean) {
        val prefs = getPreferences(context)
        val folders = prefs.enabledFolders.toMutableList()
        
        if (enabled && !folders.contains(folderPath)) {
            folders.add(folderPath)
        } else if (!enabled) {
            folders.remove(folderPath)
        }
        
        savePreferences(context, prefs.copy(enabledFolders = folders))
    }
    
    /**
     * Check if a file has already been backed up
     */
    fun isFileBackedUp(context: Context, filePath: String): Boolean {
        val prefs = getPrefs(context)
        val backedUpFilesJson = prefs.getString(KEY_BACKED_UP_FILES, "[]") ?: "[]"
        val type = object : TypeToken<Set<String>>() {}.type
        val backedUpFiles: Set<String> = try {
            gson.fromJson(backedUpFilesJson, type) ?: emptySet()
        } catch (e: Exception) {
            android.util.Log.e("BackupPrefs", "Error parsing backed up files", e)
            emptySet()
        }
        val isBackedUp = backedUpFiles.contains(filePath)
        android.util.Log.d("BackupPrefs", "File $filePath backed up: $isBackedUp (total: ${backedUpFiles.size})")
        return isBackedUp
    }
    
    /**
     * Mark a file as backed up
     */
    fun markFileAsBackedUp(context: Context, filePath: String) {
        val prefs = getPrefs(context)
        val backedUpFilesJson = prefs.getString(KEY_BACKED_UP_FILES, "[]") ?: "[]"
        val type = object : TypeToken<MutableSet<String>>() {}.type
        val backedUpFiles: MutableSet<String> = try {
            gson.fromJson(backedUpFilesJson, type) ?: mutableSetOf()
        } catch (e: Exception) {
            android.util.Log.e("BackupPrefs", "Error parsing backed up files, creating new set", e)
            mutableSetOf()
        }
        
        backedUpFiles.add(filePath)
        android.util.Log.d("BackupPrefs", "Marked file as backed up: $filePath (total: ${backedUpFiles.size})")
        
        // Keep only last 10,000 entries to prevent bloat
        val trimmedFiles = if (backedUpFiles.size > 10000) {
            backedUpFiles.toList().takeLast(10000).toSet()
        } else {
            backedUpFiles
        }
        
        prefs.edit()
            .putString(KEY_BACKED_UP_FILES, gson.toJson(trimmedFiles))
            .apply()
    }
    
    /**
     * Update last backup time
     */
    fun updateLastBackupTime(context: Context) {
        val prefs = getPreferences(context)
        savePreferences(context, prefs.copy(lastBackupTime = System.currentTimeMillis()))
    }
    
    /**
     * Set backup image quality
     */
    fun setBackupImageQuality(context: Context, quality: ImageQuality) {
        val prefs = getPreferences(context)
        savePreferences(context, prefs.copy(backupImageQuality = quality))
    }
    
    /**
     * Set manual upload image quality
     */
    fun setManualUploadImageQuality(context: Context, quality: ImageQuality) {
        val prefs = getPreferences(context)
        savePreferences(context, prefs.copy(manualUploadImageQuality = quality))
    }
}
