package com.example.gbgallery.Screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.gbgallery.Backup.BackupFolder
import com.example.gbgallery.Backup.BackupPreferencesManager
import com.example.gbgallery.Backup.BackupWorker
import com.example.gbgallery.Backup.FolderScanner
import com.example.gbgallery.Backup.ImageQuality
import com.example.gbgallery.Backup.PhotoMonitorService
import com.example.gbgallery.Utils.NotificationPermissionHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var isBackupEnabled by remember { mutableStateOf(false) }
    var folders by remember { mutableStateOf<List<BackupFolder>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var lastBackupTime by remember { mutableStateOf(0L) }
    var hasPermission by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember { mutableStateOf(false) }
    var isBackupRunning by remember { mutableStateOf(false) }
    var backupProgress by remember { mutableStateOf(0) }
    var backupTotal by remember { mutableStateOf(0) }
    var backupImageQuality by remember { mutableStateOf(ImageQuality.COMPRESSED) }
    var manualUploadImageQuality by remember { mutableStateOf(ImageQuality.COMPRESSED) }
    
    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
        if (isGranted) {
            // Scan for folders after permission granted
            scope.launch {
                folders = FolderScanner.scanPhotoFolders(context)
                isLoading = false
            }
        } else {
            isLoading = false
        }
    }
    
    // Check permission and load data
    LaunchedEffect(Unit) {
        // Check which permission to request based on Android version
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        
        val granted = ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
        
        hasPermission = granted
        
        // Check notification permission
        hasNotificationPermission = NotificationPermissionHelper.hasNotificationPermission(context)
        
        if (granted) {
            val prefs = BackupPreferencesManager.getPreferences(context)
            isBackupEnabled = prefs.isBackupEnabled
            lastBackupTime = prefs.lastBackupTime
            backupImageQuality = prefs.backupImageQuality
            manualUploadImageQuality = prefs.manualUploadImageQuality
            
            // Scan for folders
            folders = FolderScanner.scanPhotoFolders(context)
            isLoading = false
        } else {
            // Request permission
            permissionLauncher.launch(permission)
        }
    }
    
    // Monitor backup worker status
    LaunchedEffect(Unit) {
        WorkManager.getInstance(context)
            .getWorkInfosByTagLiveData(BackupWorker.WORK_TAG)
            .observeForever { workInfos ->
                val runningWork = workInfos?.firstOrNull { 
                    it.state == WorkInfo.State.RUNNING 
                }
                
                isBackupRunning = runningWork != null
                
                if (runningWork != null) {
                    backupProgress = runningWork.progress.getInt("progress", 0)
                    backupTotal = runningWork.progress.getInt("total", 0)
                }
                
                // Update last backup time when work completes
                if (workInfos?.any { it.state == WorkInfo.State.SUCCEEDED } == true) {
                    lastBackupTime = BackupPreferencesManager.getPreferences(context).lastBackupTime
                }
            }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup Settings") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Backup Enable/Disable Toggle
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Automatic Backup",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Back up photos automatically to cloud",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isBackupEnabled,
                            onCheckedChange = { enabled ->
                                isBackupEnabled = enabled
                                BackupPreferencesManager.setBackupEnabled(context, enabled)
                                
                                // Schedule or cancel background backup
                                if (enabled) {
                                    BackupWorker.scheduleBackup(context)
                                    // Note: Not using persistent foreground service to avoid "Active Apps" listing
                                    // Backup will run periodically (every 15 minutes) via WorkManager
                                    android.util.Log.d("BackupSettings", "Backup scheduled (periodic every 15 min)")
                                    
                                    // Enable camera folder by default when backup is enabled
                                    val cameraFolder = folders.find { it.isCamera }
                                    if (cameraFolder != null && !cameraFolder.isEnabled) {
                                        BackupPreferencesManager.setFolderEnabled(
                                            context,
                                            cameraFolder.path,
                                            true
                                        )
                                        // Refresh folder list
                                        scope.launch {
                                            folders = FolderScanner.scanPhotoFolders(context)
                                        }
                                    }
                                } else {
                                    BackupWorker.cancelBackup(context)
                                    android.util.Log.d("BackupSettings", "Backup cancelled")
                                }
                            }
                        )
                    }
                }
            }
            
            // Notification Permission Warning
            if (isBackupEnabled && !hasNotificationPermission) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clickable {
                                NotificationPermissionHelper.openNotificationSettings(context)
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Notifications",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Tap to allow notifications and see backup progress",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)
                                )
                            }
                            Icon(
                                Icons.Default.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
            
            // Manual Backup Button
            if (isBackupEnabled && hasPermission) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            if (isBackupRunning) {
                                // Show progress indicator
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Backup in progress...",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (backupTotal > 0) {
                                            Text(
                                                text = "$backupProgress of $backupTotal photos",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                
                                if (backupTotal > 0) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = if (backupTotal > 0) backupProgress.toFloat() / backupTotal.toFloat() else 0f,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                // Show backup button
                                Button(
                                    onClick = {
                                        BackupWorker.triggerImmediateBackup(context)
                                        android.util.Log.d("BackupSettings", "Manual backup triggered")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        Icons.Default.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Backup Now")
                                }
                            }
                        }
                    }
                }
            }
            
            // Last Backup Time
            if (lastBackupTime > 0) {
                item {
                    Text(
                        text = "Last backup: ${formatBackupTime(lastBackupTime)}",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            // Image Quality Settings Header
            item {
                Text(
                    text = "Image Quality",
                    modifier = Modifier.padding(16.dp),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            // Backup Quality Setting
            if (isBackupEnabled) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Backup Quality",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Choose quality for automatic backups",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Original Quality Option
                                FilterChip(
                                    selected = backupImageQuality == ImageQuality.ORIGINAL,
                                    onClick = {
                                        backupImageQuality = ImageQuality.ORIGINAL
                                        BackupPreferencesManager.setBackupImageQuality(context, ImageQuality.ORIGINAL)
                                    },
                                    label = {
                                        Column {
                                            Text("Original")
                                            Text(
                                                text = "Full quality, larger files",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                
                                // Compressed Quality Option
                                FilterChip(
                                    selected = backupImageQuality == ImageQuality.COMPRESSED,
                                    onClick = {
                                        backupImageQuality = ImageQuality.COMPRESSED
                                        BackupPreferencesManager.setBackupImageQuality(context, ImageQuality.COMPRESSED)
                                    },
                                    label = {
                                        Column {
                                            Text("Compressed")
                                            Text(
                                                text = "High quality, smaller files",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
            
            // Manual Upload Quality Setting
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Manual Upload Quality",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Default quality for manual photo uploads",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Original Quality Option
                            FilterChip(
                                selected = manualUploadImageQuality == ImageQuality.ORIGINAL,
                                onClick = {
                                    manualUploadImageQuality = ImageQuality.ORIGINAL
                                    BackupPreferencesManager.setManualUploadImageQuality(context, ImageQuality.ORIGINAL)
                                },
                                label = {
                                    Column {
                                        Text("Original")
                                        Text(
                                            text = "Full quality, larger files",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            
                            // Compressed Quality Option
                            FilterChip(
                                selected = manualUploadImageQuality == ImageQuality.COMPRESSED,
                                onClick = {
                                    manualUploadImageQuality = ImageQuality.COMPRESSED
                                    BackupPreferencesManager.setManualUploadImageQuality(context, ImageQuality.COMPRESSED)
                                },
                                label = {
                                    Column {
                                        Text("Compressed")
                                        Text(
                                            text = "High quality, smaller files",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            
            // Folders Section Header
            item {
                Text(
                    text = "Folders to back up",
                    modifier = Modifier.padding(16.dp),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            // Permission denied message
            if (!hasPermission && !isLoading) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Storage Permission Required",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Please grant storage permission to scan photo folders.",
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        Manifest.permission.READ_MEDIA_IMAGES
                                    } else {
                                        Manifest.permission.READ_EXTERNAL_STORAGE
                                    }
                                    permissionLauncher.launch(permission)
                                }
                            ) {
                                Text("Grant Permission")
                            }
                        }
                    }
                }
            }
            
            // Loading State
            if (isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (hasPermission && folders.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No photo folders found",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (hasPermission) {
                // Folder List
                items(folders) { folder ->
                    FolderListItem(
                        folder = folder,
                        isBackupEnabled = isBackupEnabled,
                        onToggle = { enabled ->
                            BackupPreferencesManager.setFolderEnabled(
                                context,
                                folder.path,
                                enabled
                            )
                            // Refresh folder list
                            scope.launch {
                                folders = FolderScanner.scanPhotoFolders(context)
                            }
                        }
                    )
                }
            }
            
            // Info Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "About automatic backup",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "• Photos are backed up automatically when new photos are detected\n" +
                                   "• Backup runs in the background even when app is closed\n" +
                                   "• Only new photos are uploaded (smart detection)\n" +
                                   "• Requires internet connection",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FolderListItem(
    folder: BackupFolder,
    isBackupEnabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (folder.isEnabled) 
                MaterialTheme.colorScheme.secondaryContainer 
            else 
                MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = isBackupEnabled) { 
                    onToggle(!folder.isEnabled) 
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Folder Icon
            Icon(
                imageVector = if (folder.isCamera) Icons.Default.Star else Icons.Default.AccountBox,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = if (folder.isCamera) 
                    MaterialTheme.colorScheme.primary 
                else 
                    MaterialTheme.colorScheme.onSurface
            )
            
            Spacer(modifier = Modifier.width(16.dp))
            
            // Folder Info
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = folder.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (folder.isCamera) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Camera",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
                Text(
                    text = "${folder.photoCount} photos",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Checkbox
            Checkbox(
                checked = folder.isEnabled,
                onCheckedChange = { onToggle(it) },
                enabled = isBackupEnabled
            )
        }
    }
}

fun formatBackupTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    
    return when {
        diff < 60 * 1000 -> "Just now"
        diff < 60 * 60 * 1000 -> "${diff / (60 * 1000)} minutes ago"
        diff < 24 * 60 * 60 * 1000 -> "${diff / (60 * 60 * 1000)} hours ago"
        else -> {
            val sdf = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault())
            sdf.format(Date(timestamp))
        }
    }
}
