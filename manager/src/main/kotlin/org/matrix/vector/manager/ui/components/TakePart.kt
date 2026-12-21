package org.matrix.vector.manager.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.matrix.vector.manager.R
import org.matrix.vector.manager.data.github.GitHubRepository

/**
 * Where the page turns a reader into a participant.
 *
 * Two doors into the project, neither of which needs an account to walk through: pull requests to
 * review (opens GitHub in the built-in viewer) and an issue to report (opens a screen of its own).
 * Both point at this fork's own repository, never back at the upstream project it was forked from.
 */
@Composable
fun TakePartSection(modifier: Modifier = Modifier, onOpen: (String) -> Unit, onReport: () -> Unit) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_contribute),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(10.dp))
        // IntrinsicSize.Min, so the two doors settle on the height of the taller one and each can
        // then fill it. Without it a card is only as tall as its own label, and a language where
        // one label wraps and its neighbour does not leaves a short card floating in a tall row.
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Door(
                Icons.Rounded.RateReview,
                stringResource(R.string.home_review_prs),
                Modifier.weight(1f).fillMaxHeight(),
            ) {
                onOpen(GitHubRepository.PULLS_URL)
            }
            // A screen rather than a link. The maintainer's own first reply to a bug report is a
            // checklist, and a screen can do most of it instead of describing it.
            Door(
                Icons.Rounded.BugReport,
                stringResource(R.string.home_open_issue),
                Modifier.weight(1f).fillMaxHeight(),
                onClick = onReport,
            )
        }
    }
}

@Composable
private fun Door(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedCard(onClick = onClick, modifier = modifier) {
        // fillMaxHeight so the content is centred in whatever height the row settled on, rather
        // than sitting at the top of a card that was stretched to match its neighbour.
        Row(
            modifier = Modifier.fillMaxHeight().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
