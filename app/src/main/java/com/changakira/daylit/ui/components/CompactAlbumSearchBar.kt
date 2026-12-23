package com.changakira.daylit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.ui.theme.ThemeState

/**
 * 全应用统一的紧凑搜索框（固定高度 40dp），开启液态玻璃时自动对底层背景施加实时光学折射。
 */
@Composable
fun CompactAlbumSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.album_search_hint),
    onFocusChanged: ((Boolean) -> Unit)? = null
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val backdrop = LocalLiquidGlassBackdrop.current
    val useLiveGlass = glassEnabled && backdrop != null
    val shape = RoundedCornerShape(12.dp)
    val glassTint = LiquidGlass.floatingOrbTint(
        surfaceBase = MaterialTheme.colorScheme.surfaceContainerLow,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = glassEnabled
    )
    val border = if (glassEnabled) {
        LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = true,
            width = 0.85.dp
        )
    } else {
        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .then(
                if (useLiveGlass) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = shape,
                        tint = glassTint,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = 12.dp,
                        blurRadius = 15.dp,
                        refraction = 7.5.dp,
                        dispersion = 1.0.dp
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = if (useLiveGlass) Color.Transparent
        else if (glassEnabled) glassTint.copy(alpha = 0.82f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onFocusChanged != null) {
                                Modifier.onFocusChanged { onFocusChanged(it.isFocused) }
                            } else {
                                Modifier
                            }
                        )
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
