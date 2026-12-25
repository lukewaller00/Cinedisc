package com.cinedisc.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.cinedisc.app.data.local.DiscFormat
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.data.remote.TmdbApi
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.LocalCinediscColors
import com.cinedisc.app.ui.theme.RatingColors
import com.cinedisc.app.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun cinediscCardBorder(): BorderStroke = BorderStroke(
    width = 1.dp,
    color = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = if (LocalCinediscColors.current.isDark) 0.55f else 0.45f,
    ),
)

@Composable
fun PosterImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    mediaType: MediaType = MediaType.MOVIE,
    size: String = "w342",
    corner: Dp = 12.dp,
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val url = TmdbApi.poster(path, size)
        val placeholder = @Composable {
            Icon(
                if (mediaType == MediaType.TV) Icons.Outlined.Tv else Icons.Outlined.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
        if (url == null) placeholder() else SubcomposeAsyncImage(
            model = url,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { placeholder() },
            error = { placeholder() },
        )
    }
}

@Composable
fun ProfileImage(path: String?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val url = TmdbApi.profile(path)
        if (url == null) {
            Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else SubcomposeAsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            error = { Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        )
    }
}

@Composable
fun FormatBadge(format: DiscFormat, modifier: Modifier = Modifier) {
    val semantic = LocalCinediscColors.current
    val (bg, fg, border) = when (format) {
        DiscFormat.UHD_4K -> Triple(
            semantic.format4kBg,
            semantic.format4kFg,
            BorderStroke(1.dp, semantic.format4kBorder),
        )
        DiscFormat.BLU_RAY, DiscFormat.BLU_RAY_3D -> Triple(
            semantic.formatBlurayBg,
            semantic.formatBlurayFg,
            BorderStroke(1.dp, semantic.formatBlurayBorder),
        )
        DiscFormat.DVD -> Triple(
            semantic.formatDvdBg,
            semantic.formatDvdFg,
            null,
        )
        else -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            null,
        )
    }
    Surface(
        color = bg,
        contentColor = fg,
        shape = MaterialTheme.shapes.extraSmall,
        border = border,
        modifier = modifier,
    ) {
        Text(
            format.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs),
        )
    }
}

@Composable
fun RatingPill(label: String, value: String, color: Color, sub: String? = null, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = cinediscCardBorder(),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xxs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(CinediscSpacing.sm).clip(CircleShape).background(color))
                Spacer(Modifier.size(CinediscSpacing.optical))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold)
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

fun metacriticColor(score: Int) = when {
    score >= 61 -> RatingColors.metacriticGood
    score >= 40 -> RatingColors.metacriticMixed
    else -> RatingColors.metacriticBad
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(CinediscSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(CinediscSpacing.lg))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(CinediscSpacing.sm))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(CinediscSpacing.xl))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

object Fmt {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault())

    fun date(ms: Long?): String = ms?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(dateFormatter)
    } ?: ""

    fun dateTime(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateTimeFormatter)

    fun money(v: Double?, currency: String): String = v?.let {
        currency + NumberFormat.getNumberInstance().apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(it)
    } ?: ""

    fun runtime(min: Int?): String = when {
        min == null || min <= 0 -> ""
        min < 60 -> "${min}m"
        else -> "${min / 60}h ${min % 60}m"
    }
}
