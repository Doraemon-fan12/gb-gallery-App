package com.example.gbgallery.Backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.example.gbgallery.MainActivity
import com.example.gbgallery.R
import com.example.gbgallery.FileUploadLogics.PhotoUploadManager
import com.example.gbgallery.Models.UploadItem
import com.example.gbgallery.Models.UploadStatus
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker for automatic photo backup
 */
class BackupWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {
    
    
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            android.util.Log.d("BackupWorker", "Starting automatic backup...")
            
            // Create notification channel
            createNotificationChannel()
            
            // Set as foreground service to prevent being killed
            setForegroundAsync(createForegroundInfo("Preparing backup...", 0, 0, true))
            
            // Show initial notification
            showNotification("Preparing backup...", 0, 0, isIndeterminate = true)
            
            // Check if user is logged in
            val currentUser = FirebaseAuth.getInstance().currentUser
            if (currentUser == null) {
                android.util.Log.w("BackupWorker", "User not logged in, skipping backup")
                return@withContext Result.success()
            }
            
            val userId = currentUser.uid
            
            // Check if backup is enabled
            val prefs = BackupPreferencesManager.getPreferences(context)
            if (!prefs.isBackupEnabled) {
                android.util.Log.d("BackupWorker", "Backup disabled, skipping")
                return@withContext Result.success()
            }
            
            // Get new photos to backup
            val photosToBackup = FolderScanner.getNewPhotosToBackup(context)
            
            if (photosToBackup.isEmpty()) {
                android.util.Log.d("BackupWorker", "No new photos to backup")
                cancelNotification()
                return@withContext Result.success()
            }
            
            android.util.Log.d("BackupWorker", "Found ${photosToBackup.size} photos to backup")
            
            val totalPhotos = photosToBackup.size
            
            // Add backup items to shared upload state for UI indication
            val uploadState = UploadStateManager.getUploadState()
            if (uploadState != null) {
                val backupItems = photosToBackup.map { photoPath ->
                    UploadItem(
                        id = UUID.randomUUID().toString(),
                        uri = Uri.fromFile(File(photoPath)),
                        fileName = File(photoPath).name,
                        status = UploadStatus.QUEUED,
                        progress = 0f,
                        message = "Queued for backup"
                    )
                }
                
                uploadState.value = uploadState.value.copy(
                    items = uploadState.value.items + backupItems,
                    isUploading = true
                )
            }
            
            // Report initial progress
            setProgress(
                workDataOf(
                    "progress" to 0,
                    "total" to totalPhotos
                )
            )
            
            // Update foreground notification
            setForegroundAsync(createForegroundInfo(
                "Backing up $totalPhotos ${if (totalPhotos == 1) "photo" else "photos"}...",
                0,
                totalPhotos,
                false
            ))
            
            showNotification(
                "Backing up $totalPhotos ${if (totalPhotos == 1) "photo" else "photos"}...",
                0,
                totalPhotos
            )
            
            // Upload each photo
            var successCount = 0
            var failCount = 0
            val itemIds = mutableListOf<String>()
            
            // Track item IDs if using upload state
            if (uploadState != null) {
                photosToBackup.forEach { photoPath ->
                    val matchingItem = uploadState.value.items.find { 
                        it.uri == Uri.fromFile(File(photoPath)) 
                    }
                    matchingItem?.let { itemIds.add(it.id) }
                }
            }
            
            for ((index, photoPath) in photosToBackup.withIndex()) {
                try {
                    val file = File(photoPath)
                    if (!file.exists()) {
                        android.util.Log.w("BackupWorker", "File not found: $photoPath")
                        continue
                    }
                    
                    // Check if already backed up (防止重复上传)
                    if (BackupPreferencesManager.isFileBackedUp(context, photoPath)) {
                        android.util.Log.d("BackupWorker", "File already backed up, skipping: ${file.name}")
                        continue
                    }
                    
                    val uri = Uri.fromFile(file)
                    val itemId = if (index < itemIds.size) itemIds[index] else null
                    
                    // Update item status to PROCESSING (only if upload state exists)
                    if (uploadState != null && itemId != null) {
                        uploadState.value = uploadState.value.copy(
                            items = uploadState.value.items.map { item ->
                                if (item.id == itemId) {
                                    item.copy(status = UploadStatus.PROCESSING)
                                } else item
                            }
                        )
                    }
                    
                    // Upload photo
                    var uploadSuccess = false
                    var uploadError: String? = null
                    
                    PhotoUploadManager.uploadPhoto(
                        context = context,
                        uri = uri,
                        userId = userId,
                        imageQuality = prefs.backupImageQuality,
                        onProgress = { message, progressFloat ->
                            android.util.Log.d("BackupWorker", "Uploading: $message ($progressFloat%)")
                            
                            // Update upload state with progress (only if state exists and not null)
                            uploadState?.let { state ->
                                itemId?.let { id ->
                                    try {
                                        state.value = state.value.copy(
                                            items = state.value.items.map { item ->
                                                if (item.id == id) {
                                                    item.copy(
                                                        status = UploadStatus.UPLOADING,
                                                        progress = progressFloat,
                                                        message = message
                                                    )
                                                } else {
                                                    item
                                                }
                                            }
                                        )
                                    } catch (e: Exception) {
                                        android.util.Log.w("BackupWorker", "UI state lost, continuing backup in background")
                                    }
                                }
                            }
                        },
                        onSuccess = {
                            uploadSuccess = true
                            android.util.Log.d("BackupWorker", "Uploaded: ${file.name}")
                            
                            // Mark as backed up IMMEDIATELY to prevent duplicates
                            BackupPreferencesManager.markFileAsBackedUp(context, photoPath)
                            
                            // Update upload state (only if state exists)
                            uploadState?.let { state ->
                                itemId?.let { id ->
                                    try {
                                        state.value = state.value.copy(
                                            items = state.value.items.map { item ->
                                                if (item.id == id) {
                                                    item.copy(
                                                        status = UploadStatus.COMPLETED,
                                                        progress = 1.0f,
                                                        message = "Backup complete"
                                                    )
                                                } else {
                                                    item
                                                }
                                            }
                                        )
                                    } catch (e: Exception) {
                                        android.util.Log.w("BackupWorker", "UI state lost, but backup succeeded")
                                    }
                                }
                            }
                        },
                        onError = { error ->
                            uploadError = error
                            android.util.Log.e("BackupWorker", "Failed to upload ${file.name}: $error")
                            
                            // Update upload state (only if state exists)
                            uploadState?.let { state ->
                                itemId?.let { id ->
                                    try {
                                        state.value = state.value.copy(
                                            items = state.value.items.map { item ->
                                                if (item.id == id) {
                                                    item.copy(
                                                        status = UploadStatus.FAILED,
                                                        message = error
                                                    )
                                                } else {
                                                    item
                                                }
                                            }
                                        )
                                    } catch (e: Exception) {
                                        android.util.Log.w("BackupWorker", "UI state lost during error")
                                    }
                                }
                            }
                        }
                    )
                    
                    // Wait a bit for the upload to complete (synchronous-like behavior)
                    kotlinx.coroutines.delay(1000)
                    
                    if (uploadSuccess) {
                        successCount++
                    } else {
                        failCount++
                    }
                    
                    // Update progress
                    val progress = index + 1
                    
                    // Report progress to WorkManager
                    setProgress(
                        workDataOf(
                            "progress" to progress,
                            "total" to totalPhotos
                        )
                    )
                    
                    // Update foreground notification
                    setForegroundAsync(createForegroundInfo(
                        "Backing up photos ($progress/$totalPhotos)...",
                        progress,
                        totalPhotos,
                        false
                    ))
                    
                    showNotification(
                        "Backing up photos ($progress/$totalPhotos)...",
                        progress,
                        totalPhotos
                    )
                    
                    // Small delay between uploads
                    kotlinx.coroutines.delay(500)
                    
                } catch (e: Exception) {
                    android.util.Log.e("BackupWorker", "Error backing up $photoPath", e)
                    failCount++
                }
            }
            
            // Update last backup time
            if (successCount > 0) {
                BackupPreferencesManager.updateLastBackupTime(context)
            }
            
            android.util.Log.d("BackupWorker", "Backup complete: $successCount succeeded, $failCount failed")
            
            // Clear upload state isUploading flag if all backups are done
            try {
                uploadState?.let { state ->
                    val allBackupItemsCompleted = state.value.items
                        .filter { itemIds.contains(it.id) }
                        .all { it.status == UploadStatus.COMPLETED || it.status == UploadStatus.FAILED }
                    
                    if (allBackupItemsCompleted) {
                        state.value = state.value.copy(isUploading = false)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("BackupWorker", "UI state lost at completion")
            }
            
            // Show completion notification
            if (successCount > 0) {
                showCompletionNotification(
                    "Backup complete",
                    "$successCount ${if (successCount == 1) "photo" else "photos"} backed up successfully"
                )
            } else if (failCount > 0) {
                showCompletionNotification(
                    "Backup failed",
                    "Failed to backup $failCount ${if (failCount == 1) "photo" else "photos"}"
                )
            }
            
            Result.success()
            
        } catch (e: Exception) {
            android.util.Log.e("BackupWorker", "Backup worker failed", e)
            showCompletionNotification("Backup error", "An error occurred during backup")
            Result.retry()
        }
    }
    
    /**
     * Create ForegroundInfo for foreground service
     */
    private fun createForegroundInfo(
        title: String,
        progress: Int,
        total: Int,
        isIndeterminate: Boolean = false
    ): ForegroundInfo {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        
        if (isIndeterminate) {
            notification.setProgress(0, 0, true)
        } else if (total > 0) {
            notification.setProgress(total, progress, false)
            notification.setContentText("$progress of $total photos")
        }
        
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification.build(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification.build())
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Photo Backup",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Automatic photo backup notifications"
            }
            
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun showNotification(
        title: String,
        progress: Int,
        total: Int,
        isIndeterminate: Boolean = false
    ) {
        try {
            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE
            )
            
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            
            if (isIndeterminate) {
                notification.setProgress(0, 0, true)
            } else if (total > 0) {
                notification.setProgress(total, progress, false)
                notification.setContentText("$progress of $total photos")
            }
            
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIFICATION_ID, notification.build())
        } catch (e: Exception) {
            android.util.Log.e("BackupWorker", "Failed to show notification", e)
        }
    }
    
    private fun showCompletionNotification(title: String, message: String) {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }
    
    private fun cancelNotification() {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NOTIFICATION_ID)
    }
    
    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "backup_channel"
        const val WORK_TAG = "backup_work"
        private const val WORK_NAME = "AutomaticBackupWork"
        
        /**
         * Schedule periodic backup work
         */
        fun scheduleBackup(context: Context) {
            // Cancel any existing work first
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                // Add ContentUri trigger for instant detection
                .addContentUriTrigger(
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true
                )
                .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
                .setTriggerContentMaxDelay(10, TimeUnit.SECONDS)
                .build()
            
            // Use 15 minute periodic as minimum (Android requirement)
            val backupRequest = PeriodicWorkRequestBuilder<BackupWorker>(
                15, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
                .addTag(WORK_TAG)
                .build()
            
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                backupRequest
            )
            
            android.util.Log.d("BackupWorker", "Scheduled backup: 15min periodic + ContentUri trigger")
        }
        
        /**
         * Cancel scheduled backup work
         */
        fun cancelBackup(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            android.util.Log.d("BackupWorker", "Cancelled scheduled backup")
        }
        
        /**
         * Trigger immediate backup (one-time)
         */
        fun triggerImmediateBackup(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            
            val backupRequest = OneTimeWorkRequestBuilder<BackupWorker>()
                .setConstraints(constraints)
                .addTag(WORK_TAG)
                .build()
            
            WorkManager.getInstance(context).enqueue(backupRequest)
            
            android.util.Log.d("BackupWorker", "Triggered immediate backup")
        }
    }
}
