package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.network.buildImageViewUrl
import com.codershubinc.aaxion_desk.core.network.buildThumbUrl
import com.codershubinc.aaxion_desk.core.util.text.StringFormatters
import com.codershubinc.aaxion_desk.ui.components.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.components.RemoteImage
import com.codershubinc.aaxion_desk.ui.components.FileIconBadge
import com.codershubinc.aaxion_desk.ui.components.FileVisualIcon
import com.codershubinc.aaxion_desk.ui.components.resolveFileStyle
import com.codershubinc.aaxion_desk.ui.components.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionBorderLight
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusMedium
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface2
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusBadgeMedium

@Composable
fun FileListItem(
    file: FileItem,
    baseUrl: String,
    token: String,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    isMenuOpen: Boolean = false,
    doubleClickToOpen: Boolean = true,
    onOpen: () -> Unit,
    onSelectSingle: () -> Unit = {},
    onToggleSelect: () -> Unit = {},
    onRangeSelect: () -> Unit = {},
    onHoverChanged: (Boolean) -> Unit = {},
    onBoundsChanged: (Rect?) -> Unit = {},
    onOpenMenu: () -> Unit,
    menuContent: @Composable () -> Unit = {}
) {
    val accent = AaxionTheme.accent
    val fileStyle = resolveFileStyle(file)
    val hoverInteraction = remember { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()

    LaunchedEffect(isHovered) {
        onHoverChanged(isHovered)
    }
    DisposableEffect(file.rawPath) {
        onDispose {
            onHoverChanged(false)
            onBoundsChanged(null)
        }
    }

    ActionSectionCard(
        modifier = Modifier
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .hoverable(interactionSource = hoverInteraction)
            .background(
                color = if (isSelected) accent.copy(alpha = 0.12f) else Color.Transparent,
                shape = RoundedCornerShape(CornerRadiusMedium)
            )
            .border(
                width = when {
                    isSelected -> 1.25.dp
                    isHovered -> 1.dp
                    else -> 0.dp
                },
                color = when {
                    isSelected -> accent.copy(alpha = 0.78f)
                    isHovered -> AaxionBorderLight
                    else -> Color.Transparent
                },
                shape = RoundedCornerShape(CornerRadiusMedium)
            )
            .driveItemPointerAndClick(
                itemKey = file.rawPath,
                doubleClickToOpen = doubleClickToOpen,
                isSelectionMode = isSelectionMode,
                onOpen = onOpen,
                onSelectSingle = onSelectSingle,
                onToggleSelect = onToggleSelect,
                onRangeSelect = onRangeSelect,
                onOpenMenu = onOpenMenu
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(38.dp)) {
                if (file.isImage) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(CornerRadiusBadgeMedium))
                            .background(Surface2)
                            .border(0.8.dp, GlassHairline, RoundedCornerShape(CornerRadiusBadgeMedium))
                    ) {
                        RemoteImage(
                            url = if (file.extension == "svg") file.buildImageViewUrl(baseUrl, token) else file.buildThumbUrl(baseUrl, token),
                            contentDescription = file.name,
                            svgMaxSizePx = 160,
                            modifier = Modifier.fillMaxSize(),
                            placeholder = { FileVisualIcon(fileStyle = fileStyle, iconSize = 20.dp) }
                        )
                    }
                } else {
                    FileIconBadge(fileStyle = fileStyle, size = 38.dp, iconSize = 20.dp)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis
                )
                val meta = if (file.isDir) "Directory" else "${StringFormatters.formatFileSize(file.size)} • ${file.extension.uppercase().ifBlank { "FILE" }}"
                Text(meta, color = TextSecondary, fontSize = 11.sp, fontFamily = JetBrainsMono)
            }

            Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                if (isHovered || isMenuOpen) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .pointerHand()
                            .clickable(onClick = onOpenMenu),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Actions", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
                menuContent()
            }
        }
    }
}
