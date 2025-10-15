package com.example.gbgallery.Backup

import android.app.*
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.example.gbgallery.MainActivity
import com.example.gbgallery.R
import kotlinx.coroutines.*

/**
 * Persistent background service that monitors MediaStore for new photos
 * and triggers backup automatically, even when the app is closed.
 * 
 * This is similar to how Google Photos works - using a long-running
 * background service with ContentObserver.
 */
class PhotoMonitorService : Service() {
    
    private lateinit var photoObserver: ContentObserver
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var lastTriggerTime = 0L
    private val TRIGGER_DELAY_MS = 5000L // Wait 5 seconds after last change
    
    companion object {
        private const val NOTIFICATION_ID = 1002
        private const val CHANNEL_ID = "photo_monitor_channel"
        private const val ACTION_START_MONITORING = "START_MONITORING"
        private const val ACTION_STOP_MONITORING = "STOP_MONITORING"
        
        fun start(context: Context) {
            val intent = Intent(context, PhotoMonitorService::class.java).apply {
                action = ACTION_START_MONITORING
            }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            
            android.util.Log.d("PhotoMonitorService", "Starting photo monitor service")
        }
        
        fun stop(context: Context) {
            val intent = Intent(context, PhotoMonitorService::class.java).apply {
                action = ACTION_STOP_MONITORING
            }
            context.startService(intent)
            
            android.util.Log.d("PhotoMonitorService", "Stopping photo monitor service")
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        android.util.Log.d("PhotoMonitorService", "Service created")
        
        createNotificationChannel()
        
        // Create and register the ContentObserver
        photoObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                onPhotoChange(uri)
            }
        }
        
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            photoObserver
        )
        
        android.util.Log.d("PhotoMonitorService", "ContentObserver registered")
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING -> {
                android.util.Log.d("PhotoMonitorService", "Starting monitoring")
                startForeground(NOTIFICATION_ID, createNotification())
            }
            ACTION_STOP_MONITORING -> {
                android.util.Log.d("PhotoMonitorService", "Stopping monitoring")
                stopForeground(true)
                stopSelf()
            }
        }
        
        // Return START_STICKY so the service restarts if killed by the system
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
    
    override fun onDestroy() {
        super.onDestroy()
        
        // Unregister observer
        contentResolver.unregisterContentObserver(photoObserver)
        
        // Cancel coroutines
        scope.cancel()
        
        android.util.Log.d("PhotoMonitorService", "Service destroyed")
    }
    
    private fun onPhotoChange(uri: Uri?) {
        android.util.Log.d("PhotoMonitorService", "Photo change detected: $uri")
        
        // Check if backup is enabled
        val prefs = BackupPreferencesManager.getPreferences(this)
        if (!prefs.isBackupEnabled) {
            android.util.Log.d("PhotoMonitorService", "Backup disabled, ignoring change")
            return
        }
        
        // Debounce: Wait for changes to settle before triggering backup
        val now = System.currentTimeMillis()
        lastTriggerTime = now
        
        scope.launch {
            delay(TRIGGER_DELAY_MS)
            
            // Only trigger if no more changes happened in the last 5 seconds
            if (lastTriggerTime == now) {
                android.util.Log.d("PhotoMonitorService", "Changes settled, checking for new photos...")
                
                val newPhotos = FolderScanner.getNewPhotosToBackup(applicationContext)
                if (newPhotos.isNotEmpty()) {
                    android.util.Log.d("PhotoMonitorService", "Found ${newPhotos.size} new photos, triggering backup")
                    BackupWorker.triggerImmediateBackup(applicationContext)
                } else {
                    android.util.Log.d("PhotoMonitorService", "No new photos to backup")
                }
            }
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Photo Monitoring",
                NotificationManager.IMPORTANCE_MIN  // Changed from LOW to MIN (least intrusive)
            ).apply {
                description = "Monitors for new photos to backup automatically"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_SECRET  // Hide on lockscreen
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Auto Backup")
            .setContentText("Active")  // Minimal text
            .setSmallIcon(android.R.drawable.stat_sys_upload)  // System icon instead of app icon
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_MIN)  // Minimum priority
            .setShowWhen(false)  // Hide timestamp
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)  // Hide on lockscreen
            .setSilent(true)  // No sound/vibration
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
