package com.changakira.daylit.ui.gallery

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.components.BodyHint
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.LiquidGlassCheckbox
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.SectionDivider
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.LocaleHelper
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.worker.OcrChargingWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OcrIndexActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!OcrPlatformEngine.isSupported) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                OcrIndexScreen(onBack = { finish() })
            }
        }
    }

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, OcrIndexActivity::class.java)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OcrIndexScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val mediaOcrRepository = remember { MediaOcrRepository(context) }

    val chargingAutoEnabled by preferencesRepository.ocrChargingAutoEnabled.collectAsState(initial = false)
    val indexedUris by mediaOcrRepository.indexedUrisFlow.collectAsState(initial = emptySet())
    val totalWithTextCount by mediaOcrRepository.withTextCountFlow.collectAsState(initial = 0)

    var allPhotos by remember { mutableStateOf<List<PhotoInfo>>(emptyList()) }
    var isLoadingPhotos by remember { mutableStateOf(true) }

    var activeIndexingJob by remember { mutableStateOf<Job?>(null) }
    val isIndexing = activeIndexingJob?.isActive == true
    var runProcessed by remember { mutableIntStateOf(0) }
    var runTotal by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            activeIndexingJob?.cancel()
        }
    }

    LaunchedEffect(Unit) {
        isLoadingPhotos = true
        val loaded = withContext(Dispatchers.IO) {
            val photos = photoRepository.getAllPhotosFromAlbums(emptySet())
                .distinctBy { it.uri }
            runCatching { mediaOcrRepository.reconcileAgainstPhotos(photos) }
            photos
        }
        allPhotos = loaded
        isLoadingPhotos = false
    }

    val indexedCount = remember(allPhotos, indexedUris) {
        allPhotos.count { it.uri in indexedUris }
    }
    val pendingPhotos = remember(allPhotos, indexedUris) {
        allPhotos
            .filter { it.uri !in indexedUris }
            .sortedByDescending { it.dateAdded }
    }

    fun startForegroundIndexing() {
        if (isIndexing) return
        val targets = pendingPhotos
        if (targets.isEmpty()) return
        runProcessed = 0
        runTotal = targets.size
        activeIndexingJob = scope.launch {
            var completed = 0
            try {
                for (photo in targets) {
                    if (!isActive) break
                    runCatching {
                        mediaOcrRepository.recognizeAndIndex(photo, forceRefresh = false)
                    }
                    completed++
                    runProcessed = completed
                    delay(20L)
                }
                if (isActive && completed > 0) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.ocr_index_done_toast, completed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                activeIndexingJob = null
            }
        }
    }

    fun pauseForegroundIndexing() {
        activeIndexingJob?.cancel()
        activeIndexingJob = null
    }

    LiquidGlassAmbientBackdropBox { _ ->
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LiquidGlassTopBar(
                    title = {
                        Text(
                            text = stringResource(R.string.ocr_index_title),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (isLoadingPhotos) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "ocr_summary_card") {
                        PaletteCard(contentPadding = PaddingValues(vertical = 14.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BodyHint(text = stringResource(R.string.ocr_index_privacy_note))

                                Text(
                                    text = stringResource(
                                        R.string.ocr_index_stats_summary_v2,
                                        indexedCount,
                                        allPhotos.size,
                                        pendingPhotos.size,
                                        totalWithTextCount
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                val progressFraction = when {
                                    isIndexing && runTotal > 0 ->
                                        (runProcessed.toFloat() / runTotal.toFloat()).coerceIn(0f, 1f)
                                    allPhotos.isNotEmpty() ->
                                        (indexedCount.toFloat() / allPhotos.size.toFloat()).coerceIn(0f, 1f)
                                    else -> 0f
                                }
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )

                                if (isIndexing) {
                                    Text(
                                        text = stringResource(
                                            R.string.ocr_index_running_progress,
                                            runProcessed,
                                            runTotal
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                LiquidGlassButton(
                                    onClick = {
                                        if (isIndexing) {
                                            pauseForegroundIndexing()
                                        } else {
                                            startForegroundIndexing()
                                        }
                                    },
                                    enabled = isIndexing || pendingPhotos.isNotEmpty(),
                                    variant = if (isIndexing) {
                                        LiquidGlassButtonVariant.SECONDARY
                                    } else {
                                        LiquidGlassButtonVariant.PRIMARY
                                    },
                                    cornerRadius = 12.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isIndexing -> stringResource(R.string.ocr_index_btn_pause)
                                            pendingPhotos.isEmpty() -> stringResource(R.string.ocr_index_btn_all_done)
                                            else -> stringResource(R.string.ocr_index_btn_start_now)
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            SectionDivider(verticalMargin = 12.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val next = !chargingAutoEnabled
                                        scope.launch {
                                            preferencesRepository.setOcrChargingAutoEnabled(next)
                                            OcrChargingWorker.syncSchedule(context, next)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                LiquidGlassCheckbox(
                                    checked = chargingAutoEnabled,
                                    onCheckedChange = { next ->
                                        scope.launch {
                                            preferencesRepository.setOcrChargingAutoEnabled(next)
                                            OcrChargingWorker.syncSchedule(context, next)
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.ocr_index_charging_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.ocr_index_charging_desc),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
