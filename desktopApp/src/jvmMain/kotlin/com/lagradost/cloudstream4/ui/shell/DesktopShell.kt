package com.lagradost.cloudstream4.ui.shell

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.core.AppSettings
import com.lagradost.cloudstream4.navigation.NavDestination
import com.lagradost.cloudstream4.navigation.NavigationManager
import com.lagradost.cloudstream4.ui.components.ToastHost
import com.lagradost.cloudstream4.ui.screens.BookmarksScreen
import com.lagradost.cloudstream4.ui.screens.DiscoverScreen
import com.lagradost.cloudstream4.ui.screens.DownloadsScreen
import com.lagradost.cloudstream4.ui.screens.ExtensionsScreen
import com.lagradost.cloudstream4.ui.screens.HistoryScreen
import com.lagradost.cloudstream4.ui.screens.HomeScreen
import com.lagradost.cloudstream4.ui.screens.MediaDetailsScreen
import com.lagradost.cloudstream4.ui.screens.PlayerScreen
import com.lagradost.cloudstream4.ui.screens.SearchScreen
import com.lagradost.cloudstream4.ui.screens.SettingsScreen
import com.lagradost.cloudstream4.ui.theme.AnimeAuraBackdrop
import com.lagradost.cloudstream4.ui.theme.ShiopaStyle

/** One player call used by both the in-page card and true fullscreen. */
@Composable
private fun PlayerRoute(
    dest: NavDestination.Player,
    isFullscreen: Boolean,
    embedded: Boolean,
    onToggleFullscreen: () -> Unit,
    onForceExitFullscreen: () -> Unit,
    onPlayerBack: () -> Unit
) {
    PlayerScreen(
        url = dest.url,
        title = dest.title,
        episodeTitle = dest.episodeTitle,
        mediaUrl = dest.mediaUrl,
        apiName = dest.apiName,
        episodeIndex = dest.episodeIndex,
        seasonIndex = dest.seasonIndex,
        startPositionMs = dest.startPositionMs,
        posterUrl = dest.posterUrl,
        sources = dest.sources,
        mediaHeaders = dest.mediaHeaders,
        tvTypeName = dest.tvTypeName,
        year = dest.year,
        malId = dest.malId,
        tmdbId = dest.tmdbId,
        imdbId = dest.imdbId,
        absoluteEpisodeIndex = dest.absoluteEpisodeIndex,
        hasNextEpisode = dest.hasNextEpisode,
        isFullscreen = isFullscreen,
        autoHideControls = !embedded,
        embedded = embedded,
        onToggleFullscreen = onToggleFullscreen,
        onForceExitFullscreen = onForceExitFullscreen,
        onPlayerBack = onPlayerBack
    )
}

@Composable
fun DesktopShell(
    settings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onForceExitFullscreen: () -> Unit = {},
    onPlayerBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentDest = NavigationManager.currentDestination

    // Leaving the player (back/close) while fullscreen must restore the
    // window — otherwise the app sits borderless-fullscreen over other
    // screens with no way back except Esc.
    androidx.compose.runtime.LaunchedEffect(currentDest) {
        if (currentDest !is NavDestination.Player && isFullscreen) {
            onForceExitFullscreen()
        }
    }

    // True fullscreen still takes the whole window. Windowed playback now
    // lives inside the normal page (rail, top bar, rounded video card) as in
    // the design preview, so the app never jumps to a bare black window.
    if (currentDest is NavDestination.Player && isFullscreen) {
        Box(modifier = modifier.fillMaxSize()) {
            PlayerRoute(
                dest = currentDest,
                isFullscreen = true,
                embedded = false,
                onToggleFullscreen = onToggleFullscreen,
                onForceExitFullscreen = onForceExitFullscreen,
                onPlayerBack = onPlayerBack
            )
            ToastHost()
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Wide windows get a labelled rail; 960–1179px keeps the same rail with
        // icon+label items so no destination is hidden behind a menu.
        val railExpanded = maxWidth >= 1180.dp

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
            contentColor = Color.White
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            // Ambient anime aura: light only, drawn behind every screen so the
            // glass rail and top bar read as translucent panels over it.
            AnimeAuraBackdrop(
                glow = settings.ambientGlow,
                animate = !settings.reducedMotion
            )
            Row(modifier = Modifier.fillMaxSize()) {
                DesktopSideRail(expanded = railExpanded)

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    DesktopTopBar(isCompact = !railExpanded)

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (currentDest) {
                            is NavDestination.Home -> HomeScreen()
                            is NavDestination.Discover -> DiscoverScreen(initialGenre = currentDest.initialGenre)
                            is NavDestination.Search -> SearchScreen(
                                initialQuery = currentDest.initialQuery,
                                initialApiName = currentDest.initialApiName,
                                destination = currentDest
                            )
                            is NavDestination.MediaDetails -> MediaDetailsScreen(
                                url = currentDest.url,
                                apiName = currentDest.apiName,
                                initialTitle = currentDest.title,
                                initialPosterUrl = currentDest.posterUrl,
                                resumePositionMs = currentDest.resumePositionMs,
                                resumeEpisodeIndex = currentDest.resumeEpisodeIndex,
                                resumeSeasonIndex = currentDest.resumeSeasonIndex,
                                resumeEpisodeTitle = currentDest.resumeEpisodeTitle
                            )
                            is NavDestination.Bookmarks -> BookmarksScreen()
                            is NavDestination.History -> HistoryScreen()
                            is NavDestination.Downloads -> DownloadsScreen(onSettingsChanged = onSettingsChanged)
                            is NavDestination.Extensions -> ExtensionsScreen()
                            is NavDestination.Settings -> SettingsScreen(
                                currentSettings = settings,
                                onSettingsChanged = onSettingsChanged
                            )
                            is NavDestination.Player -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 22.dp, vertical = 18.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .border(1.dp, ShiopaStyle.GlassBorder, RoundedCornerShape(22.dp))
                            ) {
                                PlayerRoute(
                                    dest = currentDest,
                                    isFullscreen = false,
                                    embedded = true,
                                    onToggleFullscreen = onToggleFullscreen,
                                    onForceExitFullscreen = onForceExitFullscreen,
                                    onPlayerBack = onPlayerBack
                                )
                            }
                        }

                        ToastHost()
                    }
                }
            }
            }
        }
    }
}
