package org.matrix.vector.ui.store

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.matrix.vector.ui.ChoiceRow
import org.matrix.vector.ui.R as UiR
import org.matrix.vector.ui.SheetHeading

/**
 * Which of the catalogue's two hosts the Store should prefer: automatic, the main site, or the
 * mirror. See [RepoSource] for what each one actually does.
 *
 * Shared, like [org.matrix.vector.ui.net.DohSettingSection], so every app that hosts the Store
 * offers the same choice. Most people never touch this — it only matters to someone whose own
 * network cannot reach one of the two hosts at all, where leaving it on Automatic still costs a
 * timeout on every refresh before falling back to the one that works.
 */
@Composable
fun ColumnScope.RepoSourceSection(settings: StoreSettings) {
    val source by settings.repoSource.collectAsStateWithLifecycle()

    SheetHeading(stringResource(UiR.string.store_repo_source), Icons.Rounded.Public)
    ChoiceRow {
        FilterChip(
            selected = parseRepoSource(source) == RepoSource.AUTO,
            onClick = { settings.setRepoSource("auto") },
            label = { Text(stringResource(UiR.string.store_repo_source_auto)) },
        )
        FilterChip(
            selected = parseRepoSource(source) == RepoSource.SITE,
            onClick = { settings.setRepoSource("site") },
            label = { Text(stringResource(UiR.string.store_repo_source_site)) },
        )
        FilterChip(
            selected = parseRepoSource(source) == RepoSource.MIRROR,
            onClick = { settings.setRepoSource("mirror") },
            label = { Text(stringResource(UiR.string.store_repo_source_mirror)) },
        )
    }
}
