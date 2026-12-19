package com.firmwarejourney.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight, zero-idle-battery loading pulse (disposed immediately when data loads).
 */
@Composable
private fun rememberSkeletonAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    return alpha
}

@Composable
private fun SkeletonBlock(
    height: Dp,
    modifier: Modifier = Modifier,
    alpha: Float,
    cornerRadius: Dp = 8.dp
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
    )
}

@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SkeletonBlock(height = 28.dp, modifier = Modifier.fillMaxWidth(0.65f), alpha = alpha)
        SkeletonBlock(height = 14.dp, modifier = Modifier.fillMaxWidth(0.85f), alpha = alpha)

        // Current Node card skeleton
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SkeletonBlock(height = 14.dp, modifier = Modifier.width(90.dp), alpha = alpha)
                SkeletonBlock(height = 20.dp, modifier = Modifier.fillMaxWidth(0.7f), alpha = alpha)
                SkeletonBlock(height = 8.dp, modifier = Modifier.fillMaxWidth(), alpha = alpha, cornerRadius = 4.dp)
            }
        }

        // 4 task row skeletons
        repeat(4) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBlock(height = 20.dp, modifier = Modifier.size(20.dp), alpha = alpha, cornerRadius = 6.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    SkeletonBlock(height = 16.dp, modifier = Modifier.fillMaxWidth(0.75f), alpha = alpha)
                }
            }
        }
    }
}

@Composable
fun ModulesLoadingSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SkeletonBlock(height = 28.dp, modifier = Modifier.width(120.dp), alpha = alpha)
        repeat(3) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SkeletonBlock(height = 18.dp, modifier = Modifier.fillMaxWidth(0.6f), alpha = alpha)
                    SkeletonBlock(height = 12.dp, modifier = Modifier.fillMaxWidth(0.4f), alpha = alpha)
                    SkeletonBlock(height = 8.dp, modifier = Modifier.fillMaxWidth(), alpha = alpha, cornerRadius = 4.dp)
                }
            }
        }
    }
}

@Composable
fun ActivityLoadingSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SkeletonBlock(height = 28.dp, modifier = Modifier.width(110.dp), alpha = alpha)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SkeletonBlock(height = 18.dp, modifier = Modifier.width(140.dp), alpha = alpha)
                repeat(5) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(7) {
                            SkeletonBlock(
                                height = 34.dp,
                                modifier = Modifier.weight(1f),
                                alpha = alpha,
                                cornerRadius = 8.dp
                            )
                        }
                    }
                }
            }
        }
    }
}
