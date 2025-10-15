package com.example.gbgallery.Backup

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Observes changes to the MediaStore to detect new photos
 * and triggers automatic backup when enabled
 */
class PhotoChangeObserver(
    private val context: Context,
    handler: Handler = Handler(Looper.getMainLooper())
) : ContentObserver(handler) {
    
    private val scope = CoroutineScope(Dispatchers.IO)
    private var lastTriggerTime = 0L
    private val TRIGGER_DELAY_MS = 5000L // Wait 5 seconds after last change
    
    companion object {
        private var instance: PhotoChangeObserver? = null
        
        fun start(context: Context) {
            if (instance == null) {
                instance = PhotoChangeObserver(context.applicationContext)
                
                // Register for external storage changes
                context.contentResolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    instance!!
                )
                
                android.util.Log.d("PhotoChangeObserver", "Started observing photo changes")
            }
        }
        
        fun stop(context: Context) {
            instance?.let {
                context.contentResolver.unregisterContentObserver(it)
                instance = null
                android.util.Log.d("PhotoChangeObserver", "Stopped observing photo changes")
            }
        }
    }
    
    override fun onChange(selfChange: Boolean) {
        onChange(selfChange, null)
    }
    
    override fun onChange(selfChange: Boolean, uri: Uri?) {
        super.onChange(selfChange, uri)
        
        android.util.Log.d("PhotoChangeObserver", "Photo change detected: $uri")
        
        // Check if backup is enabled
        val prefs = BackupPreferencesManager.getPreferences(context)
        if (!prefs.isBackupEnabled) {
            android.util.Log.d("PhotoChangeObserver", "Backup disabled, ignoring change")
            return
        }
        
        // Debounce: Wait for changes to settle before triggering backup
        val now = System.currentTimeMillis()
        lastTriggerTime = now
        
        scope.launch {
            delay(TRIGGER_DELAY_MS)
            
            // Only trigger if no more changes happened in the last 5 seconds
            if (lastTriggerTime == now) {
                android.util.Log.d("PhotoChangeObserver", "Changes settled, checking for new photos...")
                
                val newPhotos = FolderScanner.getNewPhotosToBackup(context)
                if (newPhotos.isNotEmpty()) {
                    android.util.Log.d("PhotoChangeObserver", "Found ${newPhotos.size} new photos, triggering backup")
                    BackupWorker.triggerImmediateBackup(context)
                } else {
                    android.util.Log.d("PhotoChangeObserver", "No new photos to backup")
                }
            }
        }
    }
}
