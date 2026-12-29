package dev.buildgate.app.pages.profile.sections

import androidx.compose.runtime.Composable
import dev.buildgate.app.pages.profile.model.PortfolioApp
import dev.buildgate.app.pages.profile.model.PortfolioAppKind
import dev.buildgate.app.resources.*
import org.jetbrains.compose.resources.stringResource

/** Category, plus how full the test is while it is running. */
@Composable
internal fun PortfolioApp.statusLine(): String =
    if (kind == PortfolioAppKind.TESTING && targetTesters > 0) {
        stringResource(Res.string.profile_testing_status, category, activeTesters, targetTesters)
    } else {
        category
    }
