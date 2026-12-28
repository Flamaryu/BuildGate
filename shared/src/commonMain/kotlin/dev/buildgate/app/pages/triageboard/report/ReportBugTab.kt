package dev.buildgate.app.pages.triageboard.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackUiState
import dev.buildgate.app.features.submitfeedback.SubmitFeedbackViewModel
import dev.buildgate.app.pages.triageboard.issues.FeedbackComposerSection
import dev.buildgate.app.resources.*

@Composable
internal fun ReportBugTabContent(
    isSignedIn: Boolean,
    submitViewModel: SubmitFeedbackViewModel,
    submitState: SubmitFeedbackUiState,
    testerId: String,
    testerUsername: String,
    onNavigateToAccount: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isSignedIn) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Sign In to Report a Bug",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sign in so your bug report earns +25⚡ Bounty Karma when the developer accepts it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onNavigateToAccount, shape = RoundedCornerShape(12.dp)) {
                        Text("Go to Account & Sign In")
                    }
                }
            }
        } else {
            FeedbackComposerSection(
                submitViewModel = submitViewModel,
                submitState = submitState,
                onSubmit = { submitViewModel.submit(testerId, testerUsername) }
            )
        }
    }
}
