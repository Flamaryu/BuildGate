package dev.buildgate.app.entities.feedbackitem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgTag
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

@Composable
fun FeedbackItemCard(
    item: FeedbackItem,
    onUpvoteClick: () -> Unit,
    onCardClick: () -> Unit,
    onAuthorClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bgColors = LocalBgColors.current
    BgCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
        onClick = onCardClick
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryTag(category = item.category)
                    if (item.bountyAwarded) {
                        BgTag(
                            text = "+25⚡",
                            containerColor = bgColors.todayContainer,
                            contentColor = bgColors.onTodayContainer
                        )
                    }
                }
                StatusTag(status = item.status)
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (!item.screenshotUrl.isNullOrBlank() || !item.videoClipUrl.isNullOrBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!item.screenshotUrl.isNullOrBlank()) {
                        MediaBadge(label = stringResource(Res.string.card_fb_screenshot_attached))
                    }
                    if (!item.videoClipUrl.isNullOrBlank()) {
                        val secs = ((item.mediaDurationMs ?: 15000) / 1000).coerceAtLeast(1)
                        MediaBadge(label = stringResource(Res.string.card_fb_clip_attached, secs))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "@${item.authorUsername}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = if (onAuthorClick != null && item.authorUsername.isNotBlank()) {
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onAuthorClick(item.authorUsername) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        } else Modifier
                    )
                    Text(
                        text = "• ${item.deviceMetadata.model} • ${item.buildVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                BgTag(
                    text = if (item.hasUserUpvoted) "▲ ${item.upvotes} ✓" else "▲ ${item.upvotes}",
                    containerColor = if (item.hasUserUpvoted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (item.hasUserUpvoted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    onClick = onUpvoteClick
                )
            }
        }
    }
}

@Composable
private fun MediaBadge(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
fun CategoryTag(category: FeedbackCategory) {
    val bgColors = LocalBgColors.current
    val (label, bg, fg) = when (category) {
        FeedbackCategory.BUG -> Triple(stringResource(Res.string.card_fb_cat_bug), bgColors.problemContainer, bgColors.onProblemContainer)
        FeedbackCategory.UX_FRICTION -> Triple(stringResource(Res.string.card_fb_cat_ux), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        FeedbackCategory.IDEA -> Triple(stringResource(Res.string.card_fb_cat_idea), bgColors.doneContainer, bgColors.done)
    }

    BgTag(text = label, containerColor = bg, contentColor = fg)
}

@Composable
fun StatusTag(status: FeedbackStatus) {
    val bgColors = LocalBgColors.current
    val (label, bg, fg) = when (status) {
        FeedbackStatus.OPEN -> Triple(stringResource(Res.string.card_fb_status_open), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        FeedbackStatus.IN_PROGRESS -> Triple(stringResource(Res.string.card_fb_status_in_progress), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
        FeedbackStatus.FIXED -> Triple(stringResource(Res.string.card_fb_status_fixed), bgColors.doneContainer, bgColors.done)
        FeedbackStatus.WONT_FIX -> Triple(stringResource(Res.string.card_fb_status_wont_fix), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        FeedbackStatus.SPAM -> Triple(stringResource(Res.string.card_fb_status_spam), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
    }

    BgTag(text = label, containerColor = bg, contentColor = fg)
}
