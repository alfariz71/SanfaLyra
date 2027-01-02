/*
 * Copyright (C) 2026 SanfaLyra (based on InterTune & OuterTune)
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dd3boh.outertune.R
import com.dd3boh.outertune.constants.LyricsTimingKey
import com.dd3boh.outertune.db.entities.LyricsEntity.Companion.uninitializedLyric
import com.dd3boh.outertune.lyrics.CcSubtitleHelper
import com.dd3boh.outertune.lyrics.LyricsTiming
import com.dd3boh.outertune.models.MediaMetadata
import com.dd3boh.outertune.playback.PlayerConnection
import com.dd3boh.outertune.ui.component.findCurrentLineIndex
import com.dd3boh.outertune.ui.theme.SanfaPureWhite
import com.dd3boh.outertune.ui.theme.SanfaSilverFrost
import com.dd3boh.outertune.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.akanework.gramophone.logic.utils.SemanticLyrics
import org.akanework.gramophone.logic.utils.SemanticLyrics.LyricLine

internal data class LiveLyricsSnapshot(
    val isLoading: Boolean,
    val isNotFound: Boolean,
    val syncedLines: List<LyricLine>,
    val unsyncedLines: List<String>,
    val currentIndex: Int,
    val activeText: String?,
    val translationText: String?,
)

@Composable
internal fun rememberLiveLyricsState(
    playerConnection: PlayerConnection,
    mediaMetadata: MediaMetadata?,
    active: Boolean,
    overridePositionMs: Long? = null,
    isCcMode: Boolean = false,
    preferredCcLang: String = "",
): LiveLyricsSnapshot {
    val songId = mediaMetadata?.id
    val playerLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val timingSaved by rememberPreference(LyricsTimingKey, "")
    val shiftMs = remember(timingSaved, songId) { LyricsTiming.shiftOf(timingSaved, songId) }
    val videoSession = LocalVideoSession.current

    var polledPositionMs by remember(songId) {
        mutableLongStateOf(playerConnection.player.currentPosition.coerceAtLeast(0L))
    }

    var ccLoading by remember(songId, isCcMode, preferredCcLang) { mutableStateOf(false) }
    var ccLines by remember(songId, isCcMode, preferredCcLang) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var ccResolved by remember(songId, isCcMode, preferredCcLang) { mutableStateOf(false) }

    LaunchedEffect(active, isCcMode, songId, preferredCcLang) {
        if (!active || !isCcMode || songId.isNullOrBlank()) return@LaunchedEffect
        ccLoading = true
        ccResolved = false
        ccLines = CcSubtitleHelper.loadLines(songId, preferredCcLang)
        ccLoading = false
        ccResolved = true
    }

    LaunchedEffect(active, songId, overridePositionMs, videoSession?.isStandaloneActive) {
        if (!active || overridePositionMs != null) return@LaunchedEffect
        while (isActive) {
            polledPositionMs = if (videoSession?.isStandaloneActive == true) {
                (videoSession.exoPlayer?.currentPosition ?: 0L).coerceAtLeast(0L)
            } else {
                playerConnection.player.currentPosition.coerceAtLeast(0L)
            }
            delay(120L)
        }
    }

    val effectivePositionMs = (overridePositionMs ?: polledPositionMs) + shiftMs
    if (isCcMode) {
        if (ccLoading || !ccResolved) {
            return LiveLyricsSnapshot(
                isLoading = active && songId != null,
                isNotFound = false,
                syncedLines = emptyList(),
                unsyncedLines = emptyList(),
                currentIndex = -1,
                activeText = null,
                translationText = null,
            )
        }
        val idx = if (ccLines.isEmpty()) -1 else findCurrentLineIndex(ccLines, effectivePositionMs)
        val main = ccLines.getOrNull(idx)?.text?.takeIf { it.isNotBlank() }
        return LiveLyricsSnapshot(
            isLoading = false,
            isNotFound = ccLines.isEmpty(),
            syncedLines = ccLines,
            unsyncedLines = emptyList(),
            currentIndex = idx,
            activeText = main,
            translationText = null,
        )
    }

    val matchingPair = playerLyrics?.takeIf { songId != null && it.first == songId }
    if (matchingPair == null) {
        return LiveLyricsSnapshot(
            isLoading = active && songId != null,
            isNotFound = false,
            syncedLines = emptyList(),
            unsyncedLines = emptyList(),
            currentIndex = -1,
            activeText = null,
            translationText = null,
        )
    }

    val model = matchingPair.second
    if (model == uninitializedLyric) {
        return LiveLyricsSnapshot(
            isLoading = false,
            isNotFound = true,
            syncedLines = emptyList(),
            unsyncedLines = emptyList(),
            currentIndex = -1,
            activeText = null,
            translationText = null,
        )
    }

    return when (model) {
        is SemanticLyrics.SyncedLyrics -> {
            val lines = model.text
            val idx = if (lines.isEmpty()) -1 else findCurrentLineIndex(lines, effectivePositionMs)
            val main = lines.getOrNull(idx)?.text?.takeIf { it.isNotBlank() }
            val trans = if (idx >= 0) {
                lines.getOrNull(idx + 1)?.takeIf { it.isTranslated && it.text.isNotBlank() }?.text
            } else {
                null
            }
            LiveLyricsSnapshot(
                isLoading = false,
                isNotFound = lines.isEmpty(),
                syncedLines = lines,
                unsyncedLines = emptyList(),
                currentIndex = idx,
                activeText = main,
                translationText = trans,
            )
        }
        is SemanticLyrics.UnsyncedLyrics -> {
            val plain = model.unsyncedText.map { it.first }.filter { it.isNotBlank() }
            LiveLyricsSnapshot(
                isLoading = false,
                isNotFound = plain.isEmpty(),
                syncedLines = emptyList(),
                unsyncedLines = plain,
                currentIndex = -1,
                activeText = null,
                translationText = null,
            )
        }
    }
}

/**
 * Scrollable live synced lyrics panel shown directly below the video stage in Portrait mode.
 */
@Composable
internal fun VideoInlineLyricsPane(
    lyrics: LiveLyricsSnapshot,
    onBackgroundColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var lastUserScrollAt by remember { mutableLongStateOf(0L) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            lastUserScrollAt = System.currentTimeMillis()
        }
    }

    LaunchedEffect(lyrics.currentIndex, lyrics.syncedLines.size) {
        val idx = lyrics.currentIndex
        if (idx >= 0 && idx < lyrics.syncedLines.size && !listState.isScrollInProgress) {
            if (System.currentTimeMillis() - lastUserScrollAt > 3_500L) {
                val target = (idx - 1).coerceAtLeast(0)
                listState.animateScrollToItem(index = target)
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.12f to Color.Black,
                        0.88f to Color.Black,
                        1.0f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
    ) {
        when {
            lyrics.isLoading -> {
                CircularProgressIndicator(
                    color = onBackgroundColor.copy(alpha = 0.7f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp),
                )
            }
            lyrics.isNotFound -> {
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    color = onBackgroundColor.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
            lyrics.syncedLines.isNotEmpty() -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(lyrics.syncedLines) { index, line ->
                        if (line.text.isNotBlank()) {
                            val isActive = index == lyrics.currentIndex ||
                                (line.isTranslated && index - 1 == lyrics.currentIndex)
                            Text(
                                text = line.text,
                                color = if (isActive) onBackgroundColor else onBackgroundColor.copy(alpha = 0.44f),
                                fontSize = if (isActive) {
                                    if (line.isTranslated) 14.sp else 17.sp
                                } else {
                                    14.sp
                                },
                                fontWeight = if (isActive && !line.isTranslated) FontWeight.Bold else FontWeight.Medium,
                                lineHeight = 22.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        enabled = line.isClickable,
                                    ) {
                                        lastUserScrollAt = 0L
                                        onSeekTo(line.start.toLong())
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            lyrics.unsyncedLines.isNotEmpty() -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(lyrics.unsyncedLines) { _, line ->
                        Text(
                            text = line,
                            color = onBackgroundColor.copy(alpha = 0.85f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 21.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Transparent live synced subtitle overlay (No background + crisp Drop Shadow)
 * rendered over the video in Fullscreen or compact Landscape mode.
 */
@Composable
internal fun VideoLyricSubtitleOverlay(
    lyrics: LiveLyricsSnapshot,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 16.sp,
) {
    val shadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.92f),
            offset = Offset(0f, 1.8f),
            blurRadius = 10f,
        )
    }
    AnimatedContent(
        targetState = lyrics.activeText to lyrics.translationText,
        transitionSpec = {
            fadeIn(tween(140)) togetherWith fadeOut(tween(110))
        },
        label = "videoSubtitleLine",
        modifier = modifier
    ) { (main, trans) ->
        if (!main.isNullOrBlank()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = main,
                    color = SanfaPureWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        lineHeight = fontSize * 1.28f,
                        shadow = shadow,
                    ),
                )
                if (!trans.isNullOrBlank()) {
                    Text(
                        text = trans,
                        color = SanfaSilverFrost,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontSize = fontSize * 0.85f,
                            fontWeight = FontWeight.Medium,
                            lineHeight = fontSize * 1.1f,
                            shadow = shadow,
                        ),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Combines [VideoPlayerStage] with [VideoInlineLyricsPane] (in tall Portrait for music) or
 * transparent live subtitle overlay (in CC mode for YouTube/Podcast, Landscape, or compact height)
 * without restarting the video player.
 */
@Composable
internal fun VideoStageWithLyrics(
    mediaMetadata: MediaMetadata,
    playerConnection: PlayerConnection,
    isSheetExpanded: Boolean,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onSwitchToAudio: () -> Unit,
    onBackgroundColor: Color,
    isCcMode: Boolean = false,
    preferredCcLang: String = "",
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        val availableHeight = maxHeight
        val tallEnoughForSplit = availableHeight >= 310.dp && !isCcMode
        if (tallEnoughForSplit) {
            Column(
                verticalArrangement = if (showLyrics) Arrangement.Top else Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                VideoPlayerStage(
                    mediaMetadata = mediaMetadata,
                    playerConnection = playerConnection,
                    isSheetExpanded = isSheetExpanded,
                    onSwitchToAudio = onSwitchToAudio,
                    showLyrics = showLyrics,
                    onToggleLyrics = onToggleLyrics,
                    showSubtitleInStage = false,
                    isCcMode = false,
                    preferredCcLang = preferredCcLang,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (showLyrics) availableHeight * 0.56f else availableHeight)
                )
                if (showLyrics) {
                    val inlineLyrics = rememberLiveLyricsState(
                        playerConnection = playerConnection,
                        mediaMetadata = mediaMetadata,
                        active = isSheetExpanded,
                        isCcMode = false,
                    )
                    Spacer(Modifier.height(6.dp))
                    VideoInlineLyricsPane(
                        lyrics = inlineLyrics,
                        onBackgroundColor = onBackgroundColor,
                        onSeekTo = { targetMs ->
                            playerConnection.loadQueueIfEmpty().seekTo(targetMs)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        } else {
            VideoPlayerStage(
                mediaMetadata = mediaMetadata,
                playerConnection = playerConnection,
                isSheetExpanded = isSheetExpanded,
                onSwitchToAudio = onSwitchToAudio,
                showLyrics = showLyrics,
                onToggleLyrics = onToggleLyrics,
                showSubtitleInStage = showLyrics,
                isCcMode = isCcMode,
                preferredCcLang = preferredCcLang,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
