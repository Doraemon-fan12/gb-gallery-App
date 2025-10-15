package com.example.gbgallery

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.gbgallery.Backup.BackupPreferencesManager
import com.example.gbgallery.Backup.PhotoChangeObserver
import com.example.gbgallery.Utils.SecureStorage

class GbGalleryApplication : Application() {
    
    override fun onCreate() {
        super.onCreate()
        
        // Initialize default GitHub configuration
        initializeDefaultGitHubConfig()
        
        // Create notification channel for backups
        createNotificationChannel()
        
        // Start photo change observer if backup is enabled
        val prefs = BackupPreferencesManager.getPreferences(this)
        if (prefs.isBackupEnabled) {
            PhotoChangeObserver.start(this)
            android.util.Log.d("GbGalleryApp", "Photo observer started on app launch")
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "backup_channel",
                "Photo Backup",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Automatic photo backup notifications"
            }
            
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            
            android.util.Log.d("GbGalleryApp", "Notification channel created")
        }
    }
    
    private fun initializeDefaultGitHubConfig() {
        // Initialize default GitHub repository settings only
        // Token will be provided by user through the UI
        val defaultUsername = "Doraemon-fan12"
        val defaultRepo = "gb-gallery"
        SecureStorage.initializeDefaultRepoSettings(this, defaultUsername, defaultRepo)
        android.util.Log.d("GbGalleryApp", "Default GitHub repository settings initialized")
    }
}
