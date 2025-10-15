package com.example.gbgallery.Screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import androidx.exifinterface.media.ExifInterface

data class PhotoExifData(
    val dateTaken: String? = null,
    val cameraModel: String? = null,
    val aperture: String? = null,
    val focalLength: String? = null,
    val iso: String? = null,
    val shutterSpeed: String? = null,
    val dimensions: String? = null,
    val fileSize: String? = null,
    val location: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenPhotoViewer(
    navController: NavController,
    photoUrl: String
) {
    android.util.Log.d("FullScreenPhotoViewer", "Loading photo URL: $photoUrl")
    
    var showUI by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }
    var scale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    var exifData by remember { mutableStateOf<PhotoExifData?>(null) }
    var isLoadingExif by remember { mutableStateOf(false) }
    
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Load EXIF data
    LaunchedEffect(photoUrl) {
        android.util.Log.d("FullScreenPhotoViewer", "Starting EXIF load for: $photoUrl")
        isLoadingExif = true
        exifData = loadExifData(photoUrl)
        isLoadingExif = false
        android.util.Log.d("FullScreenPhotoViewer", "EXIF load completed")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Photo with zoom/pan
        var imageLoadError by remember { mutableStateOf<String?>(null) }
        
        AsyncImage(
            model = photoUrl,
            contentDescription = "Full screen photo",
            contentScale = ContentScale.Fit,
            onError = { error ->
                val errorMsg = "Failed to load image: ${error.result.throwable.message}"
                android.util.Log.e("FullScreenPhotoViewer", errorMsg)
                imageLoadError = errorMsg
            },
            onSuccess = {
                android.util.Log.d("FullScreenPhotoViewer", "Image loaded successfully")
                imageLoadError = null
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        
                        if (scale > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                }
                .clickable { showUI = !showUI }
        )
        
        // Show error message if image fails to load
        if (imageLoadError != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Failed to load photo",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = imageLoadError ?: "",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Top bar
        AnimatedVisibility(
            visible = showUI,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopAppBar(
                title = { Text("Photo", color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showInfo = !showInfo }) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = "Info",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.5f)
                )
            )
        }

        // EXIF Info Bottom Sheet
        if (showInfo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Photo Details",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { showInfo = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    if (isLoadingExif) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else if (exifData != null) {
                        ExifInfoSection(exifData!!)
                    } else {
                        Text(
                            text = "No EXIF data available",
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExifInfoSection(exifData: PhotoExifData) {
    Column {
        exifData.dateTaken?.let {
            ExifInfoRow(icon = Icons.Default.DateRange, label = "Date Taken", value = it)
        }
        
        exifData.dimensions?.let {
            ExifInfoRow(icon = Icons.Default.Info, label = "Dimensions", value = it)
        }
        
        exifData.fileSize?.let {
            ExifInfoRow(icon = Icons.Default.Info, label = "File Size", value = it)
        }
        
        exifData.cameraModel?.let {
            ExifInfoRow(icon = Icons.Default.Settings, label = "Camera", value = it)
        }
        
        exifData.focalLength?.let {
            ExifInfoRow(icon = Icons.Default.Settings, label = "Focal Length", value = it)
        }
        
        exifData.aperture?.let {
            ExifInfoRow(icon = Icons.Default.Settings, label = "Aperture", value = it)
        }
        
        exifData.shutterSpeed?.let {
            ExifInfoRow(icon = Icons.Default.Settings, label = "Shutter Speed", value = it)
        }
        
        exifData.iso?.let {
            ExifInfoRow(icon = Icons.Default.Settings, label = "ISO", value = it)
        }
        
        exifData.location?.let {
            ExifInfoRow(icon = Icons.Default.LocationOn, label = "Location", value = it)
        }
    }
}

@Composable
fun ExifInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

suspend fun loadExifData(photoUrl: String): PhotoExifData? = withContext(Dispatchers.IO) {
    try {
        val url = URL(photoUrl)
        val connection = url.openConnection()
        connection.connect()
        
        val inputStream: InputStream = connection.getInputStream()
        val tempBytes = inputStream.readBytes()
        inputStream.close()
        
        // Get file size
        val fileSizeKB = tempBytes.size / 1024
        val fileSize = when {
            fileSizeKB < 1024 -> "$fileSizeKB KB"
            else -> String.format("%.1f MB", fileSizeKB / 1024.0)
        }
        
        // Get image dimensions
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(tempBytes, 0, tempBytes.size, options)
        val dimensions = "${options.outWidth} × ${options.outHeight}"
        
        // Read EXIF data
        val exif = ExifInterface(tempBytes.inputStream())
        
        // Date taken
        val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
        val dateTaken = dateStr?.let {
            try {
                val parser = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.getDefault())
                val formatter = SimpleDateFormat("MMMM d, yyyy 'at' h:mm a", Locale.getDefault())
                parser.parse(it)?.let { date -> formatter.format(date) }
            } catch (e: Exception) {
                dateStr
            }
        }
        
        // Camera model
        val make = exif.getAttribute(ExifInterface.TAG_MAKE)
        val model = exif.getAttribute(ExifInterface.TAG_MODEL)
        val cameraModel = when {
            make != null && model != null -> "$make $model"
            model != null -> model
            make != null -> make
            else -> null
        }
        
        // Aperture
        val apertureValue = exif.getAttributeDouble(ExifInterface.TAG_APERTURE_VALUE, -1.0)
        val aperture = if (apertureValue > 0) {
            String.format("f/%.1f", apertureValue)
        } else null
        
        // Focal length
        val focalLengthValue = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)
        val focalLength = focalLengthValue?.let {
            val parts = it.split("/")
            if (parts.size == 2) {
                val focal = parts[0].toDoubleOrNull()?.div(parts[1].toDoubleOrNull() ?: 1.0)
                focal?.let { "${it.toInt()} mm" }
            } else {
                "$it mm"
            }
        }
        
        // ISO
        val iso = exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { "ISO $it" }
        
        // Shutter speed
        val exposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
        val shutterSpeed = exposureTime?.let {
            val parts = it.split("/")
            if (parts.size == 2) {
                val numerator = parts[0].toDoubleOrNull() ?: 1.0
                val denominator = parts[1].toDoubleOrNull() ?: 1.0
                if (numerator < 1) {
                    "1/${(denominator / numerator).toInt()}s"
                } else {
                    "${numerator}s"
                }
            } else {
                "${it}s"
            }
        }
        
        // Location
        val latLong = FloatArray(2)
        val hasLocation = exif.getLatLong(latLong)
        val location = if (hasLocation) {
            String.format("%.6f, %.6f", latLong[0], latLong[1])
        } else null
        
        PhotoExifData(
            dateTaken = dateTaken,
            cameraModel = cameraModel,
            aperture = aperture,
            focalLength = focalLength,
            iso = iso,
            shutterSpeed = shutterSpeed,
            dimensions = dimensions,
            fileSize = fileSize,
            location = location
        )
    } catch (e: Exception) {
        android.util.Log.e("ExifReader", "Error reading EXIF data", e)
        null
    }
}
