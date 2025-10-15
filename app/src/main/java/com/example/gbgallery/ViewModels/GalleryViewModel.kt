package com.example.gbgallery.ViewModels

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gbgallery.DataClasses.Media
import com.example.gbgallery.FileUploadLogics.AuthInterceptor
import com.example.gbgallery.FileUploadLogics.DeleteFileRequest
import com.example.gbgallery.FileUploadLogics.GitHubApi
import com.example.gbgallery.FileUploadLogics.RepoFile
import com.example.gbgallery.Utils.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class RepoViewModel(
) : ViewModel() {
    private val _repoFiles = MutableLiveData<List<RepoFile>>()
    val repoFiles: LiveData<List<RepoFile>> get() = _repoFiles

    // Create a function to add files to the list
    fun addFilesToRepo(file: RepoFile) {
        val currentList = _repoFiles.value ?: emptyList()
        _repoFiles.value = currentList + file
    }
    
    /**
     * Get repository owner from secure storage (can be customized by user)
     */
    private fun getOwner(context: Context): String {
        return SecureStorage.getGitHubUsername(context)
    }
    
    /**
     * Get repository name from secure storage (can be customized by user)
     */
    private fun getRepo(context: Context): String {
        return SecureStorage.getGitHubRepo(context)
    }
    
    /**
     * Get GitHub token from secure storage
     */
    private fun getToken(context: Context): String? {
        return SecureStorage.getGitHubToken(context)
    }
    
    /**
     * Create retrofit instance with secure token (for authenticated access)
     */
    private fun createAuthenticatedRetrofit(context: Context): Retrofit? {
        val token = getToken(context)
        if (token == null) {
            android.util.Log.w("GalleryViewModel", "No GitHub token available for authenticated access")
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
     * Create retrofit instance without authentication (for public repo access only)
     */
    private fun createPublicRetrofit(): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
    
    /**
     * Get API instance with authentication
     * For private repos, authentication is REQUIRED
     * Returns null if no token is available
     */
    private fun getApi(context: Context): GitHubApi? {
        val authenticatedRetrofit = createAuthenticatedRetrofit(context)
        if (authenticatedRetrofit != null) {
            android.util.Log.d("GalleryViewModel", "Using authenticated API access for private repo")
            return authenticatedRetrofit.create(GitHubApi::class.java)
        }
        
        android.util.Log.e("GalleryViewModel", "No GitHub token available. Cannot access private repository.")
        return null
    }

    // Flag to track if a fetch is already in progress
    private var isFetchingPhotos = false
    
    // Flag to track if we're showing cached data
    private val _isShowingCachedData = MutableLiveData<Boolean>(false)
    val isShowingCachedData: LiveData<Boolean> = _isShowingCachedData
    
    /**
     * Fetch photos for a specific user - uses cache first, then updates from network
     * This prevents UI flickering by showing cached data immediately
     */
    fun fetchUserPhotos(userId: String, context: Context) {
        viewModelScope.launch {
            // Check if we're already fetching
            if (isFetchingPhotos) {
                android.util.Log.d("GalleryViewModel", "Fetch already in progress, skipping")
                return@launch
            }
            
            isFetchingPhotos = true
            
            try {
                // First try to load from cache
                val cachedPhotos = com.example.gbgallery.Cache.PhotoCacheManager.getCachedPhotos(context, userId)
                
                if (cachedPhotos != null && cachedPhotos.isNotEmpty()) {
                    // Show cached data immediately to prevent flickering
                    _repoFiles.value = cachedPhotos
                    _isShowingCachedData.value = true
                    android.util.Log.d("GalleryViewModel", "Showing ${cachedPhotos.size} photos from cache")
                }
                
                // Then fetch fresh data from network
                val api = getApi(context)
                if (api == null) {
                    android.util.Log.e("GalleryViewModel", "Cannot fetch photos: No authentication token available")
                    if (_repoFiles.value == null) {
                        _repoFiles.value = emptyList()
                    }
                    isFetchingPhotos = false
                    return@launch
                }
                
                val owner = getOwner(context)
                val repo = getRepo(context)
                
                android.util.Log.d("GalleryViewModel", "Fetching fresh photos from $owner/$repo for user $userId...")
                
                // Fetch from network - try thumbnails first
                val thumbPath = "users/$userId/photos/thumbs"
                val response = try {
                    api.getRepoContents(owner, repo, thumbPath)
                } catch (e: Exception) {
                    // If thumbs folder doesn't exist, fall back to main photos
                    android.util.Log.w("GalleryViewModel", "No thumbnails found, fetching main photos")
                    api.getRepoContents(owner, repo, "users/$userId/photos")
                }
                
                val filteredPhotos = response.filter {
                    it.type == "file" &&
                            (it.name.endsWith(".jpg") || it.name.endsWith(".png") || it.name.endsWith(".jpeg"))
                }.sortedByDescending { it.name } // Show newest first
                
                // Cache the fresh data
                com.example.gbgallery.Cache.PhotoCacheManager.cachePhotos(context, userId, filteredPhotos)
                
                // Update LiveData with fresh URLs
                _repoFiles.value = filteredPhotos
                _isShowingCachedData.value = false
                
                android.util.Log.d("GalleryViewModel", "Updated with ${filteredPhotos.size} fresh photos from network")
                
            } catch (e: Exception) {
                android.util.Log.e("GalleryViewModel", "Error fetching photos: ${e.message}")
                if (_repoFiles.value == null) {
                    _repoFiles.value = emptyList()
                }
            } finally {
                isFetchingPhotos = false
            }
        }
    }
    
    /**
     * Force refresh from network (bypasses cache)
     */
    fun forceRefreshPhotos(userId: String, context: Context) {
        viewModelScope.launch {
            try {
                // Skip cache and fetch directly from network
                val api = getApi(context)
                if (api == null) {
                    android.util.Log.e("GalleryViewModel", "Cannot fetch photos: No authentication token available")
                    return@launch
                }
                
                val owner = getOwner(context)
                val repo = getRepo(context)
                
                android.util.Log.d("GalleryViewModel", "Force refreshing photos from $owner/$repo for user $userId...")
                
                // Fetch from network - try thumbnails first
                val thumbPath = "users/$userId/photos/thumbs"
                val response = try {
                    api.getRepoContents(owner, repo, thumbPath)
                } catch (e: Exception) {
                    // If thumbs folder doesn't exist, fall back to main photos
                    android.util.Log.w("GalleryViewModel", "No thumbnails found, fetching main photos")
                    api.getRepoContents(owner, repo, "users/$userId/photos")
                }
                
                val filteredPhotos = response.filter {
                    it.type == "file" &&
                            (it.name.endsWith(".jpg") || it.name.endsWith(".png") || it.name.endsWith(".jpeg"))
                }.sortedByDescending { it.name } // Show newest first
                
                // Cache the fresh data
                com.example.gbgallery.Cache.PhotoCacheManager.cachePhotos(context, userId, filteredPhotos)
                
                // Update LiveData with fresh URLs
                _repoFiles.value = filteredPhotos
                _isShowingCachedData.value = false
                
                android.util.Log.d("GalleryViewModel", "Force refreshed ${filteredPhotos.size} photos from network")
                
            } catch (e: Exception) {
                android.util.Log.e("GalleryViewModel", "Error force refreshing photos: ${e.message}")
            }
        }
    }
    
    /**
     * Get full photo URL for a thumbnail - always fetch fresh from GitHub API
     * Converts: photo_123_thumb.jpg -> photo_123.jpg
     * No caching to avoid expired URLs
     */
    suspend fun getFullPhotoUrl(userId: String, thumbnailFilename: String, context: Context): String? {
        return try {
            val api = getApi(context)
            if (api == null) {
                android.util.Log.e("GalleryViewModel", "Cannot get full photo: No authentication token available")
                return null
            }
            
            val owner = getOwner(context)
            val repo = getRepo(context)
            
            // Extract the base filename without _thumb
            val fullFilename = thumbnailFilename.replace("_thumb", "")
            
            android.util.Log.d("GalleryViewModel", "Fetching fresh full photo URL for: $fullFilename from $owner/$repo")
            val fullPhotosPath = "users/$userId/photos"
            val response = api.getRepoContents(owner, repo, fullPhotosPath)
            
            // Find the specific file
            val fullPhotoFile = response.firstOrNull { file ->
                file.type == "file" && file.name == fullFilename
            }
            
            val fullUrl = fullPhotoFile?.download_url
            
            if (fullUrl != null) {
                android.util.Log.d("GalleryViewModel", "Found fresh full photo URL for: $fullFilename")
                fullUrl
            } else {
                android.util.Log.w("GalleryViewModel", "Full photo not found for: $fullFilename")
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error getting full photo URL: ${e.message}")
            null
        }
    }
    
    /**
     * Delete multiple photos from GitHub
     * Returns pair of (successCount, totalCount)
     */
    suspend fun deletePhotos(
        userId: String,
        photoUrls: List<String>,
        context: Context,
        onProgress: (current: Int, total: Int) -> Unit
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val api = getApi(context)
        if (api == null) {
            android.util.Log.e("GalleryViewModel", "Cannot delete photos: No authentication token available")
            return@withContext Pair(0, photoUrls.size)
        }
        
        val owner = getOwner(context)
        val repo = getRepo(context)
        
        var successCount = 0
        val totalCount = photoUrls.size
        
        photoUrls.forEachIndexed { index, photoUrl ->
            try {
                // Extract filename from URL
                val filename = photoUrl.substringAfterLast("/").substringBefore("?")
                android.util.Log.d("GalleryViewModel", "Deleting photo: $filename from $owner/$repo (${index + 1}/$totalCount)")
                
                // Determine if it's a thumbnail or full photo
                val isThumb = filename.contains("_thumb")
                val basePath = if (isThumb) {
                    "users/$userId/photos/thumbs/$filename"
                } else {
                    "users/$userId/photos/$filename"
                }
                
                // Get file SHA first (required for deletion)
                val filePath = basePath
                // List the parent directory and find the file to obtain its SHA
                val dirPath = if (isThumb) {
                    "users/$userId/photos/thumbs"
                } else {
                    "users/$userId/photos"
                }
                val contents = api.getRepoContents(owner, repo, dirPath)
                val file = contents.firstOrNull { it.type == "file" && it.name == filename }
                
                if (file != null) {
                    // Delete the file using correct SHA hash
                    val deleteRequest = DeleteFileRequest(
                        message = "Delete photo: $filename",
                        sha = file.sha  // Use SHA hash, not path
                    )
                    
                    // For thumbnails, also delete the corresponding full photo
                    if (isThumb) {
                        val fullFilename = filename.replace("_thumb", "")
                        val fullPath = "users/$userId/photos/$fullFilename"
                        
                        try {
                            val fullContents = api.getRepoContents(owner, repo, "users/$userId/photos")
                            val fullFile = fullContents.firstOrNull { it.type == "file" && it.name == fullFilename }
                            if (fullFile != null) {
                                api.deleteFile(
                                    owner, repo, fullPath,
                                    DeleteFileRequest("Delete photo: $fullFilename", fullFile.sha)  // Use SHA hash
                                )
                                android.util.Log.d("GalleryViewModel", "Deleted full photo: $fullFilename")
                            }
                        } catch (e: Exception) {
                            android.util.Log.w("GalleryViewModel", "Could not delete full photo: $fullFilename - ${e.message}")
                        }
                    }
                    
                    // Delete the thumbnail/photo
                    api.deleteFile(owner, repo, filePath, deleteRequest)
                    successCount++
                    android.util.Log.d("GalleryViewModel", "Successfully deleted: $filename")
                } else {
                    android.util.Log.w("GalleryViewModel", "File not found: $filename")
                }
            } catch (e: Exception) {
                android.util.Log.e("GalleryViewModel", "Error deleting photo: ${e.message}")
            }
            
            // Report progress
            withContext(Dispatchers.Main) {
                onProgress(index + 1, totalCount)
            }
        }
        
        Pair(successCount, totalCount)
    }
}
