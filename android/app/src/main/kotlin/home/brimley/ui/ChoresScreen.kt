package home.brimley.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import home.brimley.data.TodayRepository
import home.brimley.model.ChoreItem
import home.brimley.model.ChorePerson
import home.brimley.model.ChoresWeek
import home.brimley.model.TodayBounty
import home.brimley.ui.theme.Ink
import home.brimley.ui.theme.Paper
import home.brimley.ui.theme.PillShape
import home.brimley.ui.theme.Rules
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Everyone's chores for the week. Kids tick today's and the week's chores; when a
// kid's week is complete a grown-up checks it with the parent code. Grown-ups see
// what's due this week (and anything rolled over).
private sealed interface CodeFor {
    data class Week(val kid: String) : CodeFor
    data class Bounty(val row: Int) : CodeFor
}

@Composable
fun ChoresScreen(repository: TodayRepository, initialPerson: String?, onHome: () -> Unit) {
    val scope = rememberCoroutineScope()
    var week by remember { mutableStateOf<ChoresWeek?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(initialPerson) }
    var codeFor by remember { mutableStateOf<CodeFor?>(null) }
    var codeError by remember { mutableStateOf<String?>(null) }
    var celebrate by remember { mutableStateOf(false) }
    // Ticks waiting on the server; a second tap on one is ignored, so a double tap
    // can't undo the tick it just made.
    var pending by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) {
        repository.chores().onSuccess { week = it }.onFailure { error = it.message ?: "Couldn't load chores" }
    }
    LaunchedEffect(celebrate) { if (celebrate) { delay(3_500); celebrate = false } }

    fun apply(result: Result<ChoresWeek>) {
        result.onSuccess { week = it; error = null }.onFailure { error = it.message ?: "Couldn't reach home" }
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            val w = week
            val person = w?.people?.firstOrNull { it.name == selected } ?: w?.people?.firstOrNull { it.kind == "kid" } ?: w?.people?.firstOrNull()
            TopBand(w, person?.name, onPick = { selected = it }, onHome = onHome)
            when {
                w == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(error ?: "Loading chores…", style = MaterialTheme.typography.headlineMedium, color = Ink)
                }
                person == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No chores in the sheet yet.", style = MaterialTheme.typography.headlineMedium, color = Ink)
                }
                else -> {
                    if (error != null) Text(error!!, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
                    val onToggle: (ChoreItem) -> Unit = toggle@{ item ->
                        if (item.id in pending) return@toggle
                        // The screen can stay open past midnight; yesterday's ticks
                        // would read as today's, so fetch the new day before a tap counts.
                        if (w.today != LocalDate.now().toString()) {
                            scope.launch { apply(repository.chores()) }
                            return@toggle
                        }
                        pending = pending + item.id
                        // Show the tick at once; the server's answer replaces the week.
                        week = w.copy(people = w.people.map { p ->
                            if (p.name != person.name) p else p.copy(items = p.items.map { if (it.id == item.id) it.copy(done = !item.done) else it })
                        })
                        scope.launch {
                            val result = repository.setChoreDone(item.id, !item.done)
                            pending = pending - item.id
                            // On failure, put the week back so a tick that wasn't saved doesn't show.
                            if (result.isFailure) week = w
                            apply(result)
                            val after = result.getOrNull()?.people?.firstOrNull { it.name == person.name }
                            if (!item.done && after != null && after.kind == "kid" && after.items.filter { it.kind == "daily" }.let { d -> d.isNotEmpty() && d.all { it.done } } &&
                                person.items.filter { it.kind == "daily" }.any { !it.done }) celebrate = true
                            if (after?.status == "ready" && person.status == "working") celebrate = true
                        }
                    }
                    if (person.kind == "kid") KidPage(
                        w, person, onToggle,
                        onCheck = { codeError = null; codeFor = CodeFor.Week(person.name) },
                        onClaim = { row -> scope.launch { apply(repository.claimChoreBounty(row)) } },
                        onApproveBounty = { row -> codeError = null; codeFor = CodeFor.Bounty(row) },
                    ) else ParentPage(person, onToggle)
                }
            }
        }
        codeFor?.let { target ->
            CodePad(
                title = when (target) { is CodeFor.Week -> "Grown-up check: ${target.kid}'s week"; is CodeFor.Bounty -> "Grown-up check: bounty" },
                error = codeError,
                onClose = { codeFor = null },
                onCode = { code ->
                    scope.launch {
                        val r = when (target) {
                            is CodeFor.Week -> repository.approveKidWeek(target.kid, code)
                            is CodeFor.Bounty -> repository.approveBounty(target.row, code)
                        }
                        r.onSuccess { week = it; codeFor = null; if (target is CodeFor.Week) celebrate = true }
                            .onFailure { codeError = it.message ?: "Didn't work" }
                    }
                },
            )
        }
        if (celebrate) Box(Modifier.fillMaxSize()) { AllDoneBurst() }
    }
}

@Composable
private fun TopBand(week: ChoresWeek?, selected: String?, onPick: (String) -> Unit, onHome: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Ink).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InkButton("‹ Home", onClick = onHome, onPaper = false, filled = false)
        Text("Chores", style = MaterialTheme.typography.headlineMedium, color = Paper)
        week?.let {
            val start = LocalDate.parse(it.weekStart).format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
            Text("week of $start", style = MaterialTheme.typography.labelLarge, color = Paper)
        }
        Spacer(Modifier.weight(1f))
        week?.people?.forEach { p ->
            val on = p.name == selected
            Box(
                Modifier.heightIn(min = 64.dp).clip(PillShape).background(if (on) Paper else Ink)
                    .border(BorderStroke(Rules.thin, Paper), PillShape)
                    .clickable { onPick(p.name) }.padding(horizontal = 22.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, color = if (on) Ink else Paper, maxLines = 1)
            }
        }
    }
}

@Composable
private fun KidPage(
    week: ChoresWeek,
    p: ChorePerson,
    onToggle: (ChoreItem) -> Unit,
    onCheck: () -> Unit,
    onClaim: (Int) -> Unit,
    onApproveBounty: (Int) -> Unit,
) {
    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            StatusCard(p, onCheck)
            InkCard(Modifier.fillMaxWidth()) {
                CardTitle("My week", trailing = "${p.daysComplete} of ${p.daysNeeded} days")
                Spacer(Modifier.height(12.dp))
                WeekDots(week, p)
            }
            if (p.bounties.isNotEmpty()) InkCard(Modifier.fillMaxWidth()) {
                CardTitle("Bounties")
                p.bounties.forEach { b -> BountyLine(b, onClaim, onApproveBounty) }
            }
        }
        InkCard(Modifier.weight(1.2f).fillMaxHeight()) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val daily = p.items.filter { it.kind == "daily" }
                val weekly = p.items.filter { it.kind != "daily" }
                CardTitle("Today")
                if (daily.isEmpty()) Text("Nothing today.", style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.padding(vertical = 8.dp))
                daily.forEach { ChoreLine(it, onToggle) }
                if (weekly.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    CardTitle("This week")
                    weekly.forEach { ChoreLine(it, onToggle) }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(p: ChorePerson, onCheck: () -> Unit) {
    val solid = p.status != "working"
    InkCard(Modifier.fillMaxWidth(), inverted = solid) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                when (p.status) {
                    "approved" -> {
                        Text(placeWords(p.place), style = MaterialTheme.typography.headlineMedium, color = Paper)
                        Text("A grown-up checked your week. Nice work!", style = MaterialTheme.typography.bodyMedium, color = Paper)
                    }
                    "ready" -> {
                        Text("All done!", style = MaterialTheme.typography.headlineMedium, color = Paper)
                        Text("Get a grown-up to check.", style = MaterialTheme.typography.bodyMedium, color = Paper)
                        Spacer(Modifier.height(12.dp))
                        InkButton("Grown-up check", onClick = onCheck, onPaper = false, modifier = Modifier.heightIn(min = 64.dp))
                    }
                    else -> {
                        val daysLeft = (p.daysNeeded - p.daysComplete).coerceAtLeast(0)
                        val weeklyLeft = p.weeklyTotal - p.weeklyDone
                        Text("Keep going", style = MaterialTheme.typography.headlineMedium, color = Ink)
                        Text(
                            listOfNotNull(
                                if (daysLeft > 0) "$daysLeft more ${if (daysLeft == 1) "day" else "days"}" else null,
                                if (weeklyLeft > 0) "$weeklyLeft weekly ${if (weeklyLeft == 1) "chore" else "chores"}" else null,
                            ).joinToString(" and ").ifEmpty { "Almost there" },
                            style = MaterialTheme.typography.bodyMedium, color = Ink,
                        )
                    }
                }
            }
            if (p.status == "approved") MedalIllustration(p.place ?: 0, Modifier.size(110.dp), ink = Paper, paper = Ink)
            else CatIllustration(Modifier.size(90.dp), ink = if (solid) Paper else Ink, paper = if (solid) Ink else Paper, happy = solid)
        }
    }
}

private fun placeWords(place: Int?): String = when (place) {
    1 -> "1st place!"
    2 -> "2nd place!"
    3 -> "3rd place!"
    null -> "Week done!"
    else -> "${place}th place!"
}

@Composable
private fun WeekDots(week: ChoresWeek, p: ChorePerson) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        p.days.forEachIndexed { i, d ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(listOf("M", "T", "W", "T", "F", "S", "S")[i], style = MaterialTheme.typography.labelLarge, color = Ink)
                Spacer(Modifier.height(6.dp))
                val today = d.date == week.today
                Box(
                    Modifier.size(40.dp)
                        .then(if (today) Modifier.border(BorderStroke(3.dp, Ink), CircleShape).padding(5.dp) else Modifier)
                        .clip(CircleShape)
                        .background(if (d.full) Ink else Paper)
                        .border(BorderStroke(if (d.due == 0) 1.dp else 3.dp, Ink), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (d.full) Checkmark(Modifier.size(16.dp), color = Paper) }
            }
        }
    }
}

@Composable
private fun ChoreLine(item: ChoreItem, onToggle: (ChoreItem) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable { onToggle(item) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InkCheckbox(checked = item.done, onClick = { onToggle(item) }, modifier = Modifier.size(52.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                if (item.overdue && !item.done) "rolled over" else null,
                item.day,
                item.area.ifBlank { null },
                item.notes,
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (item.overdue && !item.done) Pill("late", filled = true)
    }
}

@Composable
private fun BountyLine(b: TodayBounty, onClaim: (Int) -> Unit, onApprove: (Int) -> Unit) {
    val dollars = "$" + (if (b.amountCents % 100 == 0) (b.amountCents / 100).toString() else "%.2f".format(b.amountCents / 100.0))
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(dollars, style = MaterialTheme.typography.headlineMedium, color = Ink)
        Spacer(Modifier.width(12.dp))
        Text(b.title.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium, color = Ink, maxLines = 2, modifier = Modifier.weight(1f))
        when (b.status) {
            "open" -> InkButton("I did it", onClick = { onClaim(b.row) })
            "waiting" -> InkButton("Grown-up check", onClick = { onApprove(b.row) }, filled = false)
            else -> Pill("approved", filled = true)
        }
    }
}

@Composable
private fun ParentPage(p: ChorePerson, onToggle: (ChoreItem) -> Unit) {
    val todo = p.items.filter { !it.done }
    val done = p.items.filter { it.done }
    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        InkCard(Modifier.weight(1.3f).fillMaxHeight()) {
            CardTitle("To do this week", trailing = "${p.done} of ${p.total} done")
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (todo.isEmpty()) Text("All done for the week.", style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.padding(vertical = 12.dp))
                todo.forEachIndexed { i, it ->
                    if (i > 0) HorizontalDivider(thickness = 2.dp, color = Ink)
                    ChoreLine(it, onToggle)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (done.isNotEmpty()) InkCard(Modifier.fillMaxWidth().weight(1f)) {
                CardTitle("Done")
                Column(Modifier.verticalScroll(rememberScrollState())) { done.forEach { ChoreLine(it, onToggle) } }
            }
            if (p.reference.isNotEmpty()) InkCard(Modifier.fillMaxWidth().weight(1f)) {
                CardTitle("Every day", trailing = "not tracked")
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    p.reference.forEach { r ->
                        Text("• ${r.title}", style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }
    }
}

// Four digits, big keys. Sends the code once the fourth is in.
@Composable
private fun CodePad(title: String, error: String?, onClose: () -> Unit, onCode: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    LaunchedEffect(error) { if (error != null) code = "" }
    Box(
        Modifier.fillMaxSize().background(Ink.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(420.dp).clip(RoundedCornerShape(28.dp)).background(Paper)
                .border(BorderStroke(Rules.card, Ink), RoundedCornerShape(28.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { i ->
                    Box(Modifier.size(24.dp).clip(CircleShape).background(if (i < code.length) Ink else Paper).border(BorderStroke(3.dp, Ink), CircleShape))
                }
            }
            Text(error ?: " ", style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(vertical = 8.dp))
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "✕", "0", "⌫")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(vertical = 7.dp)) {
                    row.forEach { k ->
                        Key(k) {
                            when (k) {
                                "✕" -> onClose()
                                "⌫" -> code = code.dropLast(1)
                                else -> if (code.length < 4) {
                                    code += k
                                    if (code.length == 4) onCode(code)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(84.dp).clip(CircleShape).background(Paper).border(BorderStroke(Rules.thin, Ink), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.headlineMedium, color = Ink) }
}
