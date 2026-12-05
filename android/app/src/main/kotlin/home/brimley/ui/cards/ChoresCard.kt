package home.brimley.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import home.brimley.model.ChoresOverview
import home.brimley.model.ChoresOverviewPerson
import home.brimley.ui.CardTitle
import home.brimley.ui.InkCard
import home.brimley.ui.MedalIllustration
import home.brimley.ui.Pill
import home.brimley.ui.theme.Ink
import home.brimley.ui.theme.Paper
import home.brimley.ui.theme.Rules

// The home screen's chores: one row per person with where their week stands. A row
// opens that person's chores; the title opens the first kid's.
@Composable
fun ChoresCard(chores: ChoresOverview?, onOpen: (String?) -> Unit, modifier: Modifier = Modifier) {
    InkCard(modifier) {
        Box(Modifier.fillMaxWidth().clickable { onOpen(null) }) { CardTitle("Chores", trailing = "this week") }
        Spacer(Modifier.height(8.dp))
        val people = chores?.people.orEmpty()
        if (people.isEmpty()) {
            Text("No chores yet.", style = MaterialTheme.typography.bodyLarge, color = Ink)
            return@InkCard
        }
        people.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(thickness = Rules.thin, color = Ink)
            PersonRow(p, Modifier.weight(1f, fill = false)) { onOpen(p.name) }
        }
    }
}

@Composable
private fun PersonRow(p: ChoresOverviewPerson, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(72.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(p.name, style = MaterialTheme.typography.titleLarge, color = Ink, maxLines = 1, modifier = Modifier.width(118.dp))
        if (p.kind == "kid") {
            DayDots(p.daysComplete, p.daysNeeded)
            Spacer(Modifier.weight(1f))
            when (p.status) {
                "approved" -> MedalIllustration(p.place ?: 0, Modifier.size(56.dp))
                "ready" -> Pill("check me", filled = true)
                else -> if (p.waitingBounties > 0) Pill("bounty", filled = false)
            }
        } else {
            Text(
                if (p.total == 0) "nothing due" else "${p.done} of ${p.total}",
                style = MaterialTheme.typography.bodyLarge, color = Ink, maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (p.overdue > 0) Pill("${p.overdue} late", filled = true)
            else if (p.total > 0 && p.done == p.total) Pill("done", filled = false)
        }
    }
}

// Filled dots for the days done so far, out of the days the week needs.
@Composable
private fun DayDots(done: Int, needed: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(needed.coerceAtLeast(1)) { i ->
            Box(
                Modifier.size(20.dp).clip(CircleShape)
                    .background(if (i < done) Ink else Paper)
                    .border(BorderStroke(3.dp, Ink), CircleShape),
            )
        }
    }
}
