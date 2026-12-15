package home.brimley.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import home.brimley.model.MusicDevice
import home.brimley.model.MusicItem
import home.brimley.model.MusicShelf
import home.brimley.model.Playing
import home.brimley.ui.CardTitle
import home.brimley.ui.InkButton
import home.brimley.ui.InkCard
import home.brimley.ui.Pill
import home.brimley.ui.RecordIllustration
import home.brimley.ui.SpeakerIllustration
import home.brimley.ui.TvIllustration
import home.brimley.ui.YotoIllustration
import home.brimley.ui.theme.Ink
import home.brimley.ui.theme.Paper
import home.brimley.ui.theme.PaperBright
import home.brimley.ui.theme.PillShape
import home.brimley.ui.theme.Rules
import home.brimley.ui.theme.TileShape

// The home screen's three play cards, one per place things play: Music (the
// kitchen speaker, middle column), Watch (the TV) and Yoto (right column).

// One crate, laid out as covers you can start with a tap. Whatever is playing
// in the kitchen (an album, a podcast, a story played here) sits on top with
// its controls.
@Composable
fun MusicCard(
    crate: MusicShelf?,
    crateError: String?,
    status: String?,
    playing: List<Playing>,
    onPlay: (MusicItem) -> Unit,
    onControl: (target: String, action: String) -> Unit,
    onPickCrate: () -> Unit,
    onPickDevice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = playing.firstOrNull { it.target == "kitchen" || it.target == "podcast" }
    InkCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The title is the crate picker: tap the name to show a different crate.
            Row(
                Modifier.weight(1f, fill = false).heightIn(min = 64.dp).clickable(onClick = onPickCrate),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    crate?.name?.takeIf { it.isNotBlank() } ?: "Music",
                    style = MaterialTheme.typography.titleLarge, color = Ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(10.dp))
                DownTriangle(Modifier.size(18.dp, 12.dp))
            }
            Spacer(Modifier.width(14.dp))
            WhereLabel(now, onPickDevice)
        }
        Spacer(Modifier.height(12.dp))
        if (now != null) {
            Row(verticalAlignment = Alignment.Top) {
                Cover(now, 104.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(now.title, style = MaterialTheme.typography.titleLarge, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    now.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Controls(now, onControl)
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = Rules.thin, color = Ink)
            Spacer(Modifier.height(10.dp))
        }
        (status ?: crateError)?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
        }
        val items = crate?.items.orEmpty()
        when {
            crate == null && crateError == null -> Quiet("Looking in the crate…")
            crate != null && items.isEmpty() -> Quiet("This crate is empty. Add albums in Crate and they show up here.")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    val isOn = now?.target == "kitchen" && now.title.equals(item.title, ignoreCase = true)
                    AlbumTile(item, isOn, onClick = { onPlay(item) })
                }
            }
        }
    }
}

@Composable
private fun DownTriangle(modifier: Modifier) {
    Canvas(modifier) {
        drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, Ink)
    }
}

// Where the music is: the Spotify device it's playing on, as the picker names
// it ("Here (DC-1)" for this tablet, "Living Room TV" for anything else). A
// Bluetooth speaker paired to the tablet is still the tablet to Spotify, so it
// reads "Here". Spotify music gets an outline and a triangle: tap it to move
// the music (DevicePicker).
@Composable
private fun WhereLabel(now: Playing?, onPickDevice: () -> Unit) {
    val spotify = now?.target == "kitchen"
    val text = when {
        now == null -> "kitchen quiet"
        !spotify || now.device == null -> "Here"
        now.here -> "Here (${now.device})"
        else -> now.device
    }
    if (!spotify) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    Row(
        Modifier
            .widthIn(max = 280.dp)
            .heightIn(min = 64.dp)
            .clickable(onClick = onPickDevice),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .clip(PillShape)
                .border(BorderStroke(Rules.thin, Ink), PillShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            DownTriangle(Modifier.size(12.dp, 8.dp))
        }
    }
}

// Every place Spotify can play right now, as big rows to tap. The one playing
// is filled in. `devices` is null while they load. Spotify only lists apps
// that are open, and Cast speakers mostly while they're already playing, so
// the foot of the list says so.
@Composable
fun DevicePicker(
    devices: List<MusicDevice>?,
    error: String?,
    moving: String?,
    currentName: String?,
    onChoose: (MusicDevice) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        InkCard(Modifier.fillMaxWidth(0.5f).fillMaxHeight(0.86f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeakerIllustration(Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Text("Play it where?", style = MaterialTheme.typography.headlineMedium, color = Ink, modifier = Modifier.weight(1f))
                InkButton("Done", onClick = onClose, filled = false, modifier = Modifier.height(64.dp))
            }
            Spacer(Modifier.height(16.dp))
            error?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 3, modifier = Modifier.padding(bottom = 12.dp)) }
            when {
                devices == null && error == null -> Quiet("Looking for speakers…")
                devices == null -> Unit
                devices.isEmpty() -> Quiet("Spotify can't see anywhere to play. Open Spotify on a speaker or computer and try again.")
                else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(devices, key = { it.id }) { d ->
                        val on = d.name == currentName
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp)
                                .clip(TileShape)
                                .background(if (on) Ink else Paper)
                                .border(BorderStroke(if (moving == d.id) Rules.card else Rules.thin, Ink), TileShape)
                                .clickable(enabled = moving == null) { onChoose(d) }
                                .padding(horizontal = 22.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                when { moving == d.id -> "Moving to ${d.name}…"; d.here -> "Here (${d.name})"; else -> d.name },
                                style = MaterialTheme.typography.titleLarge, color = if (on) Paper else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (devices != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Not here? Open Spotify on it first. A Chromecast only shows up while it's playing.",
                    style = MaterialTheme.typography.bodySmall, color = Ink,
                )
            }
        }
    }
}

// Every crate, as big rows to tap. The one on the card is filled in.
// `crates` is null while they load.
@Composable
fun CratePicker(
    crates: List<MusicShelf>?,
    error: String?,
    currentId: String?,
    onChoose: (MusicShelf) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        InkCard(Modifier.fillMaxWidth(0.5f).fillMaxHeight(0.86f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RecordIllustration(Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Text("Which crate?", style = MaterialTheme.typography.headlineMedium, color = Ink, modifier = Modifier.weight(1f))
                InkButton("Done", onClick = onClose, filled = false, modifier = Modifier.height(64.dp))
            }
            Spacer(Modifier.height(16.dp))
            when {
                crates == null && error == null -> Quiet("Looking in the crates…")
                crates == null -> Quiet(error!!)
                crates.isEmpty() -> Quiet("No crates yet. Make one in Crate and it shows up here.")
                else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(crates, key = { it.id }) { shelf ->
                        val on = shelf.id == currentId
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp)
                                .clip(TileShape)
                                .background(if (on) Ink else Paper)
                                .border(BorderStroke(Rules.thin, Ink), TileShape)
                                .clickable { onChoose(shelf) }
                                .padding(horizontal = 22.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(shelf.name, style = MaterialTheme.typography.titleLarge, color = if (on) Paper else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// Albums start on a tap. No confirmation: a wrong album in the kitchen costs
// nothing, and the point is that a kid can do it in one go.
@Composable
private fun AlbumTile(item: MusicItem, isOn: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(PaperBright)
                .border(BorderStroke(if (isOn) 8.dp else 4.dp, Ink), shape),
        ) {
            if (item.imageUrl != null) {
                AsyncImage(model = item.imageUrl, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                RecordIllustration(Modifier.fillMaxSize().padding(18.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = MaterialTheme.typography.labelLarge, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (isOn) Pill("Playing", filled = true)
        else Text(item.creator, style = MaterialTheme.typography.bodySmall, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun WatchCard(
    playing: List<Playing>,
    tvSetUp: Boolean,
    onPick: () -> Unit,
    onControl: (target: String, action: String) -> Unit,
    onSetUpTv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = playing.firstOrNull { it.target == "tv" }
    InkCard(modifier) {
        val where = when { !tvSetUp -> "TV not set up"; now != null -> "TV on"; else -> "TV off" }
        Box(Modifier.clickable(enabled = !tvSetUp, onClick = onSetUpTv)) { CardTitle("Watch", trailing = where) }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f)) {
            if (now != null) {
                NowRow(now)
                Spacer(Modifier.height(10.dp))
                Controls(now, onControl)
            } else {
                Idle("Nothing on", "Pick a show or a movie.") { TvIllustration(it) }
            }
        }
        if (tvSetUp) InkButton("Pick a show", onClick = onPick, modifier = Modifier.fillMaxWidth(), shape = TileShape)
        else InkButton("Set up the TV", onClick = onSetUpTv, modifier = Modifier.fillMaxWidth(), shape = TileShape)
    }
}

@Composable
fun YotoCard(
    playing: List<Playing>,
    onPick: () -> Unit,
    onControl: (target: String, action: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = playing.firstOrNull { it.target == "yoto" }
    InkCard(modifier) {
        CardTitle("Yoto", trailing = now?.let { if (it.isPlaying) "playing" else "paused" } ?: "quiet")
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f)) {
            if (now != null) {
                NowRow(now)
                Spacer(Modifier.height(10.dp))
                Controls(now, onControl)
            } else {
                Idle("Yoto's quiet", "Pick a story or some songs.") { YotoIllustration(it) }
            }
        }
        InkButton("Pick a story", onClick = onPick, modifier = Modifier.fillMaxWidth(), shape = TileShape)
    }
}

@Composable
private fun NowRow(p: Playing) {
    Row(verticalAlignment = Alignment.Top) {
        Cover(p, 96.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.titleLarge, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            p.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun Idle(title: String, line: String, picture: @Composable (Modifier) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        picture(Modifier.size(88.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Ink)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = Ink)
        }
    }
}

@Composable
private fun Quiet(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Ink)
    }
}
