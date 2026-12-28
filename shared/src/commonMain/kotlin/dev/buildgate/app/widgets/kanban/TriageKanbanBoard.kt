package dev.buildgate.app.widgets.kanban

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.entities.feedbackitem.ui.FeedbackItemCard
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.kanban_action_mark_fixed
import dev.buildgate.app.resources.kanban_action_move_progress
import dev.buildgate.app.resources.kanban_action_reopen
import dev.buildgate.app.resources.kanban_col_fixed
import dev.buildgate.app.resources.kanban_col_in_progress
import dev.buildgate.app.resources.kanban_col_open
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
            title = stringResource(Res.string.kanban_col_open, openItems.size),
            items = openItems,
            canTriage = canTriage,
            targetStatus = FeedbackStatus.IN_PROGRESS,
            actionLabel = stringResource(Res.string.kanban_action_move_progress),
            onStatusChange = onStatusChange,
            onUpvote = onUpvote,
            onItemSelect = onItemSelect,
            onAuthorClick = onAuthorClick,
            modifier = Modifier.weight(1f)
        )

        KanbanColumn(
            title = stringResource(Res.string.kanban_col_in_progress, inProgressItems.size),
            items = inProgressItems,
            canTriage = canTriage,
            targetStatus = FeedbackStatus.FIXED,
            actionLabel = stringResource(Res.string.kanban_action_mark_fixed),
            onStatusChange = onStatusChange,
            onUpvote = onUpvote,
            onItemSelect = onItemSelect,
            onAuthorClick = onAuthorClick,
            modifier = Modifier.weight(1f)
        )

        KanbanColumn(
            title = stringResource(Res.string.kanban_col_fixed, fixedItems.size),
            items = fixedItems,
            canTriage = canTriage,
            targetStatus = FeedbackStatus.OPEN,
            actionLabel = stringResource(Res.string.kanban_action_reopen),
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
    title: String,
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
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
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
                        Button(
                            onClick = { onStatusChange(item.id, targetStatus) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Text(actionLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
