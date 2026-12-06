package com.music.dhvani.ui.replay

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.dhvani.R
import com.music.dhvani.data.model.ROW_ART_PX
import com.music.dhvani.data.model.Song
import com.music.dhvani.data.model.artworkAt
import com.music.dhvani.data.stats.ArtistFacts
import com.music.dhvani.data.stats.ReplayPeriod
import com.music.dhvani.data.stats.ReplaySummary
import com.music.dhvani.ui.components.PAGE_GUTTER
import com.music.dhvani.ui.icons.DhvaniIcons
import com.music.dhvani.ui.player.MeshGradientBackground
import com.music.dhvani.ui.player.rememberArtworkColors
import com.music.dhvani.ui.theme.AccentRed

/**
 * The Replay page: four cards, four charts and a way to share the lot.
 *
 * ## Two ways in to the same numbers
 *
 * The cards along the top are the *story* — one fact each, tappable, and what
 * anyone who opened this page out of curiosity actually wants. Everything under
 * them is the *table* — the same four categories ranked out to ten, for the
 * person who wants to know what came fourth. Wrapped-style apps usually ship
 * only the first and leave the second to a support article; the ranked lists
 * cost a scroll and answer every follow-up question the cards provoke.
 *
 * The Library page carries the *first* of those cards — the minutes — on its
 * own, as the way in. One card there is an invitation; four is a second copy of
 * this page's opening on a page that is about something else.
 *
 * ## Why the page is washed in the top song's colours
 *
 * The mesh backdrop is the player's, and that is the point: this page is about
 * one particular year of listening, and running it in the colours of the record
 * that defined that year ties the two together without a line of copy saying so.
 * It also means two people's Replays do not look alike, which a fixed brand
 * gradient could never manage.
 */
@Composable
fun ReplayScreen(
    state: ReplayState,
    /**
     * The name on the cards — the signed-in account's, or blank for a guest,
     * where [DEFAULT_HOLDER] stands in.
     */
    holder: String,
    onPeriodChange: (ReplayPeriod) -> Unit,
    onOpenStory: (ReplayStoryPage) -> Unit,
    onPlaySong: (Song) -> Unit,
    /**
     * Opens the artist's page. The browse id is null for most rows — an artist
     * is counted by name, and the id only rides along when the track that
     * credited them carried one — so the caller has to be able to find the page
     * from the name alone. Same for the album below.
     */
    onOpenArtist: (String?, String) -> Unit,
    onOpenAlbum: (String?, String, String?, String?) -> Unit,
    onShare: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val summary = state.summary
    val leadArtwork = summary?.songs?.firstOrNull()?.song?.thumbnailUrl
    val palette = rememberArtworkColors(leadArtwork)
    val topSongs = stringResource(R.string.top_songs)
    val topArtists = stringResource(R.string.top_artists)
    val topAlbums = stringResource(R.string.top_albums)
    val topGenres = stringResource(R.string.top_genres)

    Box(modifier.fillMaxSize()) {
        MeshGradientBackground(palette = palette, trackKey = leadArtwork, animated = false)
        // The mesh is built to sit behind a player, where the only thing over it
        // is a handful of large controls. A page of ranked lists needs a good
        // deal more separation than that, so most of it is put back under ink.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.30f),
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
                ),
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            item("heading") { Heading(state, onPeriodChange) }

            when {
                state.loading && summary == null -> item("loading") {
                    Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) {
                        CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
                    }
                }
                summary == null || summary.isEmpty -> item("empty") { EmptyReplay(state.period) }
                else -> {
                    item("cards") {
                        ReplayCardRow(
                            cards = summary.cards(),
                            holder = holder,
                            memberSince = state.memberSince,
                            onOpenStory = onOpenStory,
                        )
                    }
                    item("open") {
                        ReplayActionRow(DhvaniIcons.Play, "Play your Replay") {
                            onOpenStory(ReplayStoryPage.INTRO)
                        }
                    }

                    chart(
                        key = "songs",
                        title = topSongs,
                        rows = summary.songRows(CHART_LENGTH),
                        onClick = { index ->
                            summary.songs.getOrNull(index)?.let { onPlaySong(it.song) }
                        },
                    )
                    chart(
                        key = "artists",
                        title = topArtists,
                        rows = summary.artistRows(CHART_LENGTH),
                        circular = true,
                        onClick = { index ->
                            val artist = summary.artists.getOrNull(index) ?: return@chart
                            onOpenArtist(artist.browseId, artist.title)
                        },
                    )
                    chart(
                        key = "albums",
                        title = topAlbums,
                        rows = summary.albumRows(CHART_LENGTH),
                        onClick = { index ->
                            val album = summary.albums.getOrNull(index) ?: return@chart
                            onOpenAlbum(album.browseId, album.title, album.subtitle, album.artworkUrl)
                        },
                    )
                    if (summary.genres.isNotEmpty()) {
                        chart(
                            key = "genres",
                            title = topGenres,
                            rows = summary.genreRows(CHART_LENGTH),
                            onClick = {},
                        )
                    } else if (ArtistFacts.genresAvailable) {
                        item("genres-pending") {
                            Note(
                                text = "Genres are still being worked out. They fill in " +
                                    "as you listen, and the chart appears once there is " +
                                    "enough to rank.",
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER + 10.dp),
                            )
                        }
                    }

                    item("habits") { Habits(summary) }
                    item("archetypes") { ArchetypesSection(summary) }
                    item("clock") { ListeningClockSection(summary) }
                    item("quiz") { ReplayQuizSection(summary) }
                    item("history") { YourHistorySection(summary, holder) }
                    item("share") {
                        ReplayActionRow(Icons.Rounded.IosShare, "Share my Replay", onShare)
                    }
                }
            }
        }
    }
}

// ── Heading ─────────────────────────────────────────────────────────────────

@Composable
private fun Heading(state: ReplayState, onPeriodChange: (ReplayPeriod) -> Unit) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER + 10.dp)) {
        // Clear of the fade under the top bar, which runs a good way past the
        // bar itself — see [TopFadeBlur]. A release page has its sleeve up here
        // and is meant to be blurred; this page leads with type, and type read
        // through a blur reads as a rendering fault.
        //
        // Only far enough to reach the weak tail of that fade, not past the
        // whole of it: the ramp eases out, so almost all of the blur is in its
        // first third and clearing that is enough to keep the title crisp. The
        // rest was a screen's worth of nothing above the heading.
        Spacer(Modifier.height(48.dp))
        Text(
            text = "Replay",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
        Text(
            text = state.summary?.label ?: state.period.chip,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(14.dp))
        PeriodPicker(state.period, onPeriodChange)
        Spacer(Modifier.height(18.dp))
    }
}

/**
 * The three stretches a Replay can cover.
 *
 * Months and years rather than a date range, because that is the granularity the
 * listening is actually kept at — see [com.music.dhvani.data.stats.ListeningStats].
 * A "last 30 days" chip would have to be answered from monthly totals, which
 * would make it a lie for the first thirty days of every month.
 */
@Composable
private fun PeriodPicker(selected: ReplayPeriod, onSelect: (ReplayPeriod) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ReplayPeriod.entries.forEach { period ->
            val active = period == selected
            val background by animateColorAsState(
                if (active) Color.White.copy(alpha = 0.92f) else Color.Transparent,
                tween(160),
                label = "periodChip",
            )
            Text(
                text = period.chip,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.W700,
                color = if (active) Color.Black else Color.White.copy(alpha = 0.75f),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(background)
                    .clickable { onSelect(period) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

// ── The cards ───────────────────────────────────────────────────────────────

/**
 * The wallet of cards, wherever it is drawn.
 *
 * It lives on the Library page rather than here — see [ReplayScreen]'s note on
 * where each half of Replay belongs — but it is defined alongside the page it
 * summarises, because the two have to keep saying the same thing.
 */
@Composable
private fun ReplayCardRow(
    cards: List<ReplayHeroCard>,
    holder: String,
    memberSince: String?,
    onOpenStory: (ReplayStoryPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER + 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(cards, key = { it.label }) { card ->
            ReplayCreditCard(
                label = card.label,
                value = card.value,
                detail = card.detail,
                artworkUrl = card.artworkUrl,
                holder = holder,
                memberSince = memberSince,
                onClick = { onOpenStory(card.page) },
                modifier = Modifier.width(310.dp),
            )
        }
    }
}

/**
 * The two things this page can do, drawn the same way.
 *
 * They sit at either end of it and are the same kind of act — open the Replay,
 * send the Replay — so they have no business looking unalike. The share button
 * used to be a filled red slab, which on a page with no destructive control on
 * it was the loudest thing there and read like one.
 */
@Composable
private fun ReplayActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = PAGE_GUTTER + 10.dp, vertical = 18.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = DhvaniIcons.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
    }
}

// ── Charts ──────────────────────────────────────────────────────────────────

private fun LazyListScope.chart(
    key: String,
    title: String,
    rows: List<ReplayRow>,
    onClick: (Int) -> Unit,
    circular: Boolean = false,
) {
    if (rows.isEmpty()) return
    item("$key-title") { SectionTitle(title) }
    items(rows, key = { "$key-${it.key}" }) { row ->
        ReplayChartRow(row, circular) { onClick(row.rank - 1) }
    }
    item("$key-gap") { Spacer(Modifier.height(20.dp)) }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.W800,
        color = Color.White,
        modifier = Modifier.padding(
            start = PAGE_GUTTER + 10.dp,
            end = PAGE_GUTTER + 10.dp,
            top = 8.dp,
            bottom = 10.dp,
        ),
    )
}

@Composable
private fun ReplayChartRow(row: ReplayRow, circular: Boolean, onClick: () -> Unit) {
    val shape = if (circular) CircleShape else RoundedCornerShape(6.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER + 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankBadge(row.rank, AccentRed)
        if (row.artworkUrl != null) {
            AsyncImage(
                model = row.artworkUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(shape),
            )
        } else {
            InitialTile(row.title, 48.dp, shape)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.W600,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(row.subtitle, formatListening(row.ms))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (row.plays > 0) {
            Text(
                text = row.plays.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.45f),
            )
        }
    }
}

// ── Tail ────────────────────────────────────────────────────────────────────

@Composable
private fun Habits(summary: ReplaySummary) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER + 10.dp)) {
        SectionTitleInline("The shape of it")
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Songs", summary.distinctSongs.toString(), Modifier.weight(1f))
            StatTile("Artists", summary.distinctArtists.toString(), Modifier.weight(1f))
            StatTile("Albums", summary.distinctAlbums.toString(), Modifier.weight(1f))
        }
        summary.peakHour?.let {
            Spacer(Modifier.height(10.dp))
            Note("You listen most around ${formatHour(it)}.")
        }
        summary.busiestDay?.let {
            Spacer(Modifier.height(6.dp))
            Note(
                "Your biggest day was ${formatDay(it)} — " +
                    "${formatListening(summary.busiestDayMs)} of it.",
            )
        }
    }
}

@Composable
private fun SectionTitleInline(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.W800,
        color = Color.White,
        modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
    )
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.55f),
            letterSpacing = 1.sp,
        )
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.6f),
        modifier = modifier,
    )
}

private data class ArchetypeSpec(
    val label: String,
    val progress: Float,
    val ringColor: Color,
    val icon: ImageVector,
)

@Composable
private fun ArchetypesSection(summary: ReplaySummary) {
    val badges = remember(summary) {
        val plays = summary.songs.sumOf { it.plays }.coerceAtLeast(0)
        val artists = summary.distinctArtists.coerceAtLeast(0)
        val minutes = (summary.totalMs / 60_000L).toInt().coerceAtLeast(0)
        val topSongPlays = summary.songs.firstOrNull()?.plays ?: 0
        listOf(
            ArchetypeSpec("Sonic Explorer", (artists / 15f).coerceIn(0f, 1f), Color(0xFFF59E0B), Icons.Rounded.Explore),
            ArchetypeSpec("Obsessive", (topSongPlays / 10f).coerceIn(0f, 1f), Color(0xFF06B6D4), Icons.Rounded.RepeatOne),
            ArchetypeSpec("Loyalist", (plays / 25f).coerceIn(0f, 1f), Color(0xFFD946EF), Icons.Rounded.LocalFireDepartment),
            ArchetypeSpec("Marathon\nRunner", (minutes / 120f).coerceIn(0f, 1f), Color(0xFF22C55E), Icons.Rounded.Headphones),
            ArchetypeSpec("Collector", (summary.distinctSongs / 20f).coerceIn(0f, 1f), Color(0xFFA855F7), Icons.Rounded.LibraryMusic),
            ArchetypeSpec("Deep Diver", (summary.distinctAlbums / 10f).coerceIn(0f, 1f), Color(0xFFFBBF24), Icons.Rounded.Waves),
            ArchetypeSpec("Eclectic", (artists / 10f).coerceIn(0f, 1f), Color(0xFFEA580C), Icons.Rounded.Groups),
            ArchetypeSpec("Wanderer", (plays / 10f).coerceIn(0f, 1f), Color(0xFF2DD4BF), Icons.Rounded.Explore),
        )
    }
    val unlockedCount = badges.count { it.progress >= 1f }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionTitleInline("Your listening profile")
        SectionTitleInline("Archetypes")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF17161B))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "YOUR ARCHETYPES",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                    Text(
                        text = "Archetype collection",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Text(
                        text = "Earned by how you listen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.55f),
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DhvaniAppLogo()
                    Text(
                        text = "$unlockedCount of 8",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            }
            for (rowIndex in 0..1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    for (colIndex in 0..3) {
                        val spec = badges[rowIndex * 4 + colIndex]
                        val label = spec.label
                        val progress = spec.progress
                        val ringColor = spec.ringColor
                        val unlocked = progress >= 1f
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(58.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.12f),
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
                                    )
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * progress,
                                        useCenter = false,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = 3.dp.toPx(),
                                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                        ),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(if (unlocked) ringColor.copy(alpha = 0.85f) else Color(0xFF28272D)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = spec.icon,
                                        contentDescription = label,
                                        tint = Color.White.copy(alpha = if (unlocked) 1f else 0.70f),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = if (unlocked) 0.95f else 0.6f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningClockSection(summary: ReplaySummary) {
    val plays = summary.songs.sumOf { it.plays }.coerceAtLeast(0)
    val totalMinutes = (summary.totalMs / 60_000L).toInt().coerceAtLeast(0)
    val peakHour = summary.peakHour ?: 13
    val sessions = (plays / 4).coerceAtLeast(if (plays > 0) 1 else 0)
    val avgMinutes = if (sessions > 0) (totalMinutes / sessions).coerceAtLeast(1) else 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF17161B))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "LISTENING CLOCK",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f),
            )
            DhvaniAppLogo()
        }
        Text(
            text = "Your Listening Clock",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (hour in 0 until 24) {
                val fraction = if (hour == peakHour && plays > 0) 0.92f else if (hour in 10..21 && plays > 0) 0.14f else 0.06f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(fraction)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (hour == peakHour && plays > 0) Color(0xFFFDE68A)
                            else Color.White.copy(alpha = 0.16f),
                        ),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("12am", "6am", "12pm", "6pm", "11pm").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatTile("On weekends", "0%", Modifier.weight(1f))
            StatTile("Listening sessions", "$sessions", Modifier.weight(1f))
            StatTile("Average session", "${avgMinutes}m", Modifier.weight(1f))
        }
    }
}

private data class QuizQuestion(
    val prompt: String,
    val options: List<String>,
    val correctAnswer: String,
)

@Composable
private fun ReplayQuizSection(summary: ReplaySummary) {
    val questions = remember(summary) {
        buildList {
            val songOpts = summary.songs.take(4).map { it.song.title }.distinct()
            if (songOpts.size >= 2) {
                add(QuizQuestion("Which of these is your #1 most played song?", songOpts.shuffled(), songOpts.first()))
            }
            val artistOpts = summary.artists.take(4).map { it.title }.distinct()
            if (artistOpts.size >= 2) {
                add(QuizQuestion("Who is your #1 most played artist?", artistOpts.shuffled(), artistOpts.first()))
            }
            val albumOpts = summary.albums.take(4).map { it.title }.distinct()
            if (albumOpts.size >= 2) {
                add(QuizQuestion("Which of these is your #1 most played album?", albumOpts.shuffled(), albumOpts.first()))
            }
        }
    }
    if (questions.isEmpty()) return
    var questionIndex by remember(questions) { mutableStateOf(0) }
    val current = questions[questionIndex % questions.size]
    var selectedOption by remember(current) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF17161B))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "QUIZ",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f),
            )
            DhvaniAppLogo()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Test your knowledge",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            if (questions.size > 1) {
                Text(
                    text = "Next →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { questionIndex = (questionIndex + 1) % questions.size }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Text(
            text = current.prompt,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        current.options.forEach { option ->
            val isSelected = selectedOption == option
            val isCorrect = option == current.correctAnswer
            val borderColor = when {
                selectedOption == null -> Color.White.copy(alpha = 0.14f)
                isCorrect -> Color(0xFF22C55E)
                isSelected -> Color(0xFFEF4444)
                else -> Color.White.copy(alpha = 0.10f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = if (isSelected) 0.10f else 0.04f))
                    .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                    .clickable { selectedOption = option }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun YourHistorySection(summary: ReplaySummary, holder: String) {
    val listener = if (holder.isNotBlank()) holder.uppercase() else "DHVANI LISTENER"
    val totalMinutes = (summary.totalMs / 60_000L).toInt().coerceAtLeast(0)
    val items = listOf(
        Triple("All time", "ALL TIME", "$totalMinutes min · ${summary.songs.sumOf { it.plays }} plays"),
        Triple("This week", "WEEK", "$totalMinutes min · ${summary.songs.sumOf { it.plays }} plays"),
        Triple("2026", "YEAR", "$totalMinutes min · ${summary.songs.sumOf { it.plays }} plays"),
        Triple("Dec 2026", "MONTH", "$totalMinutes min · ${summary.songs.sumOf { it.plays }} plays"),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionTitleInline("Your history")
        items.forEach { (title, subtitle, stats) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF271E2E), Color(0xFF141317)),
                        ),
                    )
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "YOUR LISTENING EXPERIENCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    DhvaniAppLogo()
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
                Column {
                    Text(
                        text = listener,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Text(
                        text = stats,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DhvaniAppLogo(modifier: Modifier = Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            android.widget.ImageView(ctx).apply {
                setImageResource(R.mipmap.ic_launcher)
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            }
        },
        modifier = modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp)),
    )
}

@Composable
private fun EmptyReplay(period: ReplayPeriod) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = DhvaniIcons.Clock,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.4f),
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Not enough listening yet",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when (period) {
                ReplayPeriod.THIS_MONTH -> "There isn't much from this month yet. " +
                    "Try All time, or come back after a few more sessions."
                else -> "Play some music and your Replay builds itself — every " +
                    "minute is counted here on the device, and nothing is sent anywhere."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * How far down each chart the page goes.
 *
 * Five. Ten was the first guess and it made the page a scroll of forty rows
 * whose second half nobody has an opinion about — a top five is a result, and a
 * top ten is a list.
 */
private const val CHART_LENGTH = 5
