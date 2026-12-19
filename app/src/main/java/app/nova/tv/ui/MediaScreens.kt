package app.nova.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nova.tv.AppState
import app.nova.tv.Detail
import app.nova.tv.MediaTab
import app.nova.tv.data.Episode
import app.nova.tv.data.SeriesInfo
import app.nova.tv.data.SeriesItem
import app.nova.tv.data.VodInfo
import app.nova.tv.data.VodItem
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One tile in the poster grid: a movie or a series. */
private data class Tile(val key: String, val title: String, val image: String?, val rating: String?, val movie: VodItem?, val show: SeriesItem?)

@Composable
fun MoviesSection(state: AppState, grabFocus: Boolean) {
    val detail = state.detail
    if (detail != null) {
        BackHandler { state.detail = null }
        when (detail) {
            is Detail.MovieDetail -> MovieDetailPage(state, detail.item)
            is Detail.SeriesDetail ->
                if (Nova.style == UiStyle.Studio) StudioSeriesPage(state, detail.item) else SeriesDetailPage(state, detail.item)
        }
        return
    }

    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { state.loadMedia() }
    val gridState = rememberLazyGridState()

    val tiles: List<Tile> = remember(state.mediaTab, state.mediaCategoryId, state.vod, state.series, state.myList.toList()) {
        when (state.mediaTab) {
            MediaTab.Movies -> state.vod
                .let { l -> state.mediaCategoryId?.let { id -> l.filter { it.categoryId == id } } ?: l }
                .map { Tile("m${it.id}", it.name, it.poster, it.rating, it, null) }
            MediaTab.Series -> state.series
                .let { l -> state.mediaCategoryId?.let { id -> l.filter { it.categoryId == id } } ?: l }
                .map { Tile("s${it.id}", it.name, it.cover, it.rating, null, it) }
            MediaTab.MyList -> {
                val movies = state.vod.associateBy { "m${it.id}" }
                val shows = state.series.associateBy { "s${it.id}" }
                state.myList.mapNotNull { k ->
                    movies[k]?.let { Tile(k, it.name, it.poster, it.rating, it, null) }
                        ?: shows[k]?.let { Tile(k, it.name, it.cover, it.rating, null, it) }
                }
            }
        }
    }
    val cats = when (state.mediaTab) {
        MediaTab.Movies -> state.vodCategories
        MediaTab.Series -> state.seriesCategories
        MediaTab.MyList -> emptyList()
    }
    val firstTab = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (grabFocus) { delay(50); runCatching { firstTab.requestFocus() } } }

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 40.dp, top = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BigTab("Movies", state.mediaTab == MediaTab.Movies, Modifier.focusRequester(firstTab)) {
                state.mediaTab = MediaTab.Movies; state.mediaCategoryId = null; scope.launch { gridState.scrollToItem(0) }
            }
            Spacer(Modifier.width(24.dp))
            BigTab("Series", state.mediaTab == MediaTab.Series) {
                state.mediaTab = MediaTab.Series; state.mediaCategoryId = null; scope.launch { gridState.scrollToItem(0) }
            }
            Spacer(Modifier.width(24.dp))
            BigTab("My list", state.mediaTab == MediaTab.MyList) {
                state.mediaTab = MediaTab.MyList; state.mediaCategoryId = null; scope.launch { gridState.scrollToItem(0) }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (cats.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(end = 40.dp)) {
                item {
                    val total = if (state.mediaTab == MediaTab.Movies) state.vod.size else state.series.size
                    TvButton(
                        if (state.mediaCategoryId == null) "All  ${"%,d".format(total)}" else "All",
                        { state.mediaCategoryId = null; scope.launch { gridState.scrollToItem(0) } },
                        selected = state.mediaCategoryId == null,
                    )
                }
                items(cats, key = { it.id }) { c ->
                    TvButton(
                        c.name,
                        { state.mediaCategoryId = c.id; scope.launch { gridState.scrollToItem(0) } },
                        selected = state.mediaCategoryId == c.id,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        when {
            state.mediaLoading && !state.mediaLoaded -> Hint("Loading movies and series…")
            state.mediaError != null && !state.mediaLoaded -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Hint(state.mediaError ?: "")
                    TvButton("Try again", { scope.launch { state.loadMedia(force = true) } }, selected = true)
                }
            }
            tiles.isEmpty() -> Hint(
                when (state.mediaTab) {
                    MediaTab.MyList -> "Nothing here yet. Open a movie or series and choose \"+ My list\"."
                    else -> "Your provider has nothing here."
                }
            )
            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(118.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 60.dp, top = 4.dp, start = 4.dp, end = 4.dp),
            ) {
                items(tiles, key = { it.key }) { t ->
                    PosterCard(t.title, t.image, t.rating, progressFor(state, t)) {
                        state.detail = t.movie?.let { Detail.MovieDetail(it) } ?: t.show?.let { Detail.SeriesDetail(it) }
                    }
                }
            }
        }
    }
}

private fun progressFor(state: AppState, t: Tile): Float? {
    val p = state.progress[t.key] ?: return null
    if (t.movie == null || p[1] <= 0) return null
    return (p[0].toFloat() / p[1]).coerceIn(0f, 1f)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = Nova.Body.copy(color = Nova.Muted, fontSize = 16.sp), modifier = Modifier.padding(top = 20.dp, start = 4.dp))
}

@Composable
fun BigTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Nova.Surface2 else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, style = Nova.Title.copy(fontSize = 24.sp, color = if (selected || focused) Nova.Text else Nova.Dim))
    }
}

@Composable
fun PosterCard(title: String, image: String?, rating: String?, progress: Float?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                .background(Nova.Surface2)
                .clickable(interactionSource = source, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                title, style = Nova.Small.copy(color = Nova.Muted, fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center, maxLines = 4, modifier = Modifier.padding(8.dp),
            )
            if (image != null) {
                AsyncImage(
                    model = image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (focused) 3.dp else 0.dp).clip(RoundedCornerShape(8.dp)),
                )
            }
            if (progress != null) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp).height(3.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Nova.Accent))
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            title,
            style = Nova.Small.copy(color = if (focused) Color.White else Color(0xFFC8C8CC), fontSize = 12.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (rating != null) Text("★ $rating", style = Nova.Small.copy(fontSize = 11.sp, color = Nova.Dim))
    }
}

// ---------------------------------------------------------------- movie page

@Composable
private fun MovieDetailPage(state: AppState, item: VodItem) {
    var info by remember(item.id) { mutableStateOf<VodInfo?>(null) }
    LaunchedEffect(item.id) { info = state.api?.vodInfo(item.id) }
    val key = "m${item.id}"
    val resume = state.resumeAt(key)
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { playFocus.requestFocus() } }

    DetailFrame(backdrop = info?.backdrop, poster = item.poster, title = item.name) {
        val meta = listOfNotNull(
            info?.year, info?.genre,
            item.rating?.let { "★ $it" },
            info?.durationSecs?.takeIf { it > 0 }?.let { fmtDur(it * 1000L) },
        ).joinToString("  ·  ")
        if (meta.isNotEmpty()) Text(meta, style = Nova.Body.copy(color = Color(0xFFC8C8CC)))
        Spacer(Modifier.height(12.dp))
        Text(
            info?.plot?.ifBlank { null } ?: if (info == null) "Loading…" else "No description.",
            style = Nova.Body.copy(color = Color(0xFFDADADF), fontSize = 15.sp),
            maxLines = 6, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (resume > 0) {
                TvButton("▶  Resume from ${fmtDur(resume)}", { state.playMovie(item, resume) }, Modifier.focusRequester(playFocus), selected = true)
                TvButton("Start over", { state.playMovie(item, 0) }, selected = true)
            } else {
                TvButton("▶  Play", { state.playMovie(item, 0) }, Modifier.focusRequester(playFocus), selected = true)
            }
            TvButton(if (state.inMyList(key)) "✓  My list" else "+  My list", { state.toggleMyList(key) }, selected = true)
            LikeButtons(state, key)
        }
    }
}

/** Thumbs down / thumbs up, saved per profile. */
@Composable
fun LikeButtons(state: AppState, key: String) {
    val v = state.likes[key]
    TvButton(if (v == -1) "👎 Not for me" else "👎", { state.setLike(key, -1) }, selected = v == -1)
    TvButton(if (v == 1) "👍 Liked" else "👍", { state.setLike(key, 1) }, selected = v == 1)
}

// ---------------------------------------------------------------- series page

@Composable
private fun SeriesDetailPage(state: AppState, item: SeriesItem) {
    var info by remember(item.id) { mutableStateOf<SeriesInfo?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        info = state.api?.seriesInfo(item.id)
        failed = info == null
    }
    val all: List<Episode> = remember(info) { info?.seasons?.values?.flatten().orEmpty() }
    val lastEpId = state.progress["s${item.id}"]?.get(0)?.toInt()
    val lastEp = all.firstOrNull { it.id == lastEpId }
    var season by remember(item.id) { mutableStateOf<Int?>(null) }
    val seasonShown = season ?: lastEp?.season ?: info?.seasons?.keys?.firstOrNull()
    val key = "s${item.id}"
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(info) { if (info != null) { delay(50); runCatching { playFocus.requestFocus() } } }

    fun startOf(ep: Episode): Long = state.resumeAt("e${ep.id}")

    DetailFrame(backdrop = info?.backdrop, poster = item.cover, title = item.name) {
        val meta = listOfNotNull(
            item.year, item.rating?.let { "★ $it" },
            info?.seasons?.size?.takeIf { it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
        ).joinToString("  ·  ")
        if (meta.isNotEmpty()) Text(meta, style = Nova.Body.copy(color = Color(0xFFC8C8CC)))
        Spacer(Modifier.height(10.dp))
        Text(
            (info?.plot ?: "").ifBlank { item.plot }.ifBlank { if (info == null && !failed) "Loading…" else "" },
            style = Nova.Body.copy(color = Color(0xFFDADADF), fontSize = 15.sp),
            maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(14.dp))
        if (failed) Text("Couldn't load the episodes. Try again later.", style = Nova.Body.copy(color = Nova.Accent))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val first = lastEp ?: all.firstOrNull()
            if (first != null) {
                TvButton(
                    if (lastEp != null) "▶  Continue S${lastEp.season} E${lastEp.number}" else "▶  Play S${first.season} E${first.number}",
                    { state.playEpisode(item, first, all, startOf(first)) },
                    Modifier.focusRequester(playFocus), selected = true,
                )
            }
            TvButton(if (state.inMyList(key)) "✓  My list" else "+  My list", { state.toggleMyList(key) }, selected = true)
        }
        val seasons = info?.seasons?.keys?.toList().orEmpty()
        if (seasons.size > 1) {
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(seasons) { s ->
                    TvButton("Season $s", { season = s }, selected = s == seasonShown)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val eps = seasonShown?.let { info?.seasons?.get(it) }.orEmpty()
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(eps, key = { it.id }) { ep ->
                EpisodeRow(state, ep) { state.playEpisode(item, ep, all, startOf(ep)) }
            }
        }
    }
}

@Composable
private fun EpisodeRow(state: AppState, ep: Episode, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val p = state.progress["e${ep.id}"]
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "E${ep.number}", style = Nova.Small.copy(color = if (focused) Color.DarkGray else Nova.Dim, fontSize = 13.sp),
            modifier = Modifier.width(44.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                ep.title, style = Nova.Body.copy(color = if (focused) Color.Black else Color.White, fontWeight = FontWeight.SemiBold),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (p != null && p[1] > 0) {
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(160.dp).height(3.dp).background(if (focused) Color(0x33000000) else Color(0x44FFFFFF))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((p[0].toFloat() / p[1]).coerceIn(0f, 1f)).background(Nova.Accent))
                }
            }
        }
        if (ep.durationSecs > 0) {
            Text("${ep.durationSecs / 60} min", style = Nova.Small.copy(color = if (focused) Color.DarkGray else Nova.Muted))
        }
    }
}

@Composable
private fun DetailFrame(backdrop: String?, poster: String?, title: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        if (backdrop != null) {
            AsyncImage(
                model = backdrop, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.35f),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color.Black, Color(0xE6000000), Color(0x66000000)))
            )
        )
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 48.dp, top = 36.dp)) {
            Box(
                Modifier.width(170.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Nova.Surface2),
                contentAlignment = Alignment.Center,
            ) {
                Text(title, style = Nova.Small, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                if (poster != null) {
                    AsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text(title, style = Nova.Title.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}
