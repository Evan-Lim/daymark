package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BADGE_ADMIN
import com.example.data.BADGE_OWNER
import com.example.ui.theme.LocalIsDarkFocusTheme
import com.example.ui.theme.OwnerAmberContainerDark
import com.example.ui.theme.OwnerAmberContainerLight
import com.example.ui.theme.OwnerAmberDark
import com.example.ui.theme.OwnerAmberLight

@Composable
fun roleAccentColor(badge: String): Color? {
    val isDark = LocalIsDarkFocusTheme.current
    return when (badge) {
        BADGE_OWNER -> if (isDark) OwnerAmberDark else OwnerAmberLight
        BADGE_ADMIN -> MaterialTheme.colorScheme.primary
        else -> null
    }
}

@Composable
fun roleContainerColor(badge: String): Color? {
    val isDark = LocalIsDarkFocusTheme.current
    return when (badge) {
        BADGE_OWNER -> if (isDark) OwnerAmberContainerDark else OwnerAmberContainerLight
        BADGE_ADMIN -> MaterialTheme.colorScheme.primaryContainer
        else -> null
    }
}

/**
 * Ultra-minimal symbol-only role marker:
 * - Owner: subtle warm amber diamond/star glyph
 * - Admin: subtle sage shield glyph
 * Renders nothing for regular members.
 */
@Composable
fun RoleSymbolBadge(
    badge: String,
    modifier: Modifier = Modifier
) {
    val accent = roleAccentColor(badge) ?: return
    val container = roleContainerColor(badge) ?: return
    val icon = if (badge == BADGE_OWNER) Icons.Rounded.AutoAwesome else Icons.Rounded.VerifiedUser
    val desc = stringResource(
        if (badge == BADGE_OWNER) R.string.teams_badge_owner_desc else R.string.teams_badge_admin_desc
    )

    Box(
        modifier = modifier
            .size(18.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = accent,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
fun MemberAvatar(
    photoUrl: String?,
    initial: String,
    badge: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val ringColor = roleAccentColor(badge)
    val bg = roleContainerColor(badge) ?: MaterialTheme.colorScheme.primaryContainer
    val fg = ringColor ?: MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (ringColor != null) {
                    Modifier.border(1.25.dp, ringColor, CircleShape)
                } else {
                    Modifier.border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                }
            )
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = initial,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            Text(
                text = initial,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}
