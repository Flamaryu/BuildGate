package dev.buildgate.app.pages.triageboard.issues

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.resources.*
import dev.buildgate.app.widgets.kanban.TriageKanbanBoard
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopTriageWorkspace(
    currentApp: AppListing,
    items: List<FeedbackItem>,
    selectedItem: FeedbackItem?,
    canTriage: Boolean,
    onStatusChange: (String, FeedbackStatus) -> Unit,
    onUpvote: (String) -> Unit,
    onSelectItem: (FeedbackItem?) -> Unit,
    onOpenMediaUrl: (String) -> Unit,
    onOpenDeveloperProfile: (String) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!canTriage) {
            ReadOnlyNoticeBanner()
        }

        if (items.isEmpty()) {
            EmptyIssuesCard(currentApp.title)
        } else {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TriageKanbanBoard(
                    items = items,
                    canTriage = canTriage,
                    onStatusChange = onStatusChange,
                    onUpvote = onUpvote,
                    onItemSelect = { onSelectItem(it) },
                    onAuthorClick = onOpenDeveloperProfile,
                    modifier = Modifier.weight(1f)
                )

                if (selectedItem != null) {
                    Surface(
                        modifier = Modifier
                            .width(360.dp)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SelectedFeedbackDetailContent(
                                item = selectedItem,
                                canTriage = canTriage,
                                onOpenMediaUrl = onOpenMediaUrl,
                                onStatusChange = { status -> onStatusChange(selectedItem.id, status) },
                                onClose = { onSelectItem(null) },
                                onOpenDeveloperProfile = onOpenDeveloperProfile
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReadOnlyNoticeBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(Res.string.triage_readonly_banner),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun EmptyIssuesCard(appTitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.triage_empty_issues_title, appTitle),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(Res.string.triage_empty_issues_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
