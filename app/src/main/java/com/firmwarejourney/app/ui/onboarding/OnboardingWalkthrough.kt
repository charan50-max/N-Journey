package com.firmwarejourney.app.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class OnboardingPageSpec(
    val title: String,
    val description: String,
    val hint: String
)

private val PAGES = listOf(
    OnboardingPageSpec(
        title = "Welcome to N-Journey",
        description = "Turn any Markdown (.md) learning roadmap into a calm, self-paced task queue. Everything lives privately on your phone—100% offline.",
        hint = "Tip: Use the built-in AI Prompt in Modules to generate your own .md roadmap."
    ),
    OnboardingPageSpec(
        title = "One Node at a Time",
        description = "Focus on up to 4 tasks per Node. When all tasks are checked, tap Proceed to unlock the next Node—so an accidental tap never skips ahead.",
        hint = "Move at your own pace. No deadlines or streak penalties."
    ),
    OnboardingPageSpec(
        title = "Interactive 4×2 Widget",
        description = "Add the N-Journey widget to your home screen to tick tasks and advance Nodes directly, with zero background battery drain.",
        hint = "Long-press your home screen → Widgets → N-Journey."
    ),
    OnboardingPageSpec(
        title = "Track Activity & Backups",
        description = "Watch your learning calendar light up from your very first day in the Activity tab, and export local backups anytime in Settings.",
        hint = "Follows your phone's System Light & Dark theme automatically."
    )
)

@Composable
fun OnboardingWalkthrough(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { PAGES.size })
    val scope = rememberCoroutineScope()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Skip row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onFinish) {
                    Text("Skip")
                }
            }

            // Animated slides
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val spec = PAGES[page]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (page) {
                            0 -> Slide1RoadmapAnimation()
                            1 -> Slide2NodeQueueAnimation(isActive = pagerState.currentPage == 1)
                            2 -> Slide3WidgetAnimation(isActive = pagerState.currentPage == 2)
                            else -> Slide4CalendarAnimation(isActive = pagerState.currentPage == 3)
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = spec.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = spec.hint,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Page indicator dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 16.dp)
            ) {
                repeat(PAGES.size) { index ->
                    val selected = pagerState.currentPage == index
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 24.dp else 8.dp,
                        animationSpec = tween(250),
                        label = "dot_width"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline
                            )
                    )
                }
            }

            // Primary action button
            val isLastPage = pagerState.currentPage == PAGES.lastIndex
            Button(
                onClick = {
                    if (isLastPage) {
                        onFinish()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isLastPage) "Get Started" else "Next →",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun Slide1RoadmapAnimation() {
    val transition = rememberInfiniteTransition(label = "slide1")
    val floatY by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_y"
    )

    Box(contentAlignment = Alignment.Center) {
        // Layered sticky-note aesthetic matching J-map icon
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF10B981).copy(alpha = 0.25f),
            modifier = Modifier
                .size(136.dp)
                .offset(x = (-14).dp, y = (-10 + floatY * 0.5f).dp)
        ) {}
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFFF97316).copy(alpha = 0.25f),
            modifier = Modifier
                .size(136.dp)
                .offset(x = 10.dp, y = (10 - floatY * 0.5f).dp)
        ) {}
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .size(144.dp)
                .offset(y = floatY.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "roadmap.md",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun Slide2NodeQueueAnimation(isActive: Boolean) {
    var checkedCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(isActive) {
        if (!isActive) {
            checkedCount = 0
            return@LaunchedEffect
        }
        while (true) {
            for (step in 0..4) {
                checkedCount = step
                delay(if (step == 4) 1600L else 650L)
            }
        }
    }

    val progress by animateFloatAsState(
        targetValue = checkedCount / 4f,
        animationSpec = tween(300),
        label = "demo_progress"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(0.92f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "NODE 1 / 5",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$checkedCount/4",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                strokeCap = StrokeCap.Round
            )
            val labels = listOf(
                "Read GPIO datasheet",
                "Configure output pin",
                "Write blink loop",
                "Verify timing"
            )
            labels.forEachIndexed { idx, label ->
                val done = idx < checkedCount
                val bg by animateColorAsState(
                    targetValue = if (done) MaterialTheme.colorScheme.primary else Color.Transparent,
                    label = "check_bg"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .then(
                                if (!done) Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            AnimatedVisibility(
                visible = checkedCount == 4,
                enter = fadeIn() + scaleIn(initialScale = 0.92f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Proceed to Node 2 →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Slide3WidgetAnimation(isActive: Boolean) {
    var tapped by remember { mutableIntStateOf(0) }
    LaunchedEffect(isActive) {
        if (!isActive) return@LaunchedEffect
        while (true) {
            tapped = 1
            delay(900)
            tapped = 2
            delay(900)
            tapped = 3
            delay(1400)
            tapped = 0
            delay(600)
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF0A0B0E),
        border = BorderStroke(1.dp, Color(0xFF23262F)),
        modifier = Modifier.fillMaxWidth(0.92f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Widgets,
                        contentDescription = null,
                        tint = Color(0xFF22C55E),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Embedded Firmware",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
                Text(
                    text = "Node 2/5",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8E8E93)
                )
            }
            LinearProgressIndicator(
                progress = { tapped / 4f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = Color(0xFF22C55E),
                trackColor = Color(0xFF1C1C1E)
            )
            repeat(3) { i ->
                val isDone = i < tapped
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (isDone) Color(0xFF22C55E) else Color(0xFF2C2C2E))
                    )
                    Box(
                        modifier = Modifier
                            .height(10.dp)
                            .fillMaxWidth(if (i == 0) 0.72f else if (i == 1) 0.58f else 0.66f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isDone) Color(0xFF3A3A3C) else Color(0xFFD1D1D6))
                    )
                }
            }
        }
    }
}

@Composable
private fun Slide4CalendarAnimation(isActive: Boolean) {
    var activeCells by remember { mutableIntStateOf(0) }
    val sampleLevels = listOf(1, 2, 0, 3, 4, 2, 1, 0, 3, 4, 4, 2, 1, 3)

    LaunchedEffect(isActive) {
        if (!isActive) {
            activeCells = 0
            return@LaunchedEffect
        }
        while (true) {
            for (c in 1..sampleLevels.size) {
                activeCells = c
                delay(140)
            }
            delay(1400)
            activeCells = 0
            delay(400)
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(0.92f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "December, 2026",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            for (row in 0 until 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 7) {
                        val idx = row * 7 + col
                        val level = if (idx < activeCells) sampleLevels[idx] else 0
                        val shade by animateColorAsState(
                            targetValue = when (level) {
                                1 -> Color(0xFF9BE9A8)
                                2 -> Color(0xFF40C463)
                                3 -> Color(0xFF30A14E)
                                4 -> Color(0xFF216E39)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            label = "cal_shade"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(shade),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (level >= 2) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
