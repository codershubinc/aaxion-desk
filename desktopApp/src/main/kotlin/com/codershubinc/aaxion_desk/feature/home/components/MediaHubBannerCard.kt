package com.codershubinc.aaxion_desk.feature.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codershubinc.aaxion_desk.ui.designsystem.pointerHand
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusCard
import com.codershubinc.aaxion_desk.ui.theme.CornerRadiusPill
import com.codershubinc.aaxion_desk.ui.theme.GlassHairline
import com.codershubinc.aaxion_desk.ui.theme.ModernSans
import com.codershubinc.aaxion_desk.ui.theme.Surface1
import com.codershubinc.aaxion_desk.ui.theme.TextPrimary
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary

@Composable
fun MediaHubBannerCard(
    isConfigured: Boolean,
    onOpenMediaHub: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(CornerRadiusCard)
    val bgBrush = Brush.horizontalGradient(
        colors = listOf(
            AccentAmber.copy(alpha = 0.14f),
            AccentViolet.copy(alpha = 0.12f),
            Surface1.copy(alpha = 0.96f)
        )
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(bgBrush)
            .border(1.dp, GlassHairline, cardShape)
            .pointerHand()
            .clickable(onClick = if (isConfigured) onOpenMediaHub else onOpenSettings)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(CornerRadiusPill))
                .background(AccentAmber.copy(alpha = 0.18f))
                .border(0.8.dp, AccentAmber.copy(alpha = 0.45f), RoundedCornerShape(CornerRadiusPill)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MovieFilter,
                contentDescription = "Movies & Series Hub",
                tint = AccentAmber,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Movies & Series Hub",
                    color = TextPrimary,
                    fontSize = 14.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "by Watch Library",
                    color = AccentAmber,
                    fontSize = 10.5.sp,
                    fontFamily = ModernSans,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isConfigured) {
                    "Browse indexed movies, series, ratings & synopses"
                } else {
                    "Connect your Watch Library key in Settings to browse & auto-scrobble"
                },
                color = TextSecondary,
                fontSize = 12.sp,
                fontFamily = ModernSans
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(CornerRadiusPill))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (isConfigured) "Browse" else "Configure",
                color = TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
