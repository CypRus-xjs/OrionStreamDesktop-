package com.lagradost.cloudstream4.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import com.lagradost.cloudstream4.ui.components.ShiopaIcon
import com.lagradost.cloudstream4.ui.components.displayMediaType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.LoadResponse.Companion.getImdbId
import com.lagradost.cloudstream3.LoadResponse.Companion.getMalId
import com.lagradost.cloudstream3.LoadResponse.Companion.getTMDbId
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream4.core.BookmarkItem
import com.lagradost.cloudstream4.core.BookmarkStatus
import com.lagradost.cloudstream4.core.DesktopStorage
import com.lagradost.cloudstream4.core.NotificationService
import com.lagradost.cloudstream4.downloads.DesktopDownloadManager
import com.lagradost.cloudstream4.navigation.NavDestination
import com.lagradost.cloudstream4.navigation.NavigationManager
import com.lagradost.cloudstream4.navigation.PlaybackSource
import com.lagradost.cloudstream4.navigation.handleSourceListKey
import com.lagradost.cloudstream4.navigation.sortPlaybackSources
import com.lagradost.cloudstream4.ui.components.ErrorView
import com.lagradost.cloudstream4.ui.components.LoadingView
import com.lagradost.cloudstream4.ui.theme.ShiopaSpacing
import com.lagradost.cloudstream4.ui.theme.ShiopaStyle
import com.lagradost.cloudstream4.ui.theme.screenScrim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun MediaDetailsScreen(
    url: String,
    apiName: String,
    initialTitle: String? = null,
    initialPosterUrl: String? = null,
    resumePositionMs: Long = 0L,
    resumeEpisodeIndex: Int? = null,
    resumeSeasonIndex: Int? = null,
    resumeEpisodeTitle: String? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var mediaResponse by remember { mutableStateOf<LoadResponse?>(null) }

    var selectedSeason by remember { mutableIntStateOf(1) }
    var detailsRequestId by remember { mutableIntStateOf(0) }
    var identityWarning by remember { mutableStateOf<String?>(null) }
    var titleCandidates by remember { mutableStateOf<List<SearchResponse>?>(null) }
    var findingTitle by remember { mutableStateOf(false) }
    var bookmarkStatus by remember {
        mutableStateOf(DesktopStorage.getBookmark(url, apiName)?.status)
    }

    // Source resolution state
    var isResolvingSources by remember { mutableStateOf(false) }
    var sourceError by remember { mutableStateOf<String?>(null) }
    var resolvingEpisode by remember { mutableStateOf<Episode?>(null) }
    val foundSources = remember { mutableStateListOf<ExtractorLink>() }
    var showSourcesDialog by remember { mutableStateOf(false) }
    var pendingResumePositionMs by remember(url, apiName, resumePositionMs) {
        mutableStateOf(resumePositionMs.takeIf { it > 5_000L })
    }
    var resumeAttempted by remember(url, apiName, resumePositionMs) { mutableStateOf(false) }

    fun loadDetails() {
        isLoading = true
        errorMsg = null
        identityWarning = null
        titleCandidates = null
        findingTitle = false
        // Guard against out-of-order loads: loadDetails launches into the
        // screen scope, so LaunchedEffect cancellation on navigation does NOT
        // stop an in-flight load — without this id, the slowest load wins and
        // a previously clicked title can paint over the current page.
        val requestId = ++detailsRequestId
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val api = APIHolder.getApiFromNameNull(apiName)
                        ?: APIHolder.allProviders.firstOrNull { it.name == apiName }
                        ?: throw IllegalStateException("Provider $apiName is not loaded. Enable it in Extensions and retry.")

                    val result = api.load(url)
                    withContext(Dispatchers.Main) {
                        if (requestId != detailsRequestId) return@withContext
                        if (result != null) {
                            // Identity gate: the clicked card's provider, URL,
                            // title, and poster must match what actually loaded.
                            // A mismatch means the click would open a different
                            // title — surface a recoverable error instead of
                            // opening it silently.
                            when (val check = validateLoadedIdentity(
                                apiName, url, initialTitle, initialPosterUrl,
                                result.apiName, result.url, result.name, result.posterUrl,
                                siteBaseUrl = api.mainUrl
                            )) {
                                is DetailIdentityCheck.Match -> mediaResponse = result
                                is DetailIdentityCheck.ProviderMismatch -> {
                                    System.err.println(
                                        "Detail identity mismatch: expected provider " +
                                            "${check.expectedApi} but loaded ${check.actualApi}"
                                    )
                                    errorMsg = "Opened the wrong title: this page came from " +
                                        "“${check.actualApi}” instead of “${check.expectedApi}”. " +
                                        "Please retry or pick the result again."
                                }
                                is DetailIdentityCheck.TitleMismatch -> {
                                    // Same provider and URL, conflicting titles: the
                                    // provider's own catalog is cross-wired for this
                                    // entry (proven live: search "Dark" vs loaded
                                    // "Dark Shadows" on one URL). Blocking would
                                    // hide playable content, so open the page and
                                    // say plainly what happened instead.
                                    System.err.println(
                                        "Detail identity mismatch: expected “${check.expectedTitle}” " +
                                            "but loaded “${check.actualTitle}” ($apiName)"
                                    )
                                    mediaResponse = result
                                    identityWarning = "You searched for “${check.expectedTitle}”, " +
                                        "but this provider page is titled “${check.actualTitle}”. " +
                                        "Content below comes from that page."
                                }
                            }
                        } else {
                            errorMsg = "Provider returned no details."
                        }
                        isLoading = false
                    }
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    if (requestId != detailsRequestId) return@withContext
                    errorMsg = e.message ?: "Failed to load details"
                    isLoading = false
                }
            }
        }
    }

    LaunchedEffect(url, apiName) {
        loadDetails()
    }

    fun startResolvingLinks(
        ep: Episode? = null,
        resumeAtMs: Long? = if (ep == null) pendingResumePositionMs else null
    ) {
        pendingResumePositionMs = resumeAtMs?.takeIf { it > 5_000L }
        resolvingEpisode = ep
        isResolvingSources = true
        sourceError = null
        foundSources.clear()
        showSourcesDialog = true

        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val api = APIHolder.getApiFromNameNull(apiName)
                        ?: APIHolder.allProviders.firstOrNull { it.name == apiName }
                        ?: throw IllegalStateException("Provider $apiName is not loaded. Enable it in Extensions and retry.")

                    val dataToLoad = ep?.data ?: (mediaResponse as? MovieLoadResponse)?.dataUrl ?: url

                    api.loadLinks(
                        data = dataToLoad,
                        isCasting = false,
                        subtitleCallback = { },
                        callback = { link ->
                            scope.launch(Dispatchers.Main) {
                                if (foundSources.none { it.url == link.url }) {
                                    foundSources.add(link)
                                }
                            }
                        }
                    )
                }
            } catch (e: Throwable) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    sourceError = "${e::class.simpleName}: ${e.message ?: "The provider could not resolve links."}"
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isResolvingSources = false
                }
            }
        }
    }

    if (isLoading) {
        LoadingView(message = "Loading media details...")
        return
    }

    if (errorMsg != null || mediaResponse == null) {
        ErrorView(
            title = "Could not load details",
            details = errorMsg,
            onRetry = { loadDetails() }
        )
        return
    }

    val item = mediaResponse!!
    val title = item.name
    val poster = item.posterUrl ?: initialPosterUrl
    val plot = item.plot
    val year = item.year
    val rating = item.score?.toDouble(10)
    val duration = item.duration

    val episodes = (item as? TvSeriesLoadResponse)?.episodes ?: emptyList()
    val availableSeasons = episodes.mapNotNull { it.season }.distinct().sorted()

    fun playResolvedSource(source: ExtractorLink, startAtMs: Long = 0L) {
        val episode = resolvingEpisode
        // Continue Watching is a one-shot navigation request. Clear it from
        // the underlying details entry before pushing Player, or Back recreates
        // this screen with the old resume payload and auto-starts the episode
        // again, making it feel impossible to leave playback.
        NavigationManager.consumeCurrentResumeIntent(url, apiName)
        NavigationManager.navigate(
            NavDestination.Player(
                url = url,
                title = title,
                episodeTitle = episode?.name,
                mediaUrl = source.url,
                mediaHeaders = source.getAllHeaders(),
                apiName = apiName,
                episodeIndex = episode?.episode,
                seasonIndex = episode?.season,
                startPositionMs = startAtMs,
                posterUrl = poster,
                tvTypeName = item.type.name,
                year = (item as? MovieLoadResponse)?.year ?: (item as? TvSeriesLoadResponse)?.year,
                malId = item.getMalId()?.toIntOrNull(),
                tmdbId = item.getTMDbId(),
                imdbId = item.getImdbId(),
                absoluteEpisodeIndex = episode?.let { ep ->
                    episodes.indexOfFirst { it.season == ep.season && it.episode == ep.episode }
                        .takeIf { it >= 0 }?.plus(1)
                },
                hasNextEpisode = episode?.let { ep ->
                    val idx = episodes.indexOfFirst { it.season == ep.season && it.episode == ep.episode }
                    idx >= 0 && idx < episodes.size - 1
                } == true,
                sources = sortPlaybackSources(foundSources.toList(), { it.name }, { it.quality }).map {
                    PlaybackSource(
                        it.name, it.url, it.quality,
                        if (it.isM3u8) "HLS" else if (it.isDash) "DASH" else "Direct",
                        it.getAllHeaders()
                    )
                }
            )
        )
    }

    LaunchedEffect(mediaResponse, resumePositionMs, resumeEpisodeIndex, resumeSeasonIndex, resumeEpisodeTitle) {
        if (resumePositionMs <= 5_000L || resumeAttempted) return@LaunchedEffect
        resumeAttempted = true
        val resumeEpisode = if (item is TvSeriesLoadResponse) {
            episodes.firstOrNull { episode ->
                if (resumeEpisodeIndex != null) {
                    episode.episode == resumeEpisodeIndex &&
                        (resumeSeasonIndex == null || episode.season == resumeSeasonIndex)
                } else {
                    !resumeEpisodeTitle.isNullOrBlank() && episode.name.equals(resumeEpisodeTitle, ignoreCase = true)
                }
            }
        } else null

        if (item is TvSeriesLoadResponse && resumeEpisode == null) {
            pendingResumePositionMs = null
            NotificationService.warning(
                "Could not resume saved episode",
                "The saved season and episode could not be found. Open the episode list and choose an episode to play."
            )
            return@LaunchedEffect
        }
        startResolvingLinks(resumeEpisode, resumePositionMs)
    }

    LaunchedEffect(pendingResumePositionMs) {
        val resumeAt = pendingResumePositionMs ?: return@LaunchedEffect
        // Continue as soon as the first playable mirror is available. Give the
        // provider a brief moment to return nearby mirrors so quality selection
        // can still choose the best result without waiting for every resolver.
        // Also finish when resolution completes with zero links. Without this,
        // the saved resume intent stays armed and can unexpectedly autoplay an
        // older episode after the user manually chooses another one later.
        // Wait until the resume-triggered link request has actually started;
        // otherwise the initial idle state could consume the request too soon.
        snapshotFlow { isResolvingSources || foundSources.isNotEmpty() }.first { it }
        snapshotFlow { foundSources.isNotEmpty() || !isResolvingSources }.first { it }
        if (pendingResumePositionMs != resumeAt) return@LaunchedEffect
        if (foundSources.isEmpty()) {
            pendingResumePositionMs = null
            return@LaunchedEffect
        }
        delay(300)
        if (pendingResumePositionMs != resumeAt) return@LaunchedEffect
        val sources = foundSources.toList()
        val sdrSources = sources.filter { source ->
            val label = "${source.name} ${source.source}".lowercase()
            listOf("hdr", "dolby vision", "dolbyvision", " dv ", "hdr10", "hlg")
                .none(label::contains) && !Regex("\\bdv\\b").containsMatchIn(label)
        }
        val source = sdrSources.firstOrNull { it.quality == 1080 }
            ?: sdrSources.filter { it.quality in 1..1080 }.maxByOrNull { it.quality }
            ?: sdrSources.minByOrNull { it.quality }
            ?: sources.filter { it.quality in 1..1080 }.minByOrNull { it.quality }
            ?: sources.minByOrNull { it.quality }
            ?: return@LaunchedEffect
        pendingResumePositionMs = null
        showSourcesDialog = false
        playResolvedSource(source, resumeAt)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().screenScrim()) {
        val isNarrow = maxWidth < 900.dp
        val pageInset = if (isNarrow) 20.dp else 44.dp
        val wideFacts = maxWidth >= 1180.dp
        var detailsTab by remember(title) { mutableIntStateOf(0) }
        val hasEpisodes = episodes.isNotEmpty()

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            // 1. Backdrop hero: full-bleed art with the title facts on a veil.
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isNarrow) 220.dp else 340.dp)
                ) {
                    if (!poster.isNullOrBlank()) {
                        AsyncImage(
                            model = poster,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(ShiopaStyle.SurfaceRaised, ShiopaStyle.CanvasBlack)
                                    )
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x33070A0F),
                                        Color(0xA6070A0F),
                                        ShiopaStyle.CanvasBlack
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xC2070A0F), Color(0x4D070A0F), Color.Transparent)
                                )
                            )
                    )

                    // Badges sit on the veil, as in the preview.
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = pageInset, end = pageInset, bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailChip(
                            text = "● $apiName",
                            color = Color(0xFFA78BFA),
                            border = ShiopaStyle.AccentPurple.copy(alpha = 0.35f),
                            background = ShiopaStyle.AccentPurple.copy(alpha = 0.14f)
                        )
                        val typeLabel = item.type?.name?.let(::displayMediaType)
                        if (!typeLabel.isNullOrBlank()) DetailChip(text = typeLabel)
                        if (year != null && year > 0) DetailChip(text = year.toString())
                        if (duration != null && duration > 0) DetailChip(text = "${duration}m")
                    }
                }
            }

            // 2. Poster column + title column, side by side.
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = pageInset, end = pageInset, top = 18.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.width(if (isNarrow) 132.dp else 300.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .shadow(20.dp, RoundedCornerShape(20.dp))
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, ShiopaStyle.GlassBorder, RoundedCornerShape(20.dp))
                                .background(ShiopaStyle.CardBackground)
                        ) {
                            if (!poster.isNullOrBlank()) {
                                AsyncImage(
                                    model = poster,
                                    contentDescription = "$title poster",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(ShiopaStyle.CornerMd)
                                    .background(ShiopaStyle.AccentGradient)
                                    .clickable {
                                        if (hasEpisodes) {
                                            startResolvingLinks(episodes.firstOrNull())
                                        } else {
                                            startResolvingLinks()
                                        }
                                    }
                                    .pointerHoverIcon(PointerIcon.Hand),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("▶", fontSize = 12.sp, color = ShiopaStyle.TextOnAccent)
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        "Play",
                                        color = ShiopaStyle.TextOnAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }

                            var showBookmarkMenu by remember { mutableStateOf(false) }
                            Box {
                                DetailIconAction(
                                    glyph = "＋",
                                    icon = if (bookmarkStatus != null) ShiopaIcon.Check else ShiopaIcon.Plus,
                                    onClick = { showBookmarkMenu = true }
                                )
                                DropdownMenu(
                                    expanded = showBookmarkMenu,
                                    onDismissRequest = { showBookmarkMenu = false }
                                ) {
                                    for (status in BookmarkStatus.values()) {
                                        DropdownMenuItem(
                                            text = { Text(status.name.replace("_", " ")) },
                                            onClick = {
                                                bookmarkStatus = status
                                                DesktopStorage.saveBookmark(
                                                    BookmarkItem(
                                                        url = url,
                                                        apiName = apiName,
                                                        title = title,
                                                        posterUrl = poster,
                                                        year = year,
                                                        status = status
                                                    )
                                                )
                                                NotificationService.success("Added to ${status.name.replace("_", " ")}")
                                                showBookmarkMenu = false
                                            }
                                        )
                                    }
                                    if (bookmarkStatus != null) {
                                        DropdownMenuItem(
                                            text = { Text("Remove from List", color = MaterialTheme.colorScheme.error) },
                                            onClick = {
                                                bookmarkStatus = null
                                                DesktopStorage.removeBookmark(url, apiName)
                                                NotificationService.info("Removed from Watchlist")
                                                showBookmarkMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            DetailIconAction(
                                glyph = "↓",
                                icon = ShiopaIcon.Downloads,
                                onClick = {
                                    if (hasEpisodes) {
                                        startResolvingLinks(episodes.firstOrNull())
                                    } else {
                                        startResolvingLinks()
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Source: $apiName",
                            fontSize = 11.sp,
                            color = ShiopaStyle.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(if (isNarrow) 18.dp else 34.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = if (isNarrow) 24.sp else 46.sp,
                            lineHeight = if (isNarrow) 28.sp else 50.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.8).sp,
                            color = ShiopaStyle.TextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (rating != null && rating > 0) {
                                ScoreRing(value = rating * 10.0)
                                Text(
                                    text = "★ ${"%.1f".format(rating)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ShiopaStyle.AccentGold
                                )
                            }
                            if (year != null && year > 0) {
                                Text(
                                    text = "$year",
                                    fontSize = 13.sp,
                                    color = ShiopaStyle.TextSecondary
                                )
                            }
                            if (duration != null && duration > 0) {
                                Text(
                                    text = if (duration >= 60) "${duration / 60}h ${duration % 60}m" else "${duration}m",
                                    fontSize = 13.sp,
                                    color = ShiopaStyle.TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Tab strip
                        val tabDensity = LocalDensity.current
                        Column {
                            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                                val tabs = buildList {
                                    add("Overview")
                                    if (hasEpisodes) add("Episodes")
                                }
                                tabs.forEachIndexed { index, label ->
                                    val selected = detailsTab == index
                                    // The underline is measured from the label itself, so
                                    // it always spans exactly the tab text.
                                    var labelWidth by remember(index) { mutableStateOf(0.dp) }
                                    Column(
                                        modifier = Modifier
                                            .clickable { detailsTab = index }
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .padding(bottom = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = if (index == 1) "$label (${episodes.size})" else label,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) ShiopaStyle.TextPrimary else ShiopaStyle.TextSecondary,
                                            modifier = Modifier.onSizeChanged {
                                                labelWidth = with(tabDensity) { it.width.toDp() }
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(labelWidth)
                                                .height(2.dp)
                                                .background(
                                                    if (selected) ShiopaStyle.AccentMain else Color.Transparent
                                                )
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(ShiopaStyle.Divider)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        if (detailsTab == 0) {
                            if (isNarrow) {
                                Column {
                                    OverviewProse(plot)
                                    Spacer(modifier = Modifier.height(18.dp))
                                    DetailsFacts(
                                        rows = buildList {
                                            add("Provider" to apiName)
                                            item.type?.name?.let(::displayMediaType)?.let { add("Type" to it) }
                                            if (year != null && year > 0) add("Release" to year.toString())
                                            if (duration != null && duration > 0) add("Runtime" to "${duration} min")
                                            if (availableSeasons.isNotEmpty()) add("Seasons" to availableSeasons.size.toString())
                                            if (hasEpisodes) add("Episodes" to episodes.size.toString())
                                        }
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        OverviewProse(plot)
                                    }
                                    Spacer(modifier = Modifier.width(30.dp))
                                    DetailsFacts(
                                        rows = buildList {
                                            add("Provider" to apiName)
                                            item.type?.name?.let(::displayMediaType)?.let { add("Type" to it) }
                                            if (year != null && year > 0) add("Release" to year.toString())
                                            if (duration != null && duration > 0) add("Runtime" to "${duration} min")
                                            if (availableSeasons.isNotEmpty()) add("Seasons" to availableSeasons.size.toString())
                                            if (hasEpisodes) add("Episodes" to episodes.size.toString())
                                        },
                                        modifier = Modifier.width(if (wideFacts) 320.dp else 240.dp)
                                    )
                                }
                            }
                        } else {
                            if (availableSeasons.size > 1) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (seasonNum in availableSeasons) {
                                        val selected = seasonNum == selectedSeason
                                        Box(
                                            modifier = Modifier
                                                .clip(ShiopaStyle.CornerMd)
                                                .background(
                                                    if (selected) ShiopaStyle.SurfaceHover else Color.Transparent
                                                )
                                                .border(
                                                    1.dp,
                                                    if (selected) ShiopaStyle.GlassBorderHover else ShiopaStyle.GlassBorder,
                                                    ShiopaStyle.CornerMd
                                                )
                                                .clickable { selectedSeason = seasonNum }
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "Season $seasonNum",
                                                fontSize = 12.5.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) ShiopaStyle.TextPrimary else ShiopaStyle.TextSecondary
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                            val filteredEpisodes = episodes.filter { it.season == null || it.season == selectedSeason }
                            Spacer(modifier = Modifier.height(2.dp))
                            for (ep in filteredEpisodes) {
                                EpisodeRowItem(
                                    episode = ep,
                                    showDescription = !isNarrow,
                                    onPlayClick = { startResolvingLinks(ep) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(56.dp)) }
        }

        // Cross-wired provider entry: same URL, conflicting titles. The page
        // opens (its episodes and sources are usable — season/episode choice
        // stays entirely with the viewer) with this plain warning. The
        // optional lookup below re-searches the SAME provider for the exact
        // clicked title so the viewer can pick the right entry themselves.
        if (identityWarning != null) {
            Box(
                modifier = Modifier.align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    color = Color(0xCC1A1A22),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.border(1.dp, Color(0x66F59E0B), RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = identityWarning!!,
                                color = Color(0xFFFBBF24),
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { identityWarning = null }) {
                                Text("Dismiss", color = Color.White, fontSize = 12.sp)
                            }
                        }
                        if (!initialTitle.isNullOrBlank() && titleCandidates == null && !findingTitle) {
                            TextButton(onClick = {
                                findingTitle = true
                                scope.launch {
                                    val found = withContext(Dispatchers.IO) {
                                        try {
                                            val searchApi = APIHolder.getApiFromNameNull(apiName)
                                                ?: return@withContext null
                                            val res = withTimeoutOrNull(15_000L) {
                                                searchApi.search(initialTitle, 1)?.items.orEmpty()
                                            }
                                            pickExactTitleMatches(res.orEmpty(), initialTitle, url)
                                        } catch (_: Throwable) {
                                            null
                                        }
                                    }
                                    findingTitle = false
                                    titleCandidates = found
                                }
                            }) {
                                Text("Find exact title", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (findingTitle) {
                            Text("Searching this provider for the exact title…", color = ShiopaStyle.TextMuted, fontSize = 12.sp)
                        }
                        titleCandidates?.let { candidates ->
                            if (candidates.isEmpty()) {
                                Text(
                                    "No exact title match on this provider.",
                                    color = ShiopaStyle.TextMuted,
                                    fontSize = 12.sp
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Pick the right entry:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    for (candidate in candidates) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                NavigationManager.navigate(mediaDetailsDestination(candidate))
                                            }
                                        ) {
                                            Text(
                                                text = candidate.name,
                                                color = Color.White,
                                                fontSize = 12.5.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text("Open →", color = ShiopaStyle.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // High-end Streaming Sources Dialog
    if (showSourcesDialog) {
        val sortedSources = sortPlaybackSources(foundSources.toList(), { it.name }, { it.quality })
        AlertDialog(
            onDismissRequest = { showSourcesDialog = false },
            modifier = Modifier.widthIn(max = 640.dp),
            containerColor = Color(0xFF10121D),
            shape = RoundedCornerShape(18.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE50914)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Available Streams",
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = Color.White
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isResolvingSources && foundSources.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth().padding(28.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = ShiopaStyle.AccentGreen)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text("Extracting video links from provider...", color = Color.White, fontSize = 13.sp)
                        }
                    } else if (foundSources.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x1AE11D48))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = sourceError ?: "No streaming links found. Try another extension provider.",
                                color = Color(0xFFFB7185),
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Text(
                            text = "${sortedSources.size} high-definition mirrors resolved:",
                            fontSize = 12.sp,
                            color = ShiopaStyle.TextSecondary,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        Text(
                            text = "Recommended for most PCs: SDR 1080p when available. 4K/HDR sources remain selectable.",
                            fontSize = 11.sp,
                            color = ShiopaStyle.TextMuted,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )

                        // Scroll state is keyed by title/episode so switching content
                        // starts at the top; incremental link arrivals keep position.
                        val sourceListFocus = remember { FocusRequester() }
                        val sourceListState = remember(url, apiName, resolvingEpisode) { LazyListState() }
                        LaunchedEffect(showSourcesDialog) {
                            if (showSourcesDialog) {
                                sourceListState.scrollToItem(0)
                                runCatching { sourceListFocus.requestFocus() }
                            }
                        }
                        // List and scrollbar share one measured viewport capped to the
                        // actual dialog space: no dead area, no desync in normal /
                        // maximized / fullscreen / resized windows.
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val sourceViewportMax = (maxHeight * 0.62f).coerceIn(240.dp, 560.dp)
                            val sourceLayout = sourceListState.layoutInfo
                            val totalStreams = sourceLayout.totalItemsCount
                            val firstStreamIdx = sourceLayout.visibleItemsInfo.firstOrNull()?.index ?: 0
                            val lastStreamIdx = sourceLayout.visibleItemsInfo.lastOrNull()?.index ?: -1
                            if (firstStreamIdx > 0) {
                                Text(
                                    text = "↑ Scroll up — $firstStreamIdx above",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ShiopaStyle.AccentMain,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                            // Overlay pattern: the list determines the height (wraps
                            // when short, capped when long); the scrollbar is sized
                            // to the list's MEASURED height, never the dialog's, so
                            // no dead area and the thumb tracks the viewport.
                            // Shown only when the content actually scrolls.
                            var sourceListHeightPx by remember { mutableIntStateOf(0) }
                            val sourceScrollable = sourceListState.canScrollForward || sourceListState.canScrollBackward
                            Box(modifier = Modifier.fillMaxWidth()) {
                            LazyColumn(
                                state = sourceListState,
                                modifier = Modifier.fillMaxWidth().heightIn(max = sourceViewportMax)
                                    .onSizeChanged { sourceListHeightPx = it.height }
                                    .focusRequester(sourceListFocus).focusable()
                                    .onPreviewKeyEvent { handleSourceListKey(it, sourceListState, scope) },
                                contentPadding = PaddingValues(end = 16.dp, top = 2.dp, bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                            items(sortedSources, key = { it.url }) { source ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ShiopaStyle.GlassSurface)
                                    .border(1.dp, ShiopaStyle.GlassBorder, RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(
                                            text = source.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color(0x2210B981))
                                                    .border(1.dp, ShiopaStyle.AccentGreen, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "${source.quality}p",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ShiopaStyle.AccentGreen
                                                )
                                            }
                                            Text(
                                                text = if (source.isM3u8) "HLS Stream" else "Direct Video",
                                                fontSize = 11.5.sp,
                                                color = ShiopaStyle.TextMuted
                                            )
                                            if (source.url == sortedSources.firstOrNull()?.url) {
                                                Text(
                                                    text = "Recommended",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ShiopaStyle.AccentMain
                                                )
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(ShiopaStyle.ControlShape)
                                                .background(ShiopaStyle.AccentMain)
                                                .clickable {
                                                    showSourcesDialog = false
                                                    val savedPosition = pendingResumePositionMs ?: 0L
                                                    pendingResumePositionMs = null
                                                    playResolvedSource(source, savedPosition)
                                                }
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Text("Play", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(ShiopaStyle.ControlShape)
                                                .background(Color(0x1AFFFFFF))
                                                .border(1.dp, ShiopaStyle.GlassBorderHover, ShiopaStyle.ControlShape)
                                                .clickable {
                                                    DesktopDownloadManager.startDownload(
                                                        title = title,
                                                        episodeTitle = resolvingEpisode?.name,
                                                        sourceUrl = source.url,
                                                        posterUrl = poster,
                                                        headers = source.getAllHeaders()
                                                    )
                                                    showSourcesDialog = false
                                                }
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text("Download", fontSize = 12.5.sp, color = Color.White)
                                        }
                                    }
                                }
                                }
                            }
                            }
                            if (sourceScrollable && sourceListHeightPx > 0) {
                                VerticalScrollbar(
                                    adapter = rememberScrollbarAdapter(sourceListState),
                                    style = ScrollbarStyle(
                                        minimalHeight = 48.dp,
                                        thickness = 10.dp,
                                        shape = RoundedCornerShape(5.dp),
                                        hoverDurationMillis = 300,
                                        unhoverColor = ShiopaStyle.AccentMain.copy(alpha = 0.45f),
                                        hoverColor = ShiopaStyle.AccentMain
                                    ),
                                    modifier = Modifier.align(Alignment.CenterEnd)
                                        .height(with(LocalDensity.current) { sourceListHeightPx.toDp() })
                                        .pointerHoverIcon(PointerIcon.Hand)
                                )
                            }
                            }
                            if (lastStreamIdx < totalStreams - 1) {
                                val remainingStreams = totalStreams - 1 - lastStreamIdx
                                Text(
                                    text = "↓ Scroll for more — $remainingStreams of $totalStreams remaining",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ShiopaStyle.AccentMain,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSourcesDialog = false }) {
                    Text("Close", color = ShiopaStyle.TextMuted, fontSize = 13.sp)
                }
            }
        )
    }
}

/** Small bordered fact chip used on the details backdrop. */
@Composable
private fun DetailChip(
    text: String,
    color: Color = ShiopaStyle.TextSecondary,
    border: Color = ShiopaStyle.GlassBorderHover,
    background: Color = Color(0x0AFFFFFF)
) {
    Box(
        modifier = Modifier
            .clip(ShiopaStyle.CornerSm)
            .background(background)
            .border(1.dp, border, ShiopaStyle.CornerSm)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text = text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = color)
    }
}

/** Square secondary action used beside the poster (watchlist, sources). */
@Composable
private fun DetailIconAction(
    glyph: String,
    onClick: () -> Unit,
    icon: ShiopaIcon? = null
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(ShiopaStyle.CornerMd)
            .background(Color(0x14FFFFFF))
            .border(1.dp, ShiopaStyle.GlassBorderHover, ShiopaStyle.CornerMd)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            ShiopaIcon(icon = icon, size = 19.dp, tint = ShiopaStyle.TextPrimary)
        } else {
            Text(text = glyph, fontSize = 15.sp, color = ShiopaStyle.TextPrimary)
        }
    }
}

/** Teal score ring with the 0-100 value in the middle. */
@Composable
private fun ScoreRing(value: Double) {
    val fraction = (value / 100.0).coerceIn(0.0, 1.0).toFloat()
    Box(
        modifier = Modifier.size(54.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.09f
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color.White.copy(alpha = 0.10f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke)
            )
            drawArc(
                color = ShiopaStyle.AccentMain,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = (value * 10.0 / 10.0).toInt().toString(),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = ShiopaStyle.TextPrimary
        )
    }
}

/** Synopsis body used by the Overview tab. */
@Composable
private fun OverviewProse(plot: String?) {
    Column {
        Text(
            text = "Overview",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp,
            color = ShiopaStyle.TextMuted
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = plot?.takeIf { it.isNotBlank() } ?: "No synopsis was provided for this title.",
            fontSize = 14.sp,
            lineHeight = 24.sp,
            color = Color(0xFFC3C9D8)
        )
    }
}

/** Right-hand facts card (real values only). */
@Composable
private fun DetailsFacts(
    rows: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) return
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x08FFFFFF))
            .border(1.dp, ShiopaStyle.GlassBorder, RoundedCornerShape(18.dp))
            .padding(18.dp)
    ) {
        Text(
            text = "DETAILS",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp,
            color = ShiopaStyle.TextMuted
        )
        Spacer(modifier = Modifier.height(12.dp))
        rows.forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    color = ShiopaStyle.TextMuted,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = value,
                    fontSize = 12.5.sp,
                    color = Color(0xFFD5DAE7),
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.3f)
                )
            }
        }
    }
}

/** Episode row: still with number badge, title, description, play affordance. */
@Composable
private fun EpisodeRowItem(
    episode: Episode,
    onPlayClick: () -> Unit,
    showDescription: Boolean = true
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onPlayClick() }
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(ShiopaStyle.SurfaceCard),
                contentAlignment = Alignment.Center
            ) {
                if (!episode.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = episode.posterUrl,
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(ShiopaStyle.CornerSm)
                        .background(Color(0xD10A0D15))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = episode.episode?.let { "E$it" } ?: "EP",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ShiopaStyle.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        episode.episode?.let { append("$it. ") }
                        append(episode.name ?: "Untitled Episode")
                    },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ShiopaStyle.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showDescription && !episode.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = episode.description!!,
                        fontSize = 12.sp,
                        color = ShiopaStyle.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 17.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0x14FFFFFF))
                    .border(1.dp, ShiopaStyle.GlassBorderHover, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("▶", fontSize = 11.sp, color = ShiopaStyle.TextPrimary)
            }
        }
    }
}