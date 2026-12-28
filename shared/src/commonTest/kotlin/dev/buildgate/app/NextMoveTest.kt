package dev.buildgate.app

import dev.buildgate.app.entities.feedbackitem.model.FeedbackCategory
import dev.buildgate.app.entities.feedbackitem.model.FeedbackItem
import dev.buildgate.app.entities.feedbackitem.model.FeedbackStatus
import dev.buildgate.app.pages.triageboard.overview.unfixedBugs
import dev.buildgate.app.pages.triageboard.overview.workQueue
import dev.buildgate.app.shared.platform.DeviceMetadata
import kotlin.test.Test
import kotlin.test.assertEquals

class NextMoveTest {
    private fun item(id: String, status: FeedbackStatus, category: FeedbackCategory = FeedbackCategory.BUG, votes: Int = 0) =
        FeedbackItem(
            id = id, appId = "a", authorId = "u", buildVersion = "1", category = category, status = status,
            title = id, description = "", upvotes = votes,
            deviceMetadata = DeviceMetadata(model = "m", osVersion = "o", screenResolution = "r", aspectRatio = "x", platformName = "p")
        )

    private val items = listOf(
        item("fixed", FeedbackStatus.FIXED),
        item("spam", FeedbackStatus.SPAM),
        item("confirmed", FeedbackStatus.IN_PROGRESS, votes = 9),
        item("idea", FeedbackStatus.OPEN, FeedbackCategory.IDEA, votes = 9),
        item("bug", FeedbackStatus.OPEN),
        item("popularBug", FeedbackStatus.OPEN, votes = 4),
        item("confirmedIdea", FeedbackStatus.IN_PROGRESS, FeedbackCategory.IDEA)
    )

    @Test fun newBugsComeFirstAndClosedOnesAreLeftOut() =
        assertEquals(listOf("popularBug", "bug", "idea", "confirmed", "confirmedIdea"), workQueue(items).map { it.id })

    @Test fun onlyConfirmedBugsLoosenTheGate() = assertEquals(1, unfixedBugs(items))
}
