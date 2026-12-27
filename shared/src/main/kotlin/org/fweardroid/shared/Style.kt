package org.fweardroid.shared

import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import org.fweardroid.core.*
import org.fweardroid.shared.R.string as S
import java.text.DateFormat
import java.util.Date

val Forest = Color(0xFF143D34)
val Lime = Color(0xFFC5F58B)
val Mint = Color(0xFFACEAD3)

private val Light = lightColorScheme(
    primary = Color(0xFF116B55), onPrimary = Color.White,
    primaryContainer = Color(0xFFBAEFDD), onPrimaryContainer = Color(0xFF093E30),
    secondary = Color(0xFF3B6559), onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8EFE0), onSecondaryContainer = Color(0xFF133B32),
    tertiary = Color(0xFF516D20), tertiaryContainer = Color(0xFFE0F3BA), onTertiaryContainer = Color(0xFF2C4700),
    background = Color(0xFFF9FBF8), onBackground = Color(0xFF161E1A),
    surface = Color(0xFFF9FBF8), onSurface = Color(0xFF161E1A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F6F2),
    surfaceContainer = Color(0xFFECF1ED), surfaceContainerHigh = Color(0xFFE6ECE8),
    surfaceContainerHighest = Color(0xFFDDE7E2), surfaceVariant = Color(0xFFE1E9E4),
    onSurfaceVariant = Color(0xFF4A5C54), outline = Color(0xFF73857B), outlineVariant = Color(0xFFCFDAD4),
    inverseSurface = Forest, inverseOnSurface = Color.White
)
val Night = darkColorScheme(
    primary = Mint, onPrimary = Color(0xFF062C21),
    primaryContainer = Color(0xFF164C40), onPrimaryContainer = Color(0xFFC8F6E5),
    secondary = Color(0xFFABDBCA), onSecondary = Color(0xFF052C24),
    secondaryContainer = Color(0xFF234D43), onSecondaryContainer = Color(0xFFD2F7EB),
    tertiary = Lime, tertiaryContainer = Color(0xFF364E1A), onTertiaryContainer = Lime,
    background = Color(0xFF0D1311), onBackground = Color(0xFFECF3EF),
    surface = Color(0xFF0D1311), onSurface = Color(0xFFECF3EF),
    surfaceContainerLowest = Color(0xFF090F0D), surfaceContainerLow = Color(0xFF131A17),
    surfaceContainer = Color(0xFF1B2420), surfaceContainerHigh = Color(0xFF232F2A),
    surfaceContainerHighest = Color(0xFF303D37), surfaceVariant = Color(0xFF25322C),
    onSurfaceVariant = Color(0xFFB5C6BE), outline = Color(0xFF8DA095), outlineVariant = Color(0xFF35463D)
)
val colors @Composable get() = MaterialTheme.colorScheme

@Composable fun NexoTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Night else Light,
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp)), content = content)
}

val Platform.icon: ImageVector get() = if (this == Platform.WEAR) Icons.Rounded.Watch else Icons.Rounded.Tv
fun shortDate(value: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(value))
fun shortTime(value: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(value))
@Composable fun bytes(value: Long) = Formatter.formatShortFileSize(LocalContext.current, value)
@Composable fun Transfer.text() = t(stage.label()) + item.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()

// A device switch is already labelled. Keep the public version visible in that case.
// For regular updates use codes when matching names would hide a version change.
private fun versionLabel(before: Installed?, name: String, code: Long, dedicated: Boolean): String {
    val next = name.ifBlank { code.toString() }
    if (before == null || before.code >= code) return next.ltr()
    val previous = before.version.ifBlank { before.code.toString() }
    if (previous == next && dedicated && before.dedicated == false) return next.ltr()
    return (if (previous == next) "${before.code} → $code" else "$previous → $next").ltr()
}

fun Listing.versionLabel() = versionLabel(installed, release.version, release.code, variant != null)
fun Archive.versionLabel(device: Device) =
    versionLabel(device.installed.firstOrNull { it.id == app.id }, app.version, app.code, dedicated)
@Composable fun Listing.info() = versionLabel() + "   ·   " + bytes(release.file.bytes)

@Composable fun Listing.actionLabel() = when {
    changesVariant -> t(S.use_variant, checkNotNull(variant).label)
    canReinstall -> t(S.reinstall_variant, checkNotNull(variant).label)
    hasUpdate -> t(S.update)
    else -> t(S.install)
}

/** Leave outstanding requests visible. A completed transfer is a temporary notification. */
@Composable fun Receipt?.visibleNotice(): Receipt? {
    val event = this ?: return null
    if (outcome == Outcome.INSTALLING || outcome == Outcome.REVIEW) return event
    val duration = 10 * 60_000L
    val left = (duration - (System.currentTimeMillis() - time)).coerceIn(0L, duration)
    var visible by remember(event) { mutableStateOf(left > 0) }
    if (visible) LaunchedEffect(event) {
        delay(left)
        visible = false
    }
    return event.takeIf { visible }
}

@Composable fun Mark(size: Dp = 38.dp) {
    Icon(painterResource(R.drawable.brand), null, Modifier.size(size).background(Forest, CircleShape), tint = Color.Unspecified)
}

@Composable fun AppIcon(row: Listing?, size: Dp = 54.dp, name: String = "") {
    val title = row?.app?.name ?: name
    val shades = listOf(0xFFD6DFFC, 0xFFE0D7FC, 0xFFFFDECA, 0xFFC9EDDC, 0xFFE1F4C4, 0xFFCCECFF)
    val color = Color(shades[Math.floorMod(title.hashCode(), shades.size)])
    val model = if (row != null) verifiedImage(row.repo, row.app.icon) else null
    var loaded by remember(model) { mutableStateOf(false) }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.26f)), contentAlignment = Alignment.Center) {
        if (!loaded) {
            Box(Modifier.fillMaxSize().background(color), contentAlignment = Alignment.Center) {
                if (row?.app?.id == "fi.nikosavola.immichwear") {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Color.White)
                        val petals = listOf(0xFFEA5265, 0xFFFAAC49, 0xFF82C85B, 0xFF28B8B8, 0xFF638BEA, 0xFFA36AD4)
                        petals.forEachIndexed { index, c ->
                            rotate(60f * index) {
                                drawRoundRect(Color(c), Offset(size.toPx() * .394f, size.toPx() * .1f),
                                    Size(size.toPx() * .212f, size.toPx() * .345f), CornerRadius(size.toPx() * .11f))
                            }
                        }
                    }
                } else Text(title.take(1).uppercase(), color = Forest, fontSize = (size.value * .46).sp,
                    fontWeight = FontWeight.SemiBold)
            }
        }
        if (model != null) AsyncImage(model, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit, onSuccess = { loaded = true })
    }
}

@Composable fun StatusDot(online: Boolean) {
    Box(Modifier.size(9.dp).background(if (online) Color(0xFF47B78A) else colors.outline, CircleShape))
}

@Composable fun ProgressLine(value: Transfer) {
    val fraction = value.fraction
    val modifier = Modifier.fillMaxWidth().height(3.dp)
    if (fraction == null) LinearProgressIndicator(modifier)
    else LinearProgressIndicator({ fraction }, modifier)
}

@Composable fun SmallText(text: String, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.primary)
}

@Composable fun ProblemDialog(issue: Issue?, onClose: () -> Unit) {
    if (issue != null) AlertDialog(onDismissRequest = onClose,
        icon = { Icon(Icons.Rounded.Info, null) },
        text = { Text(t(issue.label()), style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClick = onClose) { Text(t(S.close)) } })
}

@Composable fun DeviceArt(modifier: Modifier) {
    Canvas(modifier) {
        val scale = minOf(size.width / 168f, size.height / 144f)
        translate((size.width - 168 * scale) / 2, (size.height - 144 * scale) / 2) {
            scale(scale, scale, Offset.Zero) {
                fun box(color: Color, x: Float, y: Float, w: Float, h: Float, radius: Float) =
                    drawRoundRect(color, Offset(x,y), Size(w,h), CornerRadius(radius))
                val dark = Color(0xFF173731)
                val teal = Color(0xFF498B73)
                val soft = Color(0xFF8FD4B9)
                drawCircle(soft.copy(alpha = .14f), 67f, Offset(90f, 73f))
                drawCircle(soft.copy(alpha = .28f), 54f, Offset(90f, 73f), style = Stroke(1.2f))
                drawOval(Color.Black.copy(.14f), Offset(12f,114f), Size(140f,13f))
                rotate(-6f, Offset(93f,70f)) {
                    drawLine(soft, Offset(76f,87f), Offset(63f,106f), 5f, StrokeCap.Round)
                    drawLine(soft, Offset(121f,87f), Offset(132f,106f), 5f, StrokeCap.Round)
                    box(dark,39f,26f,116f,72f,10f)
                    box(soft,37f,23f,116f,72f,10f)
                    box(dark,41f,27f,108f,63f,7f)
                    clipRect(43f,28f,147f,89f) {
                        drawCircle(Color(0xFF25594A),57f,Offset(84f,98f))
                        drawCircle(teal,43f,Offset(124f,109f))
                    }
                    drawCircle(Lime,12f,Offset(119f,47f))
                    for (i in 0..2) box(if (i == 0) Lime else Mint, 67f + i*16, 71f, 12f, 10f, 3f)
                }
                rotate(12f, Offset(45f,89f)) {
                    box(dark,24f,43f,42f,92f,14f)
                    box(Lime,28f,42f,34f,93f,12f)
                    box(soft,72f,82f,9f,15f,3.8f)
                    drawCircle(dark,35f,Offset(45f,89f))
                    drawCircle(Mint,32f,Offset(45f,88f))
                    drawCircle(Forest,28f,Offset(45f,88f))
                    drawArc(teal,0f,360f,false,Offset(24f,67f),Size(42f,42f), style=Stroke(3f))
                    drawArc(Lime,-90f,234f,false,Offset(24f,67f),Size(42f,42f), style=Stroke(3f,cap=StrokeCap.Round))
                    drawLine(Color.White, Offset(45f,78f),Offset(45f,96f),4f,StrokeCap.Round)
                    drawLine(Color.White, Offset(38f,89f),Offset(45f,96f),4f,StrokeCap.Round)
                    drawLine(Color.White, Offset(52f,89f),Offset(45f,96f),4f,StrokeCap.Round)
                }
                fun star(x: Float, y: Float,r: Float) {
                    drawPath(Path().apply {
                        moveTo(x,y-r)
                        quadraticTo(x,y,x+r,y)
                        quadraticTo(x,y,x,y+r)
                        quadraticTo(x,y,x-r,y)
                        quadraticTo(x,y,x,y-r)
                    },Lime)
                }
                star(23f,28f,10f)
                star(148f,107f,7f)
                star(34f,15f,4f)
            }
        }
    }
}
