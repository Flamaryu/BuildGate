package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.PortfolioSecondaryButton
import dev.buildgate.app.pages.profile.components.PortfolioStatusBadge
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.pages.profile.playstats.PlayStoreStats
import dev.buildgate.app.pages.profile.playstats.PlayStoreStatsRow
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_btn_add_showcase
import dev.buildgate.app.resources.profile_empty_live
import dev.buildgate.app.resources.profile_empty_showcase
import dev.buildgate.app.resources.profile_empty_showcase_owner
import dev.buildgate.app.resources.profile_empty_testing
import dev.buildgate.app.resources.profile_section_apps
import dev.buildgate.app.resources.profile_tab_live_short
import dev.buildgate.app.resources.profile_tab_more_short
import dev.buildgate.app.resources.profile_tab_testing_short
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.stringResource

/**
 * Portfolio apps grid with a sleek segmented switcher (`Live · Testing · More`)
 * and responsive 2-column (mobile) / 3-column (desktop) app tiles.
 */
object ProfilePortfolioSection : ProfileSection {
    override val key: String = "portfolio_grid"

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        var selectedKind by remember(state.profile.id) {
            mutableStateOf(defaultTabFor(state))
        }

        // Re-pick default tab once apps finish loading if initial selection is empty
        LaunchedEffect(state.liveApps.size, state.testingApps.size, state.externalApps.size) {
            val currentList = appsFor(state, selectedKind)
            if (currentList.isEmpty() && state.allApps.isNotEmpty()) {
                selectedKind = defaultTabFor(state)
            }
        }

        val currentApps = appsFor(state, selectedKind)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section header + owner "+ Add portfolio app" action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.profile_section_apps),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                if (state.isOwner) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = actions.onAddShowcaseApp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = ProfileIcons.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(Res.string.profile_btn_add_showcase),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Segmented pill control (Live · Testing · More)
            PortfolioSegmentedControl(
                selected = selectedKind,
                liveCount = state.liveApps.size,
                testingCount = state.testingApps.size,
                moreCount = state.externalApps.size,
                onSelect = { selectedKind = it }
            )

            if (currentApps.isEmpty()) {
                EmptyTabCard(
                    kind = selectedKind,
                    isOwner = state.isOwner,
                    onAddShowcase = actions.onAddShowcaseApp
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = when {
                        maxWidth >= 820.dp -> 3
                        maxWidth >= 340.dp -> 2
                        else -> 1
                    }
                    val rows = currentApps.chunked(columns)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows.forEach { rowApps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowApps.forEach { app ->
                                    PortfolioAppTile(
                                        app = app,
                                        isPinnedFeatured = state.profile.featuredAppRef == app.ref,
                                        stats = state.statsFor(app),
                                        onClick = { actions.onOpenAppDetails(app) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(columns - rowApps.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun defaultTabFor(state: ProfileUiState): PortfolioAppKind = when {
        state.liveApps.isNotEmpty() -> PortfolioAppKind.LIVE
        state.testingApps.isNotEmpty() -> PortfolioAppKind.TESTING
        state.externalApps.isNotEmpty() -> PortfolioAppKind.EXTERNAL
        else -> PortfolioAppKind.LIVE
    }

    private fun appsFor(state: ProfileUiState, kind: PortfolioAppKind): List<PortfolioApp> = when (kind) {
        PortfolioAppKind.LIVE -> state.liveApps
        PortfolioAppKind.TESTING -> state.testingApps
        PortfolioAppKind.EXTERNAL -> state.externalApps
    }
}

@Composable
private fun PortfolioSegmentedControl(
    selected: PortfolioAppKind,
    liveCount: Int,
    testingCount: Int,
    moreCount: Int,
    onSelect: (PortfolioAppKind) -> Unit
) {
    val bgColors = LocalBgColors.current
    val trackBg = if (bgColors.isDark) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val activeBg = if (bgColors.isDark) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surface
    }

    val segments = listOf(
        PortfolioAppKind.LIVE to stringResource(Res.string.profile_tab_live_short, liveCount),
        PortfolioAppKind.TESTING to stringResource(Res.string.profile_tab_testing_short, testingCount),
        PortfolioAppKind.EXTERNAL to stringResource(Res.string.profile_tab_more_short, moreCount)
    )

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(trackBg)
            .border(1.dp, bgColors.cardBorder, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEach { (kind, label) ->
            val isActive = selected == kind
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isActive) activeBg else Color.Transparent)
                    .then(
                        if (isActive) {
                            Modifier.border(1.dp, bgColors.cardBorder.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                        } else Modifier
                    )
                    .clickable { onSelect(kind) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PortfolioAppTile(
    app: PortfolioApp,
    isPinnedFeatured: Boolean,
    stats: PlayStoreStats?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColors = LocalBgColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, bgColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppIconView(
                    iconUrl = app.iconUrl,
                    title = app.title,
                    size = 42.dp,
                    cornerRadius = 11.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = app.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPinnedFeatured) {
                            Icon(
                                imageVector = ProfileIcons.Pin,
                                contentDescription = "Pinned featured app",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Text(
                        text = app.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PortfolioStatusBadge(
                    kind = app.kind,
                    longLabel = false
                )
            }

            PlayStoreStatsRow(stats = stats, compact = true)
        }
    }
}

@Composable
private fun EmptyTabCard(
    kind: PortfolioAppKind,
    isOwner: Boolean,
    onAddShowcase: () -> Unit
) {
    val bgColors = LocalBgColors.current
    val message = when (kind) {
        PortfolioAppKind.LIVE -> stringResource(Res.string.profile_empty_live)
        PortfolioAppKind.TESTING -> stringResource(Res.string.profile_empty_testing)
        PortfolioAppKind.EXTERNAL -> if (isOwner) {
            stringResource(Res.string.profile_empty_showcase_owner)
        } else {
            stringResource(Res.string.profile_empty_showcase)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, bgColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = when (kind) {
                    PortfolioAppKind.LIVE -> ProfileIcons.GooglePlay
                    PortfolioAppKind.TESTING -> ProfileIcons.Flask
                    PortfolioAppKind.EXTERNAL -> ProfileIcons.Layers
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (isOwner && kind == PortfolioAppKind.EXTERNAL) {
                Spacer(modifier = Modifier.height(2.dp))
                PortfolioSecondaryButton(
                    text = stringResource(Res.string.profile_btn_add_showcase),
                    icon = ProfileIcons.Add,
                    onClick = onAddShowcase
                )
            }
        }
    }
}
