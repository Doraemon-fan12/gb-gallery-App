package com.example.gbgallery.Screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.compose.rememberImagePainter
import java.net.URLEncoder
import com.example.gbgallery.Backup.BackupPreferencesManager
import com.example.gbgallery.Backup.ImageQuality
import com.example.gbgallery.FileUploadLogics.PhotoUploadManager
import com.example.gbgallery.Models.UploadItem
import com.example.gbgallery.Models.UploadState
import com.example.gbgallery.Models.UploadStatus
import com.example.gbgallery.ViewModels.RepoViewModel
import com.example.gbgallery.Widgets.FileSelectBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Process upload queue sequentially to avoid GitHub API rate limits
 */
suspend fun processUploadQueue(
    userId: String,
    context: android.content.Context,
    uploadState: androidx.compose.runtime.MutableState<UploadState>,
    viewModel: RepoViewModel,
    imageQuality: ImageQuality = ImageQuality.COMPRESSED
) {
    while (true) {
        // Find next queued or processing item
        val nextItem = uploadState.value.items.firstOrNull { 
            it.status == UploadStatus.QUEUED 
        }
        
        if (nextItem == null) {
            // No more items to upload
            uploadState.value = uploadState.value.copy(isUploading = false)
            
            // Refresh gallery if any uploads completed
            if (uploadState.value.items.any { it.status == UploadStatus.COMPLETED }) {
                withContext(Dispatchers.Main) {
                    viewModel.forceRefreshPhotos(userId, context)
                }
            }
            break
        }
        
        // Mark as processing
        uploadState.value = uploadState.value.copy(
            items = uploadState.value.items.map { item ->
                if (item.id == nextItem.id) {
                    item.copy(status = UploadStatus.PROCESSING)
                } else item
            }
        )
        
        // Upload the photo
        PhotoUploadManager.uploadPhoto(
            context = context,
            uri = nextItem.uri,
            userId = userId,
            imageQuality = imageQuality,
            onProgress = { message, progress ->
                uploadState.value = uploadState.value.copy(
                    items = uploadState.value.items.map { item ->
                        if (item.id == nextItem.id) {
                            item.copy(
                                status = UploadStatus.UPLOADING,
                                progress = progress,
                                message = message
                            )
                        } else item
                    }
                )
            },
            onSuccess = {
                uploadState.value = uploadState.value.copy(
                    items = uploadState.value.items.map { item ->
                        if (item.id == nextItem.id) {
                            item.copy(
                                status = UploadStatus.COMPLETED,
                                progress = 1.0f
                            )
                        } else item
                    }
                )
            },
            onError = { error ->
                uploadState.value = uploadState.value.copy(
                    items = uploadState.value.items.map { item ->
                        if (item.id == nextItem.id) {
                            item.copy(
                                status = UploadStatus.FAILED,
                                message = error
                            )
                        } else item
                    }
                )
            }
        )
        
        // Small delay between uploads to avoid rate limiting
        kotlinx.coroutines.delay(500)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryImage(
    imageUrl: String,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = "Photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (isSelected) 0.7f else 1f
                }
        )
        
        // Selection overlay
        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isSelected) 
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) 
                        else 
                            Color.Transparent
                    )
            )
            
            // Checkbox in top-right corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(24.dp)
                    .background(
                        if (isSelected) 
                            MaterialTheme.colorScheme.primary 
                        else 
                            Color.White,
                        CircleShape
                    )
                    .border(
                        width = 2.dp,
                        color = if (isSelected) 
                            MaterialTheme.colorScheme.primary 
                        else 
                            Color.Gray,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DateHeader(
    dateText: String,
    isSelectionMode: Boolean = false,
    photosInDate: List<String> = emptyList(),
    selectedPhotos: Set<String> = emptySet(),
    onSelectAll: (List<String>) -> Unit = {},
    onDeselectAll: (List<String>) -> Unit = {}
) {
    val allSelected = photosInDate.isNotEmpty() && photosInDate.all { it in selectedPhotos }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dateText,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        if (isSelectionMode && photosInDate.isNotEmpty()) {
            TextButton(
                onClick = {
                    if (allSelected) {
                        onDeselectAll(photosInDate)
                    } else {
                        onSelectAll(photosInDate)
                    }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (allSelected) "Deselect all" else "Select all",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

data class PhotoItem(
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

fun extractTimestampFromUrl(url: String): Long {
    // Extract timestamp from filename pattern: photo_YYYYMMDD_HHMMSS_1234567890_thumb.jpg
    return try {
        val filename = url.substringAfterLast("/").substringBefore("?")
        android.util.Log.d("PhotoTimestamp", "Parsing filename: $filename")
        
        // Split by underscore and get the timestamp (3rd component)
        val parts = filename.split("_")
        if (parts.size >= 4 && parts[0] == "photo") {
            val timestampStr = parts[3] // The actual timestamp
            val timestamp = timestampStr.toLongOrNull()
            
            if (timestamp != null) {
                android.util.Log.d("PhotoTimestamp", "File: $filename, Timestamp: $timestamp, Date: ${Date(timestamp)}")
                return timestamp
            }
        }
        
        android.util.Log.w("PhotoTimestamp", "Could not parse timestamp from $filename, using current time")
        System.currentTimeMillis()
    } catch (e: Exception) {
        android.util.Log.e("PhotoTimestamp", "Error parsing timestamp from: $url", e)
        System.currentTimeMillis()
    }
}

/**
 * Convert thumbnail URL to full photo URL
 * Example: .../photos/thumbs/photo_123_thumb.jpg -> .../photos/photo_123.jpg
 */
fun getFullPhotoUrl(thumbnailUrl: String): String {
    return thumbnailUrl
        .replace("/thumbs/", "/")  // Remove /thumbs/ from path
        .replace("_thumb", "")      // Remove _thumb from filename
}

fun groupPhotosByDate(photos: List<String>): Map<String, List<String>> {
    // Date format for display
    val dateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
    
    android.util.Log.d("groupPhotosByDate", "Processing ${photos.size} photos")
    if (photos.isNotEmpty()) {
        android.util.Log.d("groupPhotosByDate", "First photo URL: ${photos.first()}")
    }
    
    // Extract timestamps and create pairs
    val photosWithTimestamps = photos.map { url ->
        val timestamp = extractTimestampFromUrl(url)
        url to timestamp
    }
    
    // Sort by timestamp descending (newest first)
    val sortedPhotos = photosWithTimestamps.sortedByDescending { it.second }
    
    // Group by date string - directly format without modifying the timestamp
    val grouped = sortedPhotos.groupBy { (url, timestamp) ->
        // Simply format the timestamp as-is
        val dateStr = dateFormat.format(Date(timestamp))
        android.util.Log.d("groupPhotosByDate", "URL: ${url.substringAfterLast("/")}, timestamp: $timestamp, date: $dateStr")
        dateStr
    }.mapValues { entry ->
        // Return just the URLs
        entry.value.map { it.first }
    }.toSortedMap { date1, date2 ->
        // Sort date headers by parsing back to timestamp (newest first)
        try {
            val d1 = dateFormat.parse(date1)?.time ?: 0L
            val d2 = dateFormat.parse(date2)?.time ?: 0L
            d2.compareTo(d1) // Descending
        } catch (e: Exception) {
            date2.compareTo(date1)
        }
    }
    
    android.util.Log.d("groupPhotosByDate", "Result: ${grouped.keys.joinToString(", ")}")
    return grouped
}

//@Preview(showBackground = true)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    modifier: Modifier = Modifier,
    viewModel: RepoViewModel,
    navController: NavHostController,
    sharedUploadState: MutableState<UploadState>
) {
    val showDialog = remember { mutableStateOf(false) }
    val context = LocalContext.current
    val auth = Firebase.auth
    val currentUser = auth.currentUser
    
    // Use shared upload state
    val uploadState = sharedUploadState

    // Use a MutableState for the images list
    val images = remember { mutableStateListOf<String>() }
    
    // Selection mode state
    val isSelectionMode = remember { mutableStateOf(false) }
    val selectedPhotos = remember { mutableStateOf<Set<String>>(emptySet()) }
    
    // Deletion state
    val showDeleteDialog = remember { mutableStateOf(false) }
    val isDeleting = remember { mutableStateOf(false) }
    val deleteProgress = remember { mutableStateOf(0 to 0) } // current to total
    val scope = rememberCoroutineScope()
    
    // Quality selection state
    val showQualityDialog = remember { mutableStateOf(false) }
    val pendingUris = remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    val selectedQuality = remember { mutableStateOf(ImageQuality.COMPRESSED) }
    val rememberQuality = remember { mutableStateOf(false) }
    
    // Load manual upload quality preference
    LaunchedEffect(Unit) {
        val prefs = BackupPreferencesManager.getPreferences(context)
        selectedQuality.value = prefs.manualUploadImageQuality
    }


    // Fetch photos with smart caching on first launch
    LaunchedEffect(currentUser?.uid) {
        currentUser?.uid?.let { userId ->
            viewModel.fetchUserPhotos(userId, context)
        }
    }

    val repoFiles = viewModel.repoFiles.observeAsState(emptyList())

    Scaffold(
        topBar = {
            if (isSelectionMode.value) {
                // Selection mode top bar
                TopAppBar(
                    title = { 
                        Text(
                            "${selectedPhotos.value.size} selected",
                            fontWeight = FontWeight.Bold
                        ) 
                    },
                    navigationIcon = {
                        IconButton(onClick = { 
                            isSelectionMode.value = false
                            selectedPhotos.value = emptySet()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showDeleteDialog.value = true },
                            enabled = selectedPhotos.value.isNotEmpty()
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = if (selectedPhotos.value.isNotEmpty()) 
                                    MaterialTheme.colorScheme.error 
                                else 
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            } else {
                // Normal top bar
                TopAppBar(
                    title = { 
                        Text(
                            "Photos",
                            fontWeight = FontWeight.Bold
                        ) 
                    },
                    actions = {
                    // Profile Icon with Upload Progress Indicator
                    Box(
                        modifier = Modifier.padding(end = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Track if upload just completed
                        val uploadJustCompleted = remember { mutableStateOf(false) }
                        
                        // Update completion state
                        LaunchedEffect(uploadState.value.isUploading, uploadState.value.completedItems, uploadState.value.totalItems) {
                            if (!uploadState.value.isUploading && 
                                uploadState.value.items.isNotEmpty() &&
                                uploadState.value.completedItems == uploadState.value.totalItems) {
                                uploadJustCompleted.value = true
                                // Auto-clear after animation
                                delay(3500) // 1.5s delay + 2s animation
                                uploadState.value = uploadState.value.copy(items = emptyList())
                                uploadJustCompleted.value = false
                            }
                        }
                        
                        // Circular progress indicator
                        if (uploadState.value.isUploading) {
                            CircularProgressIndicator(
                                progress = { uploadState.value.overallProgress },
                                modifier = Modifier.size(48.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        } else if (uploadJustCompleted.value) {
                            // Green checkmark border after completion
                            val alpha by animateFloatAsState(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = 2000,
                                    delayMillis = 1500,
                                    easing = FastOutSlowInEasing
                                ),
                                label = "green_border_fade"
                            )
                            
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .border(
                                        width = 3.dp,
                                        color = Color(0xFF34A853).copy(alpha = 1f - alpha),
                                        shape = CircleShape
                                    )
                            )
                        }
                        
                        // Profile picture
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { 
                                    if (uploadState.value.isUploading || uploadState.value.items.isNotEmpty()) {
                                        navController.navigate("upload_details")
                                    } else {
                                        navController.navigate("profile_screen")
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentUser?.photoUrl != null) {
                                AsyncImage(
                                    model = currentUser.photoUrl,
                                    contentDescription = "Profile",
                                    modifier = Modifier.size(40.dp).clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = currentUser?.displayName?.firstOrNull()?.uppercase()
                                            ?: currentUser?.email?.firstOrNull()?.uppercase()
                                            ?: "U",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            
                            // Green checkmark badge when upload completes
                            if (uploadJustCompleted.value) {
                                val badgeAlpha by animateFloatAsState(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = 2000,
                                        delayMillis = 1500,
                                        easing = FastOutSlowInEasing
                                    ),
                                    label = "checkmark_fade"
                                )
                                
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .align(Alignment.BottomEnd)
                                        .background(Color.White, CircleShape)
                                        .padding(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(Color(0xFF34A853), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Upload Complete",
                                            tint = Color.White.copy(alpha = 1f - badgeAlpha),
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
            }
        },
        floatingActionButton = {
            if (!isSelectionMode.value) {
                FloatingActionButton(
                    onClick = {
                        showDialog.value = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add",
                        tint = Color.White
                    )
                }
            }
        }
    ) { innerPadding ->
        // Smooth adaptive cell size with pinch-to-zoom
        var targetMinSize by remember { mutableStateOf(110f) } // dp
        val animatedMinSize by animateDpAsState(
            targetValue = targetMinSize.dp,
            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
            label = "cell_size_anim"
        )
        var isZooming by remember { mutableStateOf(false) }
        val zoomScope = rememberCoroutineScope()

        // Haptic feedback when logical column count changes
        val config = LocalConfiguration.current
        val haptic = LocalHapticFeedback.current
        var lastHapticColumns by remember { mutableStateOf(((config.screenWidthDp.toFloat()) / targetMinSize).toInt().coerceAtLeast(1)) }
        LaunchedEffect(targetMinSize, config.screenWidthDp) {
            val cols = ((config.screenWidthDp.toFloat()) / targetMinSize).coerceIn(1f, 6f).toInt()
            if (cols != lastHapticColumns) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastHapticColumns = cols
            }
        }
        val contentAlpha by animateFloatAsState(
            targetValue = if (isZooming) 0.92f else 1f,
            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
            label = "grid_fade"
        )

        // Observe if we're showing cached data
        val isShowingCachedData = viewModel.isShowingCachedData.observeAsState(false).value
        
        // Cross-fade animation for data refresh
        val contentAlphaForRefresh by animateFloatAsState(
            targetValue = if (isShowingCachedData) 0.85f else 1f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            label = "refresh_fade"
        )
        
        // Convert files to URLs - stable reference
        val photoUrls = remember(repoFiles.value) {
            val urls = repoFiles.value.mapNotNull { it.download_url }
            android.util.Log.d("GalleryScreen", "repoFiles count: ${repoFiles.value.size}, photoUrls count: ${urls.size}")
            urls
        }
        
        // Group photos by date - stable reference
        val groupedPhotos = remember(photoUrls) {
            val grouped = groupPhotosByDate(photoUrls)
            android.util.Log.d("GalleryScreen", "groupedPhotos: ${grouped.size} dates, total photos: ${grouped.values.sumOf { it.size }}")
            grouped
        }
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (abs(zoom - 1f) > 0.01f) {
                            isZooming = true
                            val proposed = (targetMinSize * zoom).coerceIn(72f, 220f)
                            // Low-pass filter for smoothness
                            targetMinSize = (targetMinSize * 0.8f) + (proposed * 0.2f)
                            // stop zoom mode shortly after gesture settles
                            zoomScope.launch {
                                kotlinx.coroutines.delay(120)
                                isZooming = false
                            }
                        }
                    }
                }
        ) {
            if (groupedPhotos.isEmpty()) {
                // Show empty state
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No photos yet",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = animatedMinSize),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(alpha = contentAlpha * contentAlphaForRefresh),
                    userScrollEnabled = !isZooming,
                    contentPadding = PaddingValues(1.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    groupedPhotos.forEach { (date, photos) ->
                        // Date header spans full width
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            DateHeader(
                                dateText = date,
                                isSelectionMode = isSelectionMode.value,
                                photosInDate = photos,
                                selectedPhotos = selectedPhotos.value,
                                onSelectAll = { photosToSelect ->
                                    val current = selectedPhotos.value.toMutableSet()
                                    current.addAll(photosToSelect)
                                    selectedPhotos.value = current
                                },
                                onDeselectAll = { photosToDeselect ->
                                    val current = selectedPhotos.value.toMutableSet()
                                    current.removeAll(photosToDeselect.toSet())
                                    selectedPhotos.value = current
                                }
                            )
                        }
                        // Photos for this date
                        items(photos.size) { index ->
                            val thumbnailUrl = photos[index]
                            GalleryImage(
                                imageUrl = thumbnailUrl,
                                isSelected = selectedPhotos.value.contains(thumbnailUrl),
                                isSelectionMode = isSelectionMode.value,
                                onClick = {
                                    if (isSelectionMode.value) {
                                        // Toggle selection
                                        val current = selectedPhotos.value.toMutableSet()
                                        if (current.contains(thumbnailUrl)) {
                                            current.remove(thumbnailUrl)
                                        } else {
                                            current.add(thumbnailUrl)
                                        }
                                        selectedPhotos.value = current
                                    } else {
                                        // Get full photo URL from GitHub API (with valid token)
                                        currentUser?.uid?.let { userId ->
                                            scope.launch {
                                                android.util.Log.d("HomeScreen", "Thumbnail URL: $thumbnailUrl")
                                                
                                                // Extract filename from URL
                                                val filename = thumbnailUrl.substringAfterLast("/").substringBefore("?")
                                                android.util.Log.d("HomeScreen", "Thumbnail filename: $filename")
                                                
                                                // Get full photo URL with valid token
                                                val fullPhotoUrl = viewModel.getFullPhotoUrl(userId, filename, context)
                                                
                                                if (fullPhotoUrl != null) {
                                                    android.util.Log.d("HomeScreen", "Full photo URL: $fullPhotoUrl")
                                                    val encodedUrl = URLEncoder.encode(fullPhotoUrl, "UTF-8")
                                                    navController.navigate("photo_viewer/$encodedUrl")
                                                } else {
                                                    // Fallback to thumbnail if full photo not found
                                                    android.util.Log.w("HomeScreen", "Using thumbnail as fallback")
                                                    val encodedUrl = URLEncoder.encode(thumbnailUrl, "UTF-8")
                                                    navController.navigate("photo_viewer/$encodedUrl")
                                                }
                                            }
                                        }
                                    }
                                },
                                onLongClick = {
                                    // Enter selection mode and select this photo
                                    if (!isSelectionMode.value) {
                                        isSelectionMode.value = true
                                        selectedPhotos.value = setOf(thumbnailUrl)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showDialog.value) {
            FileSelectBottomSheet(showBottomSheet = showDialog) { uri ->
                // Store the URI and show quality selection dialog
                pendingUris.value = listOf(uri)
                showQualityDialog.value = true
            }
        }
        
        // Quality selection dialog
        if (showQualityDialog.value) {
            AlertDialog(
                onDismissRequest = { showQualityDialog.value = false },
                title = { Text("Upload Quality") },
                text = {
                    Column {
                        Text(
                            text = "Choose image quality for upload",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Quality options
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedQuality.value == ImageQuality.ORIGINAL,
                                onClick = { selectedQuality.value = ImageQuality.ORIGINAL },
                                label = {
                                    Column {
                                        Text("Original")
                                        Text(
                                            text = "Full quality",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            
                            FilterChip(
                                selected = selectedQuality.value == ImageQuality.COMPRESSED,
                                onClick = { selectedQuality.value = ImageQuality.COMPRESSED },
                                label = {
                                    Column {
                                        Text("Compressed")
                                        Text(
                                            text = "High quality",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Remember preference checkbox
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { rememberQuality.value = !rememberQuality.value },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = rememberQuality.value,
                                onCheckedChange = { rememberQuality.value = it }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Remember my choice",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            // Save preference if requested
                            if (rememberQuality.value) {
                                BackupPreferencesManager.setManualUploadImageQuality(
                                    context,
                                    selectedQuality.value
                                )
                            }
                            
                            // Start upload with selected quality
                            currentUser?.uid?.let { userId ->
                                pendingUris.value.forEach { uri ->
                                    val uploadId = UUID.randomUUID().toString()
                                    val fileName = "photo_${System.currentTimeMillis()}.jpg"
                                    
                                    val newItem = UploadItem(
                                        id = uploadId,
                                        uri = uri,
                                        fileName = fileName,
                                        status = UploadStatus.QUEUED
                                    )
                                    
                                    val wasUploading = uploadState.value.isUploading
                                    uploadState.value = uploadState.value.copy(
                                        items = uploadState.value.items + newItem,
                                        isUploading = true
                                    )
                                    
                                    if (!wasUploading) {
                                        GlobalScope.launch(Dispatchers.IO) {
                                            processUploadQueue(
                                                userId,
                                                context,
                                                uploadState,
                                                viewModel,
                                                selectedQuality.value
                                            )
                                        }
                                    }
                                }
                            }
                            
                            showQualityDialog.value = false
                            pendingUris.value = emptyList()
                        }
                    ) {
                        Text("Upload")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { 
                        showQualityDialog.value = false 
                        pendingUris.value = emptyList()
                    }) {
                        Text("Cancel")
                    }
                }
            )
        }
        
        // Delete confirmation dialog
        if (showDeleteDialog.value) {
            AlertDialog(
                onDismissRequest = { 
                    if (!isDeleting.value) {
                        showDeleteDialog.value = false
                    }
                },
                title = { 
                    Text(
                        if (isDeleting.value) "Deleting photos" else "Delete photos?"
                    ) 
                },
                text = {
                    Column {
                        if (isDeleting.value) {
                            // Show progress
                            val (current, total) = deleteProgress.value
                            Text(
                                "Deleting $current of $total photos...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            LinearProgressIndicator(
                                progress = { if (total > 0) current.toFloat() / total else 0f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                "Are you sure you want to delete ${selectedPhotos.value.size} photo(s)? This action cannot be undone.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                },
                confirmButton = {
                    if (!isDeleting.value) {
                        TextButton(
                            onClick = {
                                isDeleting.value = true
                                val photosToDelete = selectedPhotos.value.toList()
                                
                                scope.launch {
                                    currentUser?.uid?.let { userId ->
                                        val (successCount, totalCount) = viewModel.deletePhotos(
                                            userId = userId,
                                            photoUrls = photosToDelete,
                                            context = context,
                                            onProgress = { current, total ->
                                                deleteProgress.value = current to total
                                            }
                                        )
                                        
                                        android.util.Log.d("GalleryScreen", "Deleted $successCount of $totalCount photos")
                                        
                                        // Refresh gallery
                                        viewModel.forceRefreshPhotos(userId, context)
                                        
                                        // Reset state
                                        isDeleting.value = false
                                        showDeleteDialog.value = false
                                        isSelectionMode.value = false
                                        selectedPhotos.value = emptySet()
                                        deleteProgress.value = 0 to 0
                                    }
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Delete")
                        }
                    }
                },
                dismissButton = {
                    if (!isDeleting.value) {
                        TextButton(
                            onClick = { 
                                showDeleteDialog.value = false
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            )
        }
    }
}
