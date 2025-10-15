package com.example.gbgallery.Backup

import android.content.Context
import android.database.Cursor
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Scans device for folders containing photos
 */
object FolderScanner {
    
    /**
     * Scan device for all folders containing photos
     */
    suspend fun scanPhotoFolders(context: Context): List<BackupFolder> = withContext(Dispatchers.IO) {
        val folders = mutableMapOf<String, MutableList<String>>()
        
        try {
            // Query MediaStore for all images
            val projection = arrayOf(
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.DATE_ADDED
            )
            
            val cursor: Cursor? = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )
            
            cursor?.use {
                val dataColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                
                while (it.moveToNext()) {
                    val filePath = it.getString(dataColumn)
                    val file = File(filePath)
                    
                    if (file.exists()) {
                        val folderPath = file.parent ?: continue
                        
                        if (!folders.containsKey(folderPath)) {
                            folders[folderPath] = mutableListOf()
                        }
                        folders[folderPath]?.add(filePath)
                    }
                }
            }
            
            // Get backup preferences to mark enabled folders
            val prefs = BackupPreferencesManager.getPreferences(context)
            
            // Convert to BackupFolder list
            folders.map { (path, files) ->
                val folderName = File(path).name
                val isCamera = isCameraFolder(path)
                val isEnabled = prefs.enabledFolders.contains(path)
                
                BackupFolder(
                    path = path,
                    name = folderName,
                    photoCount = files.size,
                    isCamera = isCamera,
                    isEnabled = isEnabled
                )
            }.sortedWith(compareByDescending<BackupFolder> { it.isCamera }.thenByDescending { it.photoCount })
            
        } catch (e: Exception) {
            android.util.Log.e("FolderScanner", "Error scanning folders", e)
            emptyList()
        }
    }
    
    /**
     * Get new photos from enabled folders that haven't been backed up
     */
    suspend fun getNewPhotosToBackup(context: Context): List<String> = withContext(Dispatchers.IO) {
        val newPhotos = mutableListOf<String>()
        val prefs = BackupPreferencesManager.getPreferences(context)
        
        if (!prefs.isBackupEnabled || prefs.enabledFolders.isEmpty()) {
            return@withContext emptyList()
        }
        
        try {
            // Query MediaStore for images in enabled folders
            val projection = arrayOf(
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_MODIFIED
            )
            
            val cursor: Cursor? = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )
            
            cursor?.use {
                val dataColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                
                while (it.moveToNext()) {
                    val filePath = it.getString(dataColumn)
                    val file = File(filePath)
                    
                    if (file.exists()) {
                        val folderPath = file.parent ?: continue
                        
                        // Check if this folder is enabled for backup
                        if (prefs.enabledFolders.contains(folderPath)) {
                            // Check if not already backed up
                            if (!BackupPreferencesManager.isFileBackedUp(context, filePath)) {
                                newPhotos.add(filePath)
                            }
                        }
                    }
                }
            }
            
            android.util.Log.d("FolderScanner", "Found ${newPhotos.size} new photos to backup")
            newPhotos
            
        } catch (e: Exception) {
            android.util.Log.e("FolderScanner", "Error getting new photos", e)
            emptyList()
        }
    }
    
    /**
     * Check if a folder path is likely the Camera folder
     */
    private fun isCameraFolder(path: String): Boolean {
        val lowerPath = path.lowercase()
        return lowerPath.contains("camera") || 
               lowerPath.contains("dcim") ||
               path == "${Environment.getExternalStorageDirectory()}/DCIM/Camera"
    }
}
