package com.example.gbgallery.Screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gbgallery.R
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit
) {
    var startAnimation by remember { mutableStateOf(false) }
    var typedText by remember { mutableStateOf("") }
    val fullText = "GB Gallery"
    
    // Icon scale animation
    val scale by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.3f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "icon_scale"
    )
    
    // Icon rotation animation
    val rotation by animateFloatAsState(
        targetValue = if (startAnimation) 0f else -180f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "icon_rotation"
    )
    
    // Icon alpha animation
    val alpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 600),
        label = "icon_alpha"
    )
    
    // Text alpha animation - starts after icon
    val textAlpha by animateFloatAsState(
        targetValue = if (typedText.isNotEmpty()) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "text_alpha"
    )
    
    LaunchedEffect(Unit) {
        // Start icon animation immediately
        startAnimation = true
        
        // Wait for icon animation to mostly complete
        delay(800)
        
        // Start typing animation
        fullText.forEachIndexed { index, _ ->
            typedText = fullText.substring(0, index + 1)
            delay(100) // Typing speed
        }
        
        // Wait a bit after typing completes
        delay(800)
        
        // Navigate to main screen
        onSplashFinished()
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1B2E)), // Dark blue background matching the icon
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Animated app icon
            Image(
                painter = painterResource(id = R.drawable.app_icon),
                contentDescription = "App Icon",
                modifier = Modifier
                    .size(200.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = rotation
                        this.alpha = alpha
                    }
            )
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // Typing animation text with cursor
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = typedText,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = textAlpha
                    }
                )
                
                // Cursor blink effect - appears right after text
                if (typedText.length < fullText.length) {
                    Text(
                        text = "|",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
