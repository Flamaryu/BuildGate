package dev.buildgate.app.pages.profile.sections

import dev.buildgate.app.pages.profile.model.ProfileSide
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.pages.profile.model.defaultProfileSide
import dev.buildgate.app.pages.profile.model.profileSides

/** The sections on screen, in order, and the state they read. */
data class ProfileLayout(val state: ProfileUiState, val sections: List<ProfileSection>)

/**
 * Works out what to show from whichever [sections] are on the page. Everything that depends on
 * more than one section is settled here, so any of them can be added, moved or removed alone.
 */
fun layoutProfile(sections: List<ProfileSection>, base: ProfileUiState, chosenSide: ProfileSide?): ProfileLayout {
    val appCount = base.allApps.size
    val available = profileSides(appCount, base.testerRecord, base.isOwner)
    // A side with no sections of its own gets no tab.
    val sides = available
        .filter { side -> sections.any { it.side == side && it.isVisible(base) } }
        .ifEmpty { available }
    val preferred = chosenSide ?: defaultProfileSide(appCount, base.profile.bugsTriagedCount, base.testerRecord)
    val sided = base.copy(sides = sides, side = preferred.takeIf { it in sides } ?: sides.first())

    // Without the tabs there is no way to switch, so both sides show, one after the other.
    val sidesOnScreen = if (ProfileSideTabsSection in sections) listOf(sided.side) else sides
    val onScreen = sections.filter { (it.side == null || it.side in sidesOnScreen) && it.isVisible(sided) }

    val state = sided.copy(highlightedAppRefs = onScreen.flatMap { it.highlightedAppRefs(sided) }.toSet())
    return ProfileLayout(state, onScreen.filter { it.isVisible(state) })
}
