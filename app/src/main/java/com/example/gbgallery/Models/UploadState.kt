package com.example.gbgallery.Models

import android.net.Uri

data class UploadItem(
    val id: String,
    val uri: Uri,
    val fileName: String,
    val status: UploadStatus,
    val progress: Float = 0f,
    val message: String = ""
)

enum class UploadStatus {
    QUEUED,
    PROCESSING,
    UPLOADING,
    COMPLETED,
    FAILED
}

data class UploadState(
    val items: List<UploadItem> = emptyList(),
    val isUploading: Boolean = false
) {
    val totalItems: Int get() = items.size
    val completedItems: Int get() = items.count { it.status == UploadStatus.COMPLETED }
    val failedItems: Int get() = items.count { it.status == UploadStatus.FAILED }
    val activeItems: Int get() = items.count { 
        it.status == UploadStatus.PROCESSING || it.status == UploadStatus.UPLOADING 
    }
    val overallProgress: Float get() {
        if (items.isEmpty()) return 0f
        return items.sumOf { it.progress.toDouble() }.toFloat() / items.size
    }
}
