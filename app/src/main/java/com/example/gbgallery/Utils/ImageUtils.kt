package com.example.gbgallery.Utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.gbgallery.Backup.ImageQuality
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object ImageUtils {
    
    // Thumbnail size for grid display
    const val THUMBNAIL_SIZE = 400
    
    // High quality size for full view
    const val HIGH_QUALITY_SIZE = 2048
    
    /**
     * Generate a thumbnail from the original image
     */
    fun generateThumbnail(context: Context, uri: Uri): File? {
        return try {
            val bitmap = decodeSampledBitmap(context, uri, THUMBNAIL_SIZE, THUMBNAIL_SIZE)
            val rotatedBitmap = rotateImageIfRequired(context, bitmap, uri)
            
            val thumbnailFile = File(context.cacheDir, "thumb_${System.currentTimeMillis()}.jpg")
            val outputStream = FileOutputStream(thumbnailFile)
            
            rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
            outputStream.flush()
            outputStream.close()
            
            rotatedBitmap.recycle()
            thumbnailFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * Compress image to high quality for upload
     */
    fun compressImage(context: Context, uri: Uri): File? {
        return try {
            val bitmap = decodeSampledBitmap(context, uri, HIGH_QUALITY_SIZE, HIGH_QUALITY_SIZE)
            val rotatedBitmap = rotateImageIfRequired(context, bitmap, uri)
            
            val compressedFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.jpg")
            val outputStream = FileOutputStream(compressedFile)
            
            rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream)
            outputStream.flush()
            outputStream.close()
            
            rotatedBitmap.recycle()
            compressedFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * Process image based on quality preference
     * @param context Application context
     * @param uri Image URI to process
     * @param quality Quality preference (ORIGINAL or COMPRESSED)
     * @return Processed image file or null if failed
     */
    fun processImageWithQuality(context: Context, uri: Uri, quality: ImageQuality): File? {
        return when (quality) {
            ImageQuality.ORIGINAL -> copyOriginalFile(context, uri)
            ImageQuality.COMPRESSED -> compressImage(context, uri)
        }
    }
    
    /**
     * Copy original file without any processing
     */
    private fun copyOriginalFile(context: Context, uri: Uri): File? {
        return try {
            val originalFile = File(context.cacheDir, "original_${System.currentTimeMillis()}.jpg")
            val inputStream = context.contentResolver.openInputStream(uri)
            val outputStream = FileOutputStream(originalFile)
            
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            
            originalFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * Decode bitmap with sampling to reduce memory usage
     */
    private fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw Exception("Failed to decode bitmap")
    }
    
    /**
     * Calculate sample size to reduce memory usage
     */
    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        val (height, width) = options.run { outHeight to outWidth }
        var inSampleSize = 1
        
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        
        return inSampleSize
    }
    
    /**
     * Rotate image based on EXIF orientation
     */
    private fun rotateImageIfRequired(context: Context, bitmap: Bitmap, uri: Uri): Bitmap {
        val input = context.contentResolver.openInputStream(uri) ?: return bitmap
        
        val exif = ExifInterface(input)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> rotateImage(bitmap, 90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> rotateImage(bitmap, 180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> rotateImage(bitmap, 270f)
            else -> bitmap
        }
    }
    
    /**
     * Rotate bitmap by given degrees
     */
    private fun rotateImage(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
    
    /**
     * Get file size in a readable format
     */
    fun getReadableFileSize(size: Long): String {
        if (size <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
        return String.format("%.1f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
    }
}
