package com.example.gbgallery.Backup

import androidx.compose.runtime.MutableState
import com.example.gbgallery.Models.UploadState

/**
 * Singleton to manage shared upload state for backup integration
 */
object UploadStateManager {
    private var _uploadState: MutableState<UploadState>? = null
    
    fun setUploadState(state: MutableState<UploadState>) {
        _uploadState = state
    }
    
    fun getUploadState(): MutableState<UploadState>? = _uploadState
    
    fun hasUploadState(): Boolean = _uploadState != null
}
