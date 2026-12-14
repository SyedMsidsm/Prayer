package com.syedmsidsm.prayerreminder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.ui.theme.Night
import kotlinx.coroutines.delay

/**
 * The row draws right to left (the way صف is written), then the Dawn dot rises into place.
 * With system animations off, Compose finishes both at once.
 */
@Composable
fun Opening(onDone: () -> Unit) {
    val row = remember { Animatable(0f) }
    val dot = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        row.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        dot.animateTo(1f, tween(350, easing = FastOutSlowInEasing))
        delay(250)
        onDone()
    }
    val name = stringResource(R.string.app_name)
    Box(Modifier.fillMaxSize().background(Night), contentAlignment = Alignment.Center) {
        // The clip uses raw pixel coordinates, so it runs right to left in LTR and RTL alike.
        Image(
            painterResource(R.drawable.saff_letters), contentDescription = name,
            modifier = Modifier.width(220.dp).drawWithContent {
                clipRect(left = size.width * (1f - row.value)) { this@drawWithContent.drawContent() }
            }
        )
        Image(
            painterResource(R.drawable.saff_dot), contentDescription = null,
            modifier = Modifier.width(220.dp).graphicsLayer {
                alpha = dot.value
                translationY = (1f - dot.value) * 24.dp.toPx()
            }
        )
    }
}
