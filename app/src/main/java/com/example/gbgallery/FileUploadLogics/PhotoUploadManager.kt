package com.example.gbgallery.FileUploadLogics

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.gbgallery.Backup.ImageQuality
import com.example.gbgallery.Utils.ImageUtils
import com.example.gbgallery.Utils.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

object PhotoUploadManager {
    
    private const val OWNER = "Doraemon-fan12"
    private const val REPO = "gb-gallery"
    
    /**
     * Get GitHub token from secure storage
     */
    private fun getToken(context: Context): String? {
        return SecureStorage.getGitHubToken(context)
    }
    
    /**
     * Create retrofit instance with secure token
     */
    private fun createRetrofit(context: Context): Retrofit? {
        val token = getToken(context)
        if (token == null) {
            Log.e("PhotoUploadManager", "No GitHub token available")
            return null
        }
        
        return Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(
                OkHttpClient.Builder()
                    .addInterceptor(AuthInterceptor(token))
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
    
    
    /**
     * Upload photo with thumbnail for a specific user
     */
    suspend fun uploadPhoto(
        context: Context,
        uri: Uri,
        userId: String,
        imageQuality: ImageQuality = ImageQuality.COMPRESSED,
        onProgress: (String, Float) -> Unit = { _, _ -> },
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        // Check if token is available
        if (!SecureStorage.hasGitHubToken(context)) {
            onError("GitHub token not configured. Please set your token in settings.")
            return@withContext
        }
        
        try {
            val timestamp = System.currentTimeMillis()
            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
            val dateString = dateFormat.format(Date(timestamp))
            val fileName = "photo_${dateString}_$timestamp"
            
            onProgress("Generating thumbnail...", 0.1f)
            
            // Generate thumbnail
            val thumbnailFile = ImageUtils.generateThumbnail(context, uri)
            if (thumbnailFile == null) {
                onError("Failed to generate thumbnail")
                return@withContext
            }
            
            val processingMessage = if (imageQuality == ImageQuality.ORIGINAL) {
                "Preparing original image..."
            } else {
                "Compressing image..."
            }
            onProgress(processingMessage, 0.3f)
            
            // Process main image based on quality preference
            val processedFile = ImageUtils.processImageWithQuality(context, uri, imageQuality)
            if (processedFile == null) {
                thumbnailFile.delete()
                onError("Failed to process image")
                return@withContext
            }
            
            onProgress("Uploading thumbnail...", 0.5f)
            
            // Upload thumbnail first
            val thumbPath = "users/$userId/photos/thumbs/${fileName}_thumb.jpg"
            val thumbSuccess = uploadFile(context, thumbPath, thumbnailFile)
            
            if (!thumbSuccess) {
                thumbnailFile.delete()
                processedFile.delete()
                onError("Failed to upload thumbnail")
                return@withContext
            }
            
            onProgress("Uploading photo...", 0.75f)
            
            // Upload main photo
            val photoPath = "users/$userId/photos/${fileName}.jpg"
            val photoSuccess = uploadFile(context, photoPath, processedFile)
            
            // Clean up temp files
            thumbnailFile.delete()
            processedFile.delete()
            
            if (photoSuccess) {
                onProgress("Upload complete!", 1.0f)
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } else {
                onError("Failed to upload photo")
            }
            
        } catch (e: Exception) {
            Log.e("PhotoUploadManager", "Upload error", e)
            onError("Upload failed: ${e.message}")
        }
    }
    
    /**
     * Upload a file to GitHub
     */
    private suspend fun uploadFile(context: Context, path: String, file: File): Boolean = suspendCoroutine { continuation ->
        try {
            val retrofit = createRetrofit(context)
            if (retrofit == null) {
                continuation.resume(false)
                return@suspendCoroutine
            }
            
            val api = retrofit.create(GitHubApi::class.java)
            val encodedContent = encodeFileToBase64(file)
            
            // Check if file exists
            api.getFileMetadata(OWNER, REPO, path).enqueue(object : retrofit2.Callback<GitHubFileMetadata> {
                override fun onResponse(
                    call: retrofit2.Call<GitHubFileMetadata>,
                    response: retrofit2.Response<GitHubFileMetadata>
                ) {
                    val sha = if (response.isSuccessful) response.body()?.sha else null
                    
                    // Prepare file data
                    val fileData = GitHubFile(
                        message = "Upload photo",
                        content = encodedContent,
                        sha = sha
                    )
                    
                    // Upload the file
                    api.uploadFile(OWNER, REPO, path, fileData)
                        .enqueue(object : retrofit2.Callback<GitHubFileResponse> {
                            override fun onResponse(
                                call: retrofit2.Call<GitHubFileResponse>,
                                response: retrofit2.Response<GitHubFileResponse>
                            ) {
                                continuation.resume(response.isSuccessful)
                            }
                            
                            override fun onFailure(call: retrofit2.Call<GitHubFileResponse>, t: Throwable) {
                                Log.e("PhotoUploadManager", "Upload failed", t)
                                continuation.resume(false)
                            }
                        })
                }
                
                override fun onFailure(call: retrofit2.Call<GitHubFileMetadata>, t: Throwable) {
                    Log.e("PhotoUploadManager", "Metadata fetch failed", t)
                    continuation.resume(false)
                }
            })
        } catch (e: Exception) {
            Log.e("PhotoUploadManager", "Upload error", e)
            continuation.resume(false)
        }
    }
}
