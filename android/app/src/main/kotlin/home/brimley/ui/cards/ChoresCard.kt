package home.brimley.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
        // The names share one column, as wide as the widest name, so every row's dots and
        // counts start at the same place. It's measured rather than fixed so it follows the
        // tablet's font and display size settings instead of assuming one of them.
        val nameStyle = MaterialTheme.typography.titleLarge
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val nameWidth = remember(people.map { it.name }, nameStyle, density) {
            with(density) { people.maxOf { measurer.measure(it.name, nameStyle).size.width }.toDp() } + 16.dp
        }
        people.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(thickness = Rules.thin, color = Ink)
            PersonRow(p, nameWidth, Modifier.weight(1f, fill = false)) { onOpen(p.name) }
        }
    }
}

// A row gives the name its column, then the rest of the width to what follows. Pills and
// medals keep their own size; the dots and the count are what give way when space is
// short, the dots all shrinking together so none is squeezed into a sliver.
@Composable
private fun PersonRow(p: ChoresOverviewPerson, nameWidth: Dp, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(72.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            p.name, style = MaterialTheme.typography.titleLarge, color = Ink,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(nameWidth),
        )
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val end = Modifier.padding(start = 12.dp)
            if (p.kind == "kid") {
                DayDots(p.daysComplete, p.daysNeeded, Modifier.weight(1f, fill = false))
                when (p.status) {
                    "approved" -> MedalIllustration(p.place ?: 0, end.size(56.dp))
                    "ready" -> Pill("check me", filled = true, modifier = end)
                    else -> if (p.waitingBounties > 0) Pill("bounty", filled = false, modifier = end)
                }
            } else {
                Text(
                    if (p.total == 0) "nothing due" else "${p.done} of ${p.total}",
                    style = MaterialTheme.typography.bodyLarge, color = Ink,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (p.overdue > 0) Pill("${p.overdue} late", filled = true, modifier = end)
                else if (p.total > 0 && p.done == p.total) Pill("done", filled = false, modifier = end)
            }
        }
    }
}

// Filled dots for the days done so far, out of the days the week needs. Each dot is 20 dp
// when there's room and shrinks evenly with the others when there isn't.
@Composable
private fun DayDots(done: Int, needed: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(needed.coerceAtLeast(1)) { i ->
            Box(
                Modifier.weight(1f, fill = false).widthIn(max = 20.dp).aspectRatio(1f).clip(CircleShape)
                    .background(if (i < done) Ink else Paper)
                    .border(BorderStroke(3.dp, Ink), CircleShape),
            )
        }
    }
}
