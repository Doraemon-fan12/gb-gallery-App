package com.example.gbgallery.Widgets

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileSelectBottomSheet(
    showBottomSheet: MutableState<Boolean>,
    onProfilePicSelected: (Uri) -> Unit
) {
    val context = LocalContext.current
    
    // Single photo picker
    val singleLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { onProfilePicSelected(it) }
            showBottomSheet.value = false
        }
    
    // Multiple photos picker
    val multipleLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
            uris.forEach { uri ->
                onProfilePicSelected(uri)
            }
            showBottomSheet.value = false
        }

    ModalBottomSheet(
        onDismissRequest = { showBottomSheet.value = false }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            TextButton(
                onClick = { singleLauncher.launch("image/*") },
                modifier = Modifier.fillMaxWidth()
                    .align(alignment = Alignment.Start)
            ) {
                Text("📷 Select Single Photo")
            }
            TextButton(
                onClick = { multipleLauncher.launch("image/*") },
                modifier = Modifier.fillMaxWidth()
                    .align(Alignment.Start)
            ) {
                Text("🖼️ Select Multiple Photos")
            }
        }
    }
}