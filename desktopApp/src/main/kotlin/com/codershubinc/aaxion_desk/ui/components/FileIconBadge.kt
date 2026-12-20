package com.codershubinc.aaxion_desk.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codershubinc.aaxion_desk.ui.components.FileVisualStyle
import com.codershubinc.aaxion_desk.ui.components.computeFileStyle
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.IconPackTheme
import com.codershubinc.aaxion_desk.ui.components.RemoteSvgIcon
import com.codershubinc.aaxion_desk.ui.theme.FileIconBadgeDark
import com.codershubinc.aaxion_desk.ui.theme.LocalAccentColor
import com.codershubinc.aaxion_desk.ui.theme.LocalIconPack

@Composable
fun resolveFileStyle(
    file: FileItem,
    accentColor: Color = LocalAccentColor.current,
    iconPack: IconPackTheme = LocalIconPack.current
): FileVisualStyle {
    return remember(file.rawPath, file.isDir, accentColor, iconPack) {
        computeFileStyle(file, accentColor, iconPack)
    }
}

@Composable
fun FileVisualIcon(
    fileStyle: FileVisualStyle,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    if (fileStyle.isFolder && fileStyle.folderEmblem != null) {
        val currentIconPack = LocalIconPack.current
        val emblemSize = if (currentIconPack == IconPackTheme.OUTLINE) iconSize * 0.38f else iconSize * 0.44f
        val emblemOffsetY = iconSize * 0.08f
        val emblemColor = when (currentIconPack) {
            IconPackTheme.OUTLINE -> fileStyle.tint
            else -> FileIconBadgeDark.copy(alpha = 0.88f)
        }

        Box(
            modifier = modifier.size(iconSize),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fileStyle.icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = fileStyle.tint
            )
            Icon(
                imageVector = fileStyle.folderEmblem,
                contentDescription = null,
                modifier = Modifier
                    .size(emblemSize)
                    .offset(y = emblemOffsetY),
                tint = emblemColor
            )
        }
    } else if (!fileStyle.deviconUrl.isNullOrBlank()) {
        RemoteSvgIcon(
            url = fileStyle.deviconUrl,
            contentDescription = null,
            modifier = modifier.size(iconSize),
            fallback = {
                Icon(
                    imageVector = fileStyle.icon,
                    contentDescription = null,
                    modifier = modifier.size(iconSize),
                    tint = fileStyle.tint
                )
            }
        )
    } else {
        Icon(
            imageVector = fileStyle.icon,
            contentDescription = null,
            modifier = modifier.size(iconSize),
            tint = fileStyle.tint
        )
    }
}

@Composable
fun FileIconBadge(
    fileStyle: FileVisualStyle,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 10.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(fileStyle.containerBrush)
            .border(0.8.dp, fileStyle.tint.copy(alpha = 0.35f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        FileVisualIcon(fileStyle = fileStyle, iconSize = iconSize)
    }
}
