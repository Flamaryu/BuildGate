package dev.buildgate.app.widgets.kanban

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.feedbackitem.ui.FeedbackItemCard
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.hub_btn_fixed
import dev.buildgate.app.resources.hub_btn_confirm
import dev.buildgate.app.resources.hub_btn_reopen
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.BgStage
import dev.buildgate.app.shared.designsystem.BgStageLabel
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

@Composable
fun TriageKanbanBoard(
    items: List<FeedbackItem>,
    canTriage: Boolean,
    onStatusChange: (String, FeedbackStatus) -> Unit,
    onUpvote: (String) -> Unit,
    onItemSelect: (FeedbackItem) -> Unit,
    onAuthorClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val openItems = items.filter { it.status == FeedbackStatus.OPEN }
    val inProgressItems = items.filter { it.status == FeedbackStatus.IN_PROGRESS }
    val fixedItems = items.filter { it.status == FeedbackStatus.FIXED }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        KanbanColumn(
            stage = BgStage.FOUND,
            items = openItems,
            canTriage = canTriage,
            targetStatus = FeedbackStatus.IN_PROGRESS,
            actionLabel = stringResource(Res.string.hub_btn_confirm),
            onStatusChange = onStatusChange,
            onUpvote = onUpvote,
            onItemSelect = onItemSelect,
            onAuthorClick = onAuthorClick,
            modifier = Modifier.weight(1f)
        )

        KanbanColumn(
            stage = BgStage.CONFIRMED,
            items = inProgressItems,
            canTriage = canTriage,
            targetStatus = FeedbackStatus.FIXED,
            actionLabel = stringResource(Res.string.hub_btn_fixed),
            onStatusChange = onStatusChange,
            onUpvote = onUpvote,
            onItemSelect = onItemSelect,
            onAuthorClick = onAuthorClick,
            modifier = Modifier.weight(1f)
        )

        KanbanColumn(
            stage = BgStage.FIXED,
            items = fixedItems,
            canTriage = canTriage,
            targetStatus = FeedbackStatus.OPEN,
            actionLabel = stringResource(Res.string.hub_btn_reopen),
            onStatusChange = onStatusChange,
            onUpvote = onUpvote,
            onItemSelect = onItemSelect,
            onAuthorClick = onAuthorClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun KanbanColumn(
    stage: BgStage,
    items: List<FeedbackItem>,
    canTriage: Boolean,
    targetStatus: FeedbackStatus,
    actionLabel: String,
    onStatusChange: (String, FeedbackStatus) -> Unit,
    onUpvote: (String) -> Unit,
    onItemSelect: (FeedbackItem) -> Unit,
    onAuthorClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(BgRadius.panelShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BgRadius.controlShape)
                .background(stage.color)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompositionLocalProvider(LocalContentColor provides LocalBgColors.current.onDone) {
                BgStageLabel(stage, Modifier.weight(1f))
                Text(items.size.toString(), style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(items) { item ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FeedbackItemCard(
                        item = item,
                        onUpvoteClick = { onUpvote(item.id) },
                        onCardClick = { onItemSelect(item) },
                        onAuthorClick = onAuthorClick
                    )

                    if (canTriage) {
                        BgButton(
                            text = actionLabel,
                            onClick = { onStatusChange(item.id, targetStatus) },
                            modifier = Modifier.fillMaxWidth(),
                            style = BgButtonStyle.SECONDARY
                        )
                    }
                }
            }
        }
    }
}
