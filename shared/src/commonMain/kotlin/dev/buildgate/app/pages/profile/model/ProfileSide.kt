package dev.buildgate.app.pages.profile.model

import dev.buildgate.app.entities.testerprofile.model.TesterRecord

/** The two halves of a profile: what someone builds, and what they do for other people's apps. */
enum class ProfileSide { DEVELOPER, TESTER }

/** Sides worth showing. Owners always get the developer side, since that is where they add apps. */
fun profileSides(appCount: Int, record: TesterRecord?, isOwner: Boolean): List<ProfileSide> {
    val hasTested = record != null && !record.isEmpty
    return buildList {
        if (appCount > 0 || isOwner || !hasTested) add(ProfileSide.DEVELOPER)
        if (hasTested) add(ProfileSide.TESTER)
    }
}

/** The side with more going on. A tie opens on the developer side. */
fun defaultProfileSide(appCount: Int, bugsReviewed: Int, record: TesterRecord?): ProfileSide {
    val tested = record?.let { it.appsTested + it.bugsConfirmed } ?: 0
    return if (tested > appCount + bugsReviewed) ProfileSide.TESTER else ProfileSide.DEVELOPER
}
