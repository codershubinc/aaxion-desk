package com.codershubinc.aaxion_desk.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.ui.components.AaxionCard
import com.codershubinc.aaxion_desk.ui.components.GlassTonalButton
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusModal
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassBrushes
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.SurfaceModalOled
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.TextTertiary
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCompact

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MarkedDirectoryTile(
    path: String,
    mediaType: DirectoryMediaType,
    isAvailable: Boolean?,
    itemCount: Int?,
    onClick: () -> Unit,
    onRemoveClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showUnmarkDialog by remember { mutableStateOf(false) }

    val tileTint = when (mediaType) {
        DirectoryMediaType.MOVIES -> AccentAmber
        DirectoryMediaType.SERIES -> AccentViolet
        else -> AccentEmerald
    }
    val typeBadgeText = when (mediaType) {
        DirectoryMediaType.MOVIES -> "MOVIES"
        DirectoryMediaType.SERIES -> "SERIES"
        else -> "MEDIA"
    }

    val folderName = remember(path) {
        val clean = path.trimEnd('/')
        clean.substringAfterLast('/').ifBlank { "Root" }
    }
    val parentPath = remember(path) {
        val clean = path.trimEnd('/')
        clean.substringBeforeLast('/', "").ifBlank { "/" }
    }

    AaxionCard(
        modifier = modifier
            .height(114.dp)
            .pointerHand()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { if (onRemoveClick != null) showUnmarkDialog = true }
            ),
        accent = tileTint,
        isHighlighted = true,
        cornerRadius = CornerRadiusCard
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(CornerRadiusPill))
                            .background(Surface2)
                            .border(1.dp, tileTint.copy(alpha = 0.35f), RoundedCornerShape(CornerRadiusPill)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (mediaType) {
                                DirectoryMediaType.MOVIES -> Icons.Default.Movie
                                DirectoryMediaType.SERIES -> Icons.Default.Tv
                                else -> Icons.Default.Folder
                            },
                            contentDescription = typeBadgeText,
                            tint = tileTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusCompact))
                            .background(tileTint.copy(alpha = 0.14f))
                            .border(0.5.dp, tileTint.copy(alpha = 0.32f), RoundedCornerShape(CornerRadiusCompact))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = typeBadgeText,
                            color = tileTint,
                            fontSize = 9.sp,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val statusTint = when (isAvailable) {
                        true -> AccentEmerald
                        false -> AaxionDanger
                        null -> TextTertiary
                    }
                    val statusText = when (isAvailable) {
                        true -> if (itemCount != null) "$itemCount items" else "ONLINE"
                        false -> "OFFLINE"
                        null -> "CHECKING"
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornerRadiusCompact))
                            .background(statusTint.copy(alpha = 0.12f))
                            .border(0.5.dp, statusTint.copy(alpha = 0.25f), RoundedCornerShape(CornerRadiusCompact))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(statusTint))
                            Text(statusText, color = statusTint, fontSize = 9.sp, fontFamily = JetBrainsMono)
                        }
                    }

                    if (onRemoveClick != null) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Surface2)
                                .pointerHand()
                                .clickable { showUnmarkDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Unmark directory", tint = TextSecondary, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = folderName,
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontFamily = ModernSans,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = "Open", tint = TextTertiary, modifier = Modifier.size(11.dp))
                }
                Text(
                    text = if (isAvailable == false) "Unmounted or path missing" else parentPath,
                    color = if (isAvailable == false) AaxionDanger else TextSecondary,
                    fontSize = 10.5.sp,
                    fontFamily = JetBrainsMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showUnmarkDialog && onRemoveClick != null) {
        Dialog(onDismissRequest = { showUnmarkDialog = false }) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerRadiusModal))
                    .background(SurfaceModalOled)
                    .border(1.dp, GlassBrushes.modalTopLitBorder(), RoundedCornerShape(CornerRadiusModal))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Unmark Directory", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Remove '$folderName' from your marked directories? This will remove its shortcut from the Home screen.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    GlassTonalButton(text = "Cancel", onClick = { showUnmarkDialog = false })
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassTonalButton(
                        text = "Unmark",
                        accentColor = AaxionDanger,
                        isPrimary = true,
                        onClick = {
                            showUnmarkDialog = false
                            onRemoveClick()
                        }
                    )
                }
            }
        }
    }
}
