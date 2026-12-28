package dev.buildgate.app.pages.profile.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.pages.profile.components.PortfolioStatusBadge
import dev.buildgate.app.pages.profile.components.ProfileIcons
import dev.buildgate.app.pages.profile.components.architecturalGridBackdrop
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.pages.profile.model.ProfileActions
import dev.buildgate.app.pages.profile.model.ProfileUiState
import dev.buildgate.app.pages.profile.playstats.PlayStoreStatsRow
import dev.buildgate.app.resources.Res
import dev.buildgate.app.resources.profile_btn_choose_featured
import dev.buildgate.app.resources.profile_cta_get_on_play
import dev.buildgate.app.resources.profile_cta_join_test
import dev.buildgate.app.resources.profile_cta_open_project
import dev.buildgate.app.resources.profile_section_featured
import dev.buildgate.app.shared.designsystem.BgNetworkImage
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.stringResource

/**
 * Flagship "Featured app" hero card chosen by the developer (with automatic fallback
 * to their latest live app when unset). Embeds [PlayStoreStatsRow] so Play Store
 * ratings & download counts appear automatically once a [PlayStoreStatsProvider] is wired.
 */
object ProfileFeaturedAppSection : ProfileSection {
    override val key: String = "featured_app"

    override fun isVisible(state: ProfileUiState): Boolean = state.featuredApp != null

    @Composable
    override fun Content(state: ProfileUiState, actions: ProfileActions) {
        val app = state.featuredApp ?: return
        val bgColors = LocalBgColors.current

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section header + owner "Choose featured" button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.profile_section_featured),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                if (state.isOwner && state.allApps.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = actions.onPickFeaturedApp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = ProfileIcons.Pin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(Res.string.profile_btn_choose_featured),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Featured showcase card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { actions.onOpenAppDetails(app) },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, bgColors.cardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FeaturedAppBanner(
                        app = app,
                        isDark = bgColors.isDark,
                        onOpenDetails = { actions.onOpenAppDetails(app) }
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // App icon + title/category + status pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconView(
                                iconUrl = app.iconUrl,
                                title = app.title,
                                size = 52.dp,
                                cornerRadius = 14.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = app.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildSubtitle(app),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PortfolioStatusBadge(
                                kind = app.kind,
                                longLabel = true
                            )
                        }

                        // Play Store stats slot (unwired in MVP 1 -> hidden until provider supplies data)
                        PlayStoreStatsRow(stats = state.statsFor(app))

                        if (app.summary.isNotBlank()) {
                            Text(
                                text = app.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Clean full-width CTA button
                        val (ctaLabel, ctaIcon) = when {
                            app.kind == PortfolioAppKind.LIVE ->
                                stringResource(Res.string.profile_cta_get_on_play) to ProfileIcons.GooglePlay
                            app.kind == PortfolioAppKind.TESTING ->
                                stringResource(Res.string.profile_cta_join_test) to ProfileIcons.Flask
                            app.externalUrl?.contains("play.google.com") == true ->
                                stringResource(Res.string.profile_cta_get_on_play) to ProfileIcons.GooglePlay
                            else ->
                                stringResource(Res.string.profile_cta_open_project) to ProfileIcons.OpenInNew
                        }

                        OutlinedButton(
                            onClick = { actions.onPrimaryAppAction(app) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, bgColors.cardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = ctaIcon,
                                    contentDescription = null,
                                    tint = when (ctaIcon) {
                                        ProfileIcons.GooglePlay -> bgColors.verified
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = ctaLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedAppBanner(
    app: PortfolioApp,
    isDark: Boolean,
    onOpenDetails: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .architecturalGridBackdrop(isDark = isDark, gridSpacingDp = 22.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (app.screenshotUrls.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                app.screenshotUrls.forEachIndexed { index, url ->
                    BgNetworkImage(
                        imageUrl = url,
                        contentDescription = "${app.title} preview ${index + 1}",
                        cornerRadius = 10.dp,
                        modifier = Modifier
                            .width(86.dp)
                            .height(124.dp),
                        onClick = onOpenDetails
                    )
                }
            }
        } else {
            // Editorial glass preview frame when the app has no uploaded screenshots yet
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppIconView(
                    iconUrl = app.iconUrl,
                    title = app.title,
                    size = 48.dp,
                    cornerRadius = 13.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.packageName ?: app.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun buildSubtitle(app: PortfolioApp): String = when (app.kind) {
    PortfolioAppKind.TESTING -> buildString {
        append(app.category)
        if (!app.buildVersion.isNullOrBlank()) append(" · v${app.buildVersion.removePrefix("v")}")
        if (app.targetTesters > 0) append(" · ${app.activeTesters}/${app.targetTesters} testers")
    }
    else -> app.category
}
