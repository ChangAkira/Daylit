package com.changakira.daylit.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.NormalizedMaskRect
import com.changakira.daylit.util.OcrDetectedLine
import com.changakira.daylit.util.OcrImageDecoder
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.util.PrivacyExifSummary
import com.changakira.daylit.util.PrivacyShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot

private class PrivacySharePreparedState(
    val previewBitmap: Bitmap?,
    val isDecoding: Boolean,
    val exifSummary: PrivacyExifSummary,
    val detectedLines: List<OcrDetectedLine>
)

@Composable
private fun rememberPreparedPrivacyShareState(photo: PhotoInfo): PrivacySharePreparedState {
    val context = LocalContext.current
    val mediaOcrRepository = remember(context) { MediaOcrRepository(context) }
    var previewBitmap by remember(photo.uri) { mutableStateOf<Bitmap?>(null) }
    var isDecoding by remember(photo.uri) { mutableStateOf(true) }
    var exifSummary by remember(photo.uri) { mutableStateOf(PrivacyExifSummary()) }
    var detectedLines by remember(photo.uri) { mutableStateOf<List<OcrDetectedLine>>(emptyList()) }

    DisposableEffect(photo.uri) {
        onDispose {
            previewBitmap = null
        }
    }

    LaunchedEffect(photo.uri) {
        isDecoding = true
        exifSummary = PrivacyShareHelper.inspectPrivacyExif(context, photo)
        val bmp = withContext(Dispatchers.IO) {
            val uri = runCatching { Uri.parse(photo.uri) }.getOrNull() ?: return@withContext null
            // 长图优先使用短边保真解码，确保放大后小字清晰锐利
            OcrImageDecoder.decodeForOcr(context, photo)
                ?: OcrImageDecoder.decodeUprightBitmap(context, uri, maxLongEdgePx = 2800)
        }
        previewBitmap = bmp
        isDecoding = false
        if (bmp != null && OcrPlatformEngine.isSupported) {
            // 优先复用 MediaOcrRepository 内存缓存的识别框，避免重复跑端侧 OCR
            val boxes = runCatching {
                mediaOcrRepository.recognizeWithBoxesAndIndex(photo, forceRefresh = false)
            }.getOrDefault(emptyList())
                .filter { it.rightFrac > it.leftFrac && it.bottomFrac > it.topFrac }
            detectedLines = boxes
        }
    }

    return PrivacySharePreparedState(
        previewBitmap = previewBitmap,
        isDecoding = isDecoding,
        exifSummary = exifSummary,
        detectedLines = detectedLines
    )
}

/**
 * Activity 页面通用「隐私脱敏分享」对话框（支持一键剥离定位/设备 EXIF、点击预览图进入全屏大图缩放打码）。
 */
@Composable
fun PrivacyShareDialog(
    photo: PhotoInfo,
    preferencesRepository: PreferencesRepository,
    onDismiss: () -> Unit,
    onShareReady: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stripExifPref by preferencesRepository.privacyShareStripExif.collectAsState(initial = true)
    var stripExif by remember(stripExifPref) { mutableStateOf(stripExifPref) }
    var isExporting by remember { mutableStateOf(false) }
    var showExpandedEditor by remember(photo.uri) { mutableStateOf(false) }

    val prepared = rememberPreparedPrivacyShareState(photo)
    val selectedOcrIndices = remember(photo.uri) { mutableStateListOf<Int>() }
    val manualMasks = remember(photo.uri) { mutableStateListOf<NormalizedMaskRect>() }

    fun collectAllMasks(): List<NormalizedMaskRect> {
        val ocrMasks = selectedOcrIndices.mapNotNull { idx ->
            prepared.detectedLines.getOrNull(idx)?.let { line ->
                NormalizedMaskRect(line.leftFrac, line.topFrac, line.rightFrac, line.bottomFrac)
            }
        }
        return ocrMasks + manualMasks
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.privacy_share_title),
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    enabled = !isExporting,
                    onClick = { onShareReady(Uri.parse(photo.uri)) }
                ) {
                    Text(stringResource(R.string.privacy_share_raw_btn))
                }
            }
        },
        text = {
            PrivacyShareBody(
                photo = photo,
                prepared = prepared,
                stripExif = stripExif,
                onStripExifChange = { next ->
                    stripExif = next
                    scope.launch { preferencesRepository.setPrivacyShareStripExif(next) }
                },
                selectedOcrIndices = selectedOcrIndices,
                manualMasks = manualMasks,
                onOpenExpandedEditor = {
                    if (prepared.previewBitmap != null) {
                        showExpandedEditor = true
                    }
                }
            )
        },
        confirmButton = {
            TextButton(
                enabled = !isExporting,
                onClick = {
                    isExporting = true
                    scope.launch {
                        val outUri = PrivacyShareHelper.prepareShareUri(
                            context = context,
                            photo = photo,
                            stripExif = stripExif,
                            maskRects = collectAllMasks()
                        )
                        isExporting = false
                        if (outUri != null) {
                            onShareReady(outUri)
                        } else {
                            Toast.makeText(
                                context.applicationContext,
                                context.getString(R.string.privacy_share_failed_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            ) {
                Text(
                    text = stringResource(
                        if (isExporting) R.string.privacy_share_exporting
                        else R.string.privacy_share_confirm_btn
                    ),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isExporting,
                onClick = onDismiss
            ) {
                Text(stringResource(R.string.confirm_cancel))
            }
        }
    )

    // Activity 宿主下安全挂载全屏 Dialog 承载大图缩放打码编辑器
    val editorBmp = prepared.previewBitmap
    if (showExpandedEditor && editorBmp != null) {
        Dialog(
            onDismissRequest = { showExpandedEditor = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ExpandedPrivacyMosaicEditor(
                bitmap = editorBmp,
                displayName = photo.displayName,
                detectedLines = prepared.detectedLines,
                selectedOcrIndices = selectedOcrIndices,
                manualMasks = manualMasks,
                applySystemBarPadding = true,
                onDone = { showExpandedEditor = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * 悬浮窗内嵌式液态玻璃「隐私脱敏分享」面板（`flatSheet = true` + `shadowElevation = 0.dp`，彻底消除底层硬件阴影框）。
 * 严禁在悬浮窗路径内创建任何 `Dialog`，点击放大打码时直接原地切换为与悬浮窗卡片完全对齐的 `ExpandedPrivacyMosaicEditor`。
 */
@Composable
fun EmbeddedPrivacyShareSheet(
    photo: PhotoInfo,
    preferencesRepository: PreferencesRepository,
    onDismiss: () -> Unit,
    onShareReady: (Uri) -> Unit,
    onExpandedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stripExifPref by preferencesRepository.privacyShareStripExif.collectAsState(initial = true)
    var stripExif by remember(stripExifPref) { mutableStateOf(stripExifPref) }
    var isExporting by remember { mutableStateOf(false) }
    var showExpandedEditor by remember(photo.uri) { mutableStateOf(false) }

    LaunchedEffect(showExpandedEditor) {
        onExpandedChange(showExpandedEditor)
    }
    DisposableEffect(Unit) {
        onDispose { onExpandedChange(false) }
    }

    val prepared = rememberPreparedPrivacyShareState(photo)
    val selectedOcrIndices = remember(photo.uri) { mutableStateListOf<Int>() }
    val manualMasks = remember(photo.uri) { mutableStateListOf<NormalizedMaskRect>() }

    fun collectAllMasks(): List<NormalizedMaskRect> {
        val ocrMasks = selectedOcrIndices.mapNotNull { idx ->
            prepared.detectedLines.getOrNull(idx)?.let { line ->
                NormalizedMaskRect(line.leftFrac, line.topFrac, line.rightFrac, line.bottomFrac)
            }
        }
        return ocrMasks + manualMasks
    }

    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val backdrop = LocalLiquidGlassBackdrop.current
    val hasBackdrop = backdrop != null
    val sheetTint = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.surface,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = glassEnabled
    ).copy(alpha = if (isDark) 0.92f else 0.95f)

    // 展开态直接与外层悬浮窗卡片（topStart=24dp, topEnd=24dp）零缝隙完全对齐
    val editorBmp = prepared.previewBitmap
    if (showExpandedEditor && editorBmp != null) {
        val expandedShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Surface(
            modifier = modifier
                .fillMaxSize()
                .clip(expandedShape),
            shape = expandedShape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            ExpandedPrivacyMosaicEditor(
                bitmap = editorBmp,
                displayName = photo.displayName,
                detectedLines = prepared.detectedLines,
                selectedOcrIndices = selectedOcrIndices,
                manualMasks = manualMasks,
                applySystemBarPadding = false,
                onDone = { showExpandedEditor = false },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = shape,
                        tint = sheetTint,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = 20.dp,
                        blurRadius = 22.dp,
                        flatSheet = true,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = if (hasBackdrop) Color.Transparent else sheetTint,
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = glassEnabled,
            width = if (glassEnabled) 1.dp else 0.6.dp
        ),
        tonalElevation = if (glassEnabled) 0.dp else 1.dp,
        shadowElevation = 0.dp
    ) {
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.privacy_share_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        enabled = !isExporting,
                        onClick = { onShareReady(Uri.parse(photo.uri)) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(stringResource(R.string.privacy_share_raw_btn))
                    }
                }

                PrivacyShareBody(
                    photo = photo,
                    prepared = prepared,
                    stripExif = stripExif,
                    onStripExifChange = { next ->
                        stripExif = next
                        scope.launch { preferencesRepository.setPrivacyShareStripExif(next) }
                    },
                    selectedOcrIndices = selectedOcrIndices,
                    manualMasks = manualMasks,
                    onOpenExpandedEditor = {
                        if (prepared.previewBitmap != null) {
                            showExpandedEditor = true
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassButton(
                        onClick = onDismiss,
                        enabled = !isExporting,
                        variant = LiquidGlassButtonVariant.NEUTRAL,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(stringResource(R.string.confirm_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    LiquidGlassButton(
                        onClick = {
                            isExporting = true
                            scope.launch {
                                val outUri = PrivacyShareHelper.prepareShareUri(
                                    context = context,
                                    photo = photo,
                                    stripExif = stripExif,
                                    maskRects = collectAllMasks()
                                )
                                isExporting = false
                                if (outUri != null) {
                                    onShareReady(outUri)
                                } else {
                                    Toast.makeText(
                                        context.applicationContext,
                                        context.getString(R.string.privacy_share_failed_toast),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = !isExporting,
                        variant = LiquidGlassButtonVariant.PRIMARY,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isExporting) R.string.privacy_share_exporting
                                else R.string.privacy_share_confirm_btn
                            ),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyShareBody(
    photo: PhotoInfo,
    prepared: PrivacySharePreparedState,
    stripExif: Boolean,
    onStripExifChange: (Boolean) -> Unit,
    selectedOcrIndices: MutableList<Int>,
    manualMasks: MutableList<NormalizedMaskRect>,
    onOpenExpandedEditor: () -> Unit
) {
    val bmp = prepared.previewBitmap
    val detectedLines = prepared.detectedLines
    val exifSummary = prepared.exifSummary
    val totalMaskCount = selectedOcrIndices.size + manualMasks.size
    val primaryColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // 1. 预览 + 放大打码入口（不在小缩略图直接点选/框选，点击展开大图缩放精细打码）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                .clickable(enabled = bmp != null, onClick = onOpenExpandedEditor),
            contentAlignment = Alignment.Center
        ) {
            if (prepared.isDecoding) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
            } else if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                // 实时叠加已选中的毛玻璃打码预览
                if (totalMaskCount > 0) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fit = PrivacyShareHelper.computeFittedImageRect(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            imageWidth = bmp.width,
                            imageHeight = bmp.height
                        )
                        selectedOcrIndices.forEach { idx ->
                            val line = detectedLines.getOrNull(idx) ?: return@forEach
                            val l = fit.left + line.leftFrac * fit.width()
                            val t = fit.top + line.topFrac * fit.height()
                            val w = (line.rightFrac - line.leftFrac) * fit.width()
                            val h = (line.bottomFrac - line.topFrac) * fit.height()
                            drawFrostedMaskPreview(Offset(l, t), Size(w, h), primaryColor)
                        }
                        manualMasks.forEach { m ->
                            val l = fit.left + m.left * fit.width()
                            val t = fit.top + m.top * fit.height()
                            val w = (m.right - m.left) * fit.width()
                            val h = (m.bottom - m.top) * fit.height()
                            drawFrostedMaskPreview(Offset(l, t), Size(w, h), primaryColor)
                        }
                    }
                }
                // 底部半透明胶囊引导入口
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (totalMaskCount > 0) {
                            stringResource(R.string.privacy_share_tap_to_edit_count, totalMaskCount)
                        } else {
                            stringResource(R.string.privacy_share_tap_to_expand)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 打码撤销/清空快捷操作（仅当已有打码时显示）
        if (totalMaskCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (manualMasks.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.privacy_share_undo_mask),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                manualMasks.removeAt(manualMasks.lastIndex)
                            }
                        )
                    }
                    Text(
                        text = stringResource(R.string.privacy_share_clear_masks, totalMaskCount),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable {
                            selectedOcrIndices.clear()
                            manualMasks.clear()
                        }
                    )
                }
            }
        }

        // 2. 抹除定位与设备 EXIF 开关
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onStripExifChange(!stripExif) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.privacy_share_strip_exif_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val detectedMetaHint = when {
                        exifSummary.hasGps && !exifSummary.deviceLabel.isNullOrBlank() ->
                            stringResource(R.string.privacy_share_detected_gps_and_device, exifSummary.deviceLabel.orEmpty())
                        exifSummary.hasGps ->
                            stringResource(R.string.privacy_share_detected_gps)
                        !exifSummary.deviceLabel.isNullOrBlank() ->
                            stringResource(R.string.privacy_share_detected_device, exifSummary.deviceLabel.orEmpty())
                        else ->
                            stringResource(R.string.privacy_share_strip_exif_desc)
                    }
                    Text(
                        text = detectedMetaHint,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = if (exifSummary.hasSensitiveMetadata) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                LiquidGlassSwitch(
                    checked = stripExif,
                    onCheckedChange = onStripExifChange
                )
            }
        }
    }
}

/**
 * 大图精细打码编辑器：
 * - 单一直观模式：双指随时捏合缩放（1x..4.5x）与平移，单指轻点切换 OCR 虚线框打码或单指拖出自定义打码区域；
 * - Activity 宿主挂载在全屏 Dialog 中，悬浮窗宿主与底部悬浮窗卡片零缝隙对齐原地挂载，绝不在悬浮窗新建 Dialog Window。
 */
@Composable
private fun ExpandedPrivacyMosaicEditor(
    bitmap: Bitmap,
    displayName: String,
    detectedLines: List<OcrDetectedLine>,
    selectedOcrIndices: MutableList<Int>,
    manualMasks: MutableList<NormalizedMaskRect>,
    applySystemBarPadding: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestDetectedLines by rememberUpdatedState(detectedLines)

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var dragDraft by remember { mutableStateOf<NormalizedMaskRect?>(null) }

    val totalMaskCount = selectedOcrIndices.size + manualMasks.size
    val primaryColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
        ) {
            // 顶部工具栏：标题自适应弹性排版 + 撤销 + 清空 + 单行舒展「完成」按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.privacy_share_editor_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    if (manualMasks.isNotEmpty()) {
                        TextButton(
                            onClick = { manualMasks.removeAt(manualMasks.lastIndex) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.privacy_share_undo_mask),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (totalMaskCount > 0) {
                        TextButton(
                            onClick = {
                                selectedOcrIndices.clear()
                                manualMasks.clear()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.privacy_share_clear_masks_compact, totalMaskCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                LiquidGlassButton(
                    onClick = onDone,
                    variant = LiquidGlassButtonVariant.PRIMARY,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = 58.dp)
                ) {
                    Text(
                        text = stringResource(R.string.privacy_share_editor_done),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 中央可双指缩放平移 + 单指精细点选/框选画布
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clipToBounds()
                    .pointerInput(bitmap) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            firstDown.consume()

                            val canvasW = size.width.toFloat().coerceAtLeast(1f)
                            val canvasH = size.height.toFloat().coerceAtLeast(1f)
                            val cx = canvasW / 2f
                            val cy = canvasH / 2f
                            val fit = PrivacyShareHelper.computeFittedImageRect(
                                canvasWidth = canvasW,
                                canvasHeight = canvasH,
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height
                            )
                            val slop = viewConfiguration.touchSlop

                            fun clampPan(x: Float, y: Float, z: Float): Pair<Float, Float> {
                                val maxX = (canvasW * (z - 1f) / 2f).coerceAtLeast(0f)
                                val maxY = (canvasH * (z - 1f) / 2f).coerceAtLeast(0f)
                                return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
                            }

                            fun screenToNorm(screenPos: Offset): Offset {
                                val lx = (screenPos.x - cx - panX) / zoomScale + cx
                                val ly = (screenPos.y - cy - panY) / zoomScale + cy
                                val nx = if (fit.width() > 1f) ((lx - fit.left) / fit.width()).coerceIn(0f, 1f) else 0f
                                val ny = if (fit.height() > 1f) ((ly - fit.top) / fit.height()).coerceIn(0f, 1f) else 0f
                                return Offset(nx, ny)
                            }

                            val startScreenPos = firstDown.position
                            var multiTouchUsed = false
                            var singleDragStarted = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedChanges = event.changes.filter { it.pressed }
                                if (pressedChanges.isEmpty()) {
                                    event.changes.forEach { it.consume() }
                                    break
                                }

                                if (pressedChanges.size >= 2) {
                                    if (!multiTouchUsed) {
                                        multiTouchUsed = true
                                        dragDraft = null
                                    }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val oldZoom = zoomScale
                                    val newZoom = (oldZoom * zoomChange).coerceIn(1f, 4.5f)
                                    val zFactor = newZoom / oldZoom
                                    val cOffX = centroid.x - cx
                                    val cOffY = centroid.y - cy
                                    val nextPanX = (panX - cOffX) * zFactor + cOffX + panChange.x
                                    val nextPanY = (panY - cOffY) * zFactor + cOffY + panChange.y
                                    zoomScale = newZoom
                                    val (clampedX, clampedY) = clampPan(nextPanX, nextPanY, newZoom)
                                    panX = clampedX
                                    panY = clampedY
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (!multiTouchUsed) {
                                    val change = pressedChanges.first()
                                    val curPos = change.position

                                    if (!singleDragStarted &&
                                        hypot(curPos.x - startScreenPos.x, curPos.y - startScreenPos.y) > slop
                                    ) {
                                        singleDragStarted = true
                                    }

                                    if (singleDragStarted) {
                                        if (change.positionChanged()) change.consume()
                                        val sNorm = screenToNorm(startScreenPos)
                                        val eNorm = screenToNorm(curPos)
                                        dragDraft = NormalizedMaskRect(
                                            left = sNorm.x,
                                            top = sNorm.y,
                                            right = eNorm.x,
                                            bottom = eNorm.y
                                        ).normalized()
                                    }
                                }
                            }

                            val finishedDraft = dragDraft
                            dragDraft = null
                            if (!multiTouchUsed) {
                                if (singleDragStarted && finishedDraft != null && finishedDraft.isNonTrivial) {
                                    manualMasks.add(finishedDraft)
                                } else if (!singleDragStarted) {
                                    val tapNorm = screenToNorm(startScreenPos)
                                    val hitManualIdx = manualMasks.indexOfLast { m ->
                                        tapNorm.x in m.left..m.right && tapNorm.y in m.top..m.bottom
                                    }
                                    if (hitManualIdx >= 0) {
                                        manualMasks.removeAt(hitManualIdx)
                                    } else {
                                        // 放大后命中容差随缩放略微收敛，避免误触邻行
                                        val pad = (0.012f / zoomScale).coerceIn(0.003f, 0.012f)
                                        val hitOcrIdx = latestDetectedLines.indexOfFirst { line ->
                                            tapNorm.x in (line.leftFrac - pad)..(line.rightFrac + pad) &&
                                                tapNorm.y in (line.topFrac - pad)..(line.bottomFrac + pad)
                                        }
                                        if (hitOcrIdx >= 0) {
                                            if (hitOcrIdx in selectedOcrIndices) {
                                                selectedOcrIndices.remove(hitOcrIdx)
                                            } else {
                                                selectedOcrIndices.add(hitOcrIdx)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panX
                            translationY = panY
                        }
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fit = PrivacyShareHelper.computeFittedImageRect(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            imageWidth = bitmap.width,
                            imageHeight = bitmap.height
                        )
                        val invZoom = (1f / zoomScale).coerceIn(0.22f, 1f)
                        val dashStroke = Stroke(
                            width = (1.4.dp.toPx() * invZoom).coerceAtLeast(0.8f),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(10f * invZoom, 7f * invZoom),
                                0f
                            )
                        )
                        detectedLines.forEachIndexed { idx, line ->
                            val l = fit.left + line.leftFrac * fit.width()
                            val t = fit.top + line.topFrac * fit.height()
                            val w = (line.rightFrac - line.leftFrac) * fit.width()
                            val h = (line.bottomFrac - line.topFrac) * fit.height()
                            if (idx in selectedOcrIndices) {
                                drawFrostedMaskPreview(Offset(l, t), Size(w, h), primaryColor, invZoom)
                            } else {
                                drawRoundRect(
                                    color = primaryColor.copy(alpha = 0.72f),
                                    topLeft = Offset(l, t),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(4.dp.toPx() * invZoom),
                                    style = dashStroke
                                )
                            }
                        }
                        manualMasks.forEach { m ->
                            val l = fit.left + m.left * fit.width()
                            val t = fit.top + m.top * fit.height()
                            val w = (m.right - m.left) * fit.width()
                            val h = (m.bottom - m.top) * fit.height()
                            drawFrostedMaskPreview(Offset(l, t), Size(w, h), primaryColor, invZoom)
                        }
                        dragDraft?.let { d ->
                            val l = fit.left + d.left * fit.width()
                            val t = fit.top + d.top * fit.height()
                            val w = (d.right - d.left) * fit.width()
                            val h = (d.bottom - d.top) * fit.height()
                            drawFrostedMaskPreview(Offset(l, t), Size(w, h), primaryColor, invZoom)
                        }
                    }
                }

                // 放大状态时在画布右上角提供一键重置缩放胶囊
                if (zoomScale > 1.05f || abs(panX) > 2f || abs(panY) > 2f) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .clickable {
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                            }
                    ) {
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.1f", zoomScale)}x · ${stringResource(R.string.privacy_share_reset_zoom)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 底部简洁单行操作提示
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.privacy_share_editor_hint_redact),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrostedMaskPreview(
    topLeft: Offset,
    size: Size,
    accent: Color,
    strokeScale: Float = 1f
) {
    val cr = CornerRadius(5.dp.toPx() * strokeScale)
    drawRoundRect(
        color = Color(0xFFE8ECF4).copy(alpha = 0.88f),
        topLeft = topLeft,
        size = size,
        cornerRadius = cr
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.75f),
        topLeft = topLeft,
        size = size,
        cornerRadius = cr,
        style = Stroke(width = (1.4.dp.toPx() * strokeScale).coerceAtLeast(0.8f))
    )
}
