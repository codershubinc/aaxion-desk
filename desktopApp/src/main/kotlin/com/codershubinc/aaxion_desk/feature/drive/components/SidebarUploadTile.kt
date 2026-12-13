package com.codershubinc.aaxion_desk.feature.drive.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.core.upload.UploadManager
import com.codershubinc.aaxion_desk.core.upload.UploadStatus
import com.codershubinc.aaxion_desk.ui.designsystem.ActionSectionCard
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AaxionDanger
import com.codershubinc.aaxion_desk.ui.theme.AaxionTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.JetBrainsMono
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary

@Composable
fun SidebarUploadTile(
    uploadManager: UploadManager,
    modifier: Modifier = Modifier
) {
    val tasks by uploadManager.tasks.collectAsState()
    val accent = AaxionTheme.accent
    val active = tasks.firstOrNull { it.status == UploadStatus.UPLOADING } ?: tasks.lastOrNull()

    AnimatedVisibility(visible = active != null, modifier = modifier) {
        active?.let { task ->
            ActionSectionCard {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CloudUpload, null, tint = accent, modifier = Modifier.size(14.dp))
                            Text(task.name, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel / Dismiss",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp).pointerHand().clickable {
                                if (task.status == UploadStatus.UPLOADING || task.status == UploadStatus.QUEUED) {
                                    uploadManager.cancelTask(task.id)
                                } else {
                                    uploadManager.clearFinished()
                                }
                            }
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))) {
                        val barColor = when (task.status) {
                            UploadStatus.FAILED -> AaxionDanger
                            UploadStatus.SUCCESS -> AccentEmerald
                            else -> accent
                        }
                        Box(modifier = Modifier.fillMaxWidth(task.progress).fillMaxHeight().clip(CircleShape).background(barColor))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(task.status.name, color = TextSecondary, fontSize = 9.5.sp, fontFamily = JetBrainsMono)
                        Text(
                            if (task.status == UploadStatus.UPLOADING) "${task.progressPercent}% • ${task.formattedSpeed}" else task.formattedSize,
                            color = TextSecondary,
                            fontSize = 9.5.sp,
                            fontFamily = JetBrainsMono
                        )
                    }
                }
            }
        }
    }
}
