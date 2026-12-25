package com.changakira.daylit.ui.onboarding

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.changakira.daylit.MainActivity
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.ThemeState
import kotlinx.coroutines.launch

/**
 * 首次引导与使用教程：
 * - 支持在 `strings.xml` 的 `onb_images` 中为每一页配置一张或多张（用 `;` 分隔）辅助配图；
 * - 图片可放在 `app/src/main/assets/onboarding/`（填带后缀文件名，如 `sample_page1.jpg`）
 *   或 `app/src/main/res/drawable-nodpi/`（填不带后缀资源名，如 `guide_step_1`），点击配图可放大全屏查看。
 */
class OnboardingActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    companion object {
        const val EXTRA_FROM_SETTINGS = "from_settings"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val fromSettings = intent.getBooleanExtra(EXTRA_FROM_SETTINGS, false)
        setContent {
            PHOTOSMANAGERTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    OnboardingScreen {
                        finish()
                        if (!fromSettings) {
                            startActivity(
                                android.content.Intent(this@OnboardingActivity, MainActivity::class.java)
                                    .addFlags(
                                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun parseOnboardingImageSpecs(rawSpec: String): List<String> {
    if (rawSpec.isBlank()) return emptyList()
    return rawSpec.split(';', '；', ',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}

internal fun resolveOnboardingImageModels(context: Context, rawSpec: String): List<Any> {
    val entries = parseOnboardingImageSpecs(rawSpec)
    if (entries.isEmpty()) return emptyList()
    val onboardingAssets = runCatching {
        context.assets.list("onboarding")?.toSet().orEmpty()
    }.getOrDefault(emptySet())

    return entries.mapNotNull { item ->
        when {
            item.startsWith("file:///android_asset/") -> item
            item.contains('.') -> {
                val cleanRel = item.removePrefix("onboarding/").trimStart('/')
                val fileName = cleanRel.substringAfterLast('/')
                if (cleanRel == fileName && fileName in onboardingAssets) {
                    "file:///android_asset/onboarding/$fileName"
                } else {
                    val exists = runCatching {
                        context.assets.open("onboarding/$cleanRel").use { true }
                    }.getOrDefault(false)
                    if (exists) "file:///android_asset/onboarding/$cleanRel" else null
                }
            }
            else -> {
                val resName = item.removePrefix("@drawable/").removePrefix("drawable/")
                val resId = context.resources.getIdentifier(resName, "drawable", context.packageName)
                if (resId != 0) resId else null
            }
        }
    }
}

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val context = LocalContext.current
    val preferencesRepository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()
    val titles = stringArrayResource(R.array.onb_titles)
    val bodies = stringArrayResource(R.array.onb_bodies)
    val imageSpecs = stringArrayResource(R.array.onb_images)
    val pageCount = titles.size
    var currentPage by remember { mutableIntStateOf(0) }
    var previewImageModel by remember { mutableStateOf<Any?>(null) }
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled

    LiquidGlassAmbientBackdropBox { pageBackdrop ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp)
        ) {
            TextButton(
                onClick = {
                    scope.launch {
                        preferencesRepository.setFirstLaunch(false)
                        onComplete()
                    }
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.onb_skip))
            }

            AnimatedContent(
                targetState = currentPage,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "onbPageLabel"
            ) { page ->
                Text(
                    text = stringResource(R.string.onb_page_label, page + 1, pageCount),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(pageCount, currentPage) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (totalDrag < -swipeThresholdPx && currentPage < pageCount - 1) {
                                    currentPage++
                                } else if (totalDrag > swipeThresholdPx && currentPage > 0) {
                                    currentPage--
                                }
                                totalDrag = 0f
                            },
                            onDragCancel = { totalDrag = 0f }
                        ) { _, dragAmount ->
                            totalDrag += dragAmount
                        }
                    }
            ) {
                AnimatedContent(
                    targetState = currentPage,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val forward = targetState >= initialState
                        val enter = slideInHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            initialOffsetX = { if (forward) it / 3 else -it / 3 }
                        ) + fadeIn(tween(240))
                        val exit = slideOutHorizontally(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            targetOffsetX = { if (forward) -it / 4 else it / 4 }
                        ) + fadeOut(tween(160))
                        enter togetherWith exit
                    },
                    label = "onbPageContent"
                ) { page ->
                    val pageImages = remember(page, imageSpecs, context) {
                        resolveOnboardingImageModels(
                            context = context,
                            rawSpec = imageSpecs.getOrNull(page).orEmpty()
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 18.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = titles[page],
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = bodies.getOrElse(page) { "" },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                            fontSize = 14.sp,
                            lineHeight = 23.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (pageImages.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            val frameBorder = LiquidGlass.rimBorder(
                                primary = MaterialTheme.colorScheme.primary,
                                outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                                isDark = isDark,
                                enabled = glassEnabled,
                                width = if (glassEnabled) 1.dp else 0.6.dp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                pageImages.forEach { model ->
                                    val imgShape = RoundedCornerShape(18.dp)
                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (pageImages.size > 1) Modifier.weight(1f)
                                                else Modifier
                                            )
                                            .heightIn(max = if (pageImages.size > 1) 250.dp else 320.dp)
                                            .clip(imgShape)
                                            .background(
                                                MaterialTheme.colorScheme.surfaceContainerLow.copy(
                                                    alpha = if (glassEnabled) 0.65f else 1f
                                                )
                                            )
                                            .border(frameBorder, imgShape)
                                            .clickable { previewImageModel = model }
                                            .padding(6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = remember(model, context) {
                                                ImageRequest.Builder(context)
                                                    .data(model)
                                                    .crossfade(160)
                                                    .build()
                                            },
                                            contentDescription = titles[page],
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.clip(RoundedCornerShape(13.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 胶囊式指示条：当前页伸展为胶囊，其余为圆点，支持直接点选跳转
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                titles.indices.forEach { index ->
                    val isActive = index == currentPage
                    val width by animateDpAsState(
                        targetValue = if (isActive) 24.dp else 8.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "dotWidth"
                    )
                    val color by animateColorAsState(
                        targetValue = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                        },
                        animationSpec = tween(200),
                        label = "dotColor"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(width)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(color)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { currentPage = index }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = currentPage > 0,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140))
                    ) {
                        LiquidGlassButton(
                            onClick = { if (currentPage > 0) currentPage-- },
                            variant = LiquidGlassButtonVariant.NEUTRAL,
                            cornerRadius = 14.dp,
                            backdrop = pageBackdrop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(stringResource(R.string.onb_prev), fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                LiquidGlassButton(
                    onClick = {
                        if (currentPage < pageCount - 1) {
                            currentPage++
                        } else {
                            scope.launch {
                                preferencesRepository.setFirstLaunch(false)
                                onComplete()
                            }
                        }
                    },
                    variant = LiquidGlassButtonVariant.PRIMARY,
                    cornerRadius = 14.dp,
                    backdrop = pageBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    AnimatedContent(
                        targetState = currentPage < pageCount - 1,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                        label = "onbNextLabel"
                    ) { hasNext ->
                        Text(
                            text = stringResource(if (hasNext) R.string.onb_next else R.string.onb_start),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    previewImageModel?.let { activeModel ->
        Dialog(
            onDismissRequest = { previewImageModel = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.86f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { previewImageModel = null }
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = remember(activeModel, context) {
                        ImageRequest.Builder(context)
                            .data(activeModel)
                            .crossfade(140)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                )
                IconButton(
                    onClick = { previewImageModel = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = Color.White
                    )
                }
            }
        }
    }
}
