package com.example.gbgallery.Backup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Receives broadcast when new media is added to the device
 * Triggers backup even when app is closed
 */
class MediaAddedReceiver : BroadcastReceiver() {
    
    override fun onReceive(context: Context, intent: Intent) {
        android.util.Log.d("MediaAddedReceiver", "========================================")
        android.util.Log.d("MediaAddedReceiver", "Media broadcast received: ${intent.action}")
        android.util.Log.d("MediaAddedReceiver", "Data: ${intent.data}")
        android.util.Log.d("MediaAddedReceiver", "========================================")
        
        // Check if backup is enabled
        val prefs = BackupPreferencesManager.getPreferences(context)
        android.util.Log.d("MediaAddedReceiver", "Backup enabled: ${prefs.isBackupEnabled}")
        android.util.Log.d("MediaAddedReceiver", "Enabled folders: ${prefs.enabledFolders}")
        
        if (!prefs.isBackupEnabled) {
            android.util.Log.w("MediaAddedReceiver", "Backup disabled, ignoring broadcast")
            return
        }
        
        when (intent.action) {
            Intent.ACTION_MEDIA_SCANNER_FINISHED,
            Intent.ACTION_MEDIA_SCANNER_SCAN_FILE -> {
                val uri: Uri? = intent.data
                android.util.Log.d("MediaAddedReceiver", "Processing media scan: $uri")
                
                // Use PendingResult to keep receiver alive
                val pendingResult = goAsync()
                
                // Delay backup trigger to allow multiple photos to be scanned
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        android.util.Log.d("MediaAddedReceiver", "Waiting 5 seconds for changes to settle...")
                        delay(5000) // Wait 5 seconds
                        
                        android.util.Log.d("MediaAddedReceiver", "Scanning for new photos...")
                        val newPhotos = FolderScanner.getNewPhotosToBackup(context)
                        
                        if (newPhotos.isNotEmpty()) {
                            android.util.Log.d("MediaAddedReceiver", "✅ Found ${newPhotos.size} new photos!")
                            newPhotos.take(3).forEach { photo ->
                                android.util.Log.d("MediaAddedReceiver", "  - $photo")
                            }
                            android.util.Log.d("MediaAddedReceiver", "Triggering BackupWorker...")
                            BackupWorker.triggerImmediateBackup(context)
                        } else {
                            android.util.Log.d("MediaAddedReceiver", "No new photos to backup")
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MediaAddedReceiver", "Error in media receiver", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            else -> {
                android.util.Log.w("MediaAddedReceiver", "Unknown action: ${intent.action}")
            }
        }
    }
}
