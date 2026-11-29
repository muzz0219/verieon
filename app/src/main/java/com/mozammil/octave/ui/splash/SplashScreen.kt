package com.mozammil.octave.ui.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.octave.R
import com.mozammil.octave.ui.theme.GreatVibes

/**
 * Splash screen (ARCHITECTURE.md Rule 0.7): final logo centred, credit
 * towards the bottom — simple, clean, not flashy.
 *
 * The logo (Slice 2.1d, `R.drawable.octave_logo`) is shown clipped to a
 * circle, the same presentation as the launcher icon, so it reads cleanly
 * on both the dark and the light theme. The logo fade + scale-in
 * animation (600 ms) is unchanged; only the credit timing and the
 * splash duration changed (Slice 2.3b).
 *
 * Animation (hand-rolled Compose only, no animation library): the logo
 * fades + scales in gently (600 ms, unchanged), then the credit fades
 * in staggered after it — 350 ms delay + 500 ms fade (Slice 2.3b:
 * was 450 + 600, so the credit was only fully visible ~150 ms before
 * the splash hid). The credit is fully visible by ~850 ms. The splash
 * itself is shown for 2.5 s by [com.mozammil.octave.MainActivity]
 * (user's order, 29 Nov — at least 2–3 s; the old 1.5 s max is
 * superseded), while the app content loads behind it.
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }

    val logoAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "logo-alpha",
    )
    val logoScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.92f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "logo-scale",
    )
    val creditAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = 500,
            delayMillis = 350,
            easing = FastOutSlowInEasing,
        ),
        label = "credit-alpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer(
                alpha = logoAlpha,
                scaleX = logoScale,
                scaleY = logoScale,
            ),
        ) {
            Image(
                painter = painterResource(id = R.drawable.octave_logo),
                contentDescription = "Octave logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(200.dp)
                    .clip(CircleShape),
            )
        }
        Text(
            text = "Tuned by Mozammil Siddiqui",
            fontFamily = GreatVibes,
            fontSize = 28.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .graphicsLayer(alpha = creditAlpha),
        )
    }
}
