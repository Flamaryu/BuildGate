package dev.buildgate.app.pages.triageboard.overview

import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.shared.designsystem.BgStage

val FeedbackStatus.stage: BgStage?
    get() = when (this) {
        FeedbackStatus.OPEN -> BgStage.FOUND
        FeedbackStatus.IN_PROGRESS -> BgStage.CONFIRMED
        FeedbackStatus.FIXED -> BgStage.FIXED
        FeedbackStatus.WONT_FIX, FeedbackStatus.SPAM -> null
    }

/** Everything the developer still has to act on: new reports first, bugs before ideas, most agreed-with first. */
fun workQueue(items: List<FeedbackItem>): List<FeedbackItem> = items
    .filter { it.status == FeedbackStatus.OPEN || it.status == FeedbackStatus.IN_PROGRESS }
    .sortedWith(
        compareBy<FeedbackItem> { it.status }
            .thenBy { it.category }
            .thenByDescending { it.upvotes }
            .thenBy { it.createdAtIso }
    )

/** Bugs the developer agreed are real and has not fixed yet. These hold the gate open. */
fun unfixedBugs(items: List<FeedbackItem>): Int =
    items.count { it.category == FeedbackCategory.BUG && it.status == FeedbackStatus.IN_PROGRESS }
