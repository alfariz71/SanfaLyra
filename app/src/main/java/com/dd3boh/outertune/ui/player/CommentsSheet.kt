/*
 * Copyright (C) 2025 OuterTune Project
 * Copyright (C) 2026 SanfaLyra
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dd3boh.outertune.R
import com.dd3boh.outertune.constants.InnerTubeCookieKey
import com.dd3boh.outertune.ui.theme.SanfaCoolGray
import com.dd3boh.outertune.ui.theme.SanfaDarkSlate
import com.dd3boh.outertune.ui.theme.SanfaObsidian
import com.dd3boh.outertune.ui.theme.SanfaPureWhite
import com.dd3boh.outertune.ui.theme.SanfaSilverFrost
import com.dd3boh.outertune.ui.utils.LocalLandscape
import com.dd3boh.outertune.utils.Toaster
import com.dd3boh.outertune.utils.rememberPreference
import com.zionhuang.innertube.YouTube
import com.zionhuang.innertube.models.CommentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class RepliesUiState(
    val items: List<CommentItem> = emptyList(),
    val continuation: String? = null,
    val isLoading: Boolean = false,
    val isExpanded: Boolean = false,
    val error: String? = null,
)

private data class ReplyTarget(
    val threadParentId: String,
    val authorName: String,
    val createReplyParams: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    videoId: String,
    songTitle: String,
    onDismiss: () -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    val context = LocalContext.current
    val landscape = LocalLandscape.current
    val scope = rememberCoroutineScope()

    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, defaultValue = "")
    val isLoggedIn = remember(innerTubeCookie) {
        innerTubeCookie.isNotBlank() || YouTube.isSignedIn
    }

    var isLoading by remember(videoId) { mutableStateOf(true) }
    var isLoadingMore by remember(videoId) { mutableStateOf(false) }
    var errorMessage by remember(videoId) { mutableStateOf<String?>(null) }
    var commentsDisabled by remember(videoId) { mutableStateOf(false) }
    var totalCountText by remember(videoId) { mutableStateOf<String?>(null) }
    var continuation by remember(videoId) { mutableStateOf<String?>(null) }
    var createCommentParams by remember(videoId) { mutableStateOf<String?>(null) }
    var currentUserAvatarUrl by remember(videoId) { mutableStateOf<String?>(null) }
    var comments by remember(videoId) { mutableStateOf<List<CommentItem>>(emptyList()) }

    val repliesMap = remember(videoId) { mutableStateMapOf<String, RepliesUiState>() }
    var replyingTo by remember(videoId) { mutableStateOf<ReplyTarget?>(null) }
    var composerText by remember(videoId) { mutableStateOf("") }
    var isPosting by remember(videoId) { mutableStateOf(false) }

    fun loadInitial() {
        scope.launch {
            isLoading = true
            errorMessage = null
            val result = withContext(Dispatchers.IO) {
                YouTube.comments(videoId = videoId)
            }
            result.onSuccess { page ->
                comments = page.comments
                totalCountText = page.totalCountText
                continuation = page.continuation
                createCommentParams = page.createCommentParams
                currentUserAvatarUrl = page.currentUserAvatarUrl
                commentsDisabled = page.commentsDisabled
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: context.getString(R.string.comments_error)
            }
            isLoading = false
        }
    }

    fun loadMore() {
        val nextToken = continuation ?: return
        if (isLoadingMore) return
        scope.launch {
            isLoadingMore = true
            val result = withContext(Dispatchers.IO) {
                YouTube.comments(videoId = videoId, continuation = nextToken)
            }
            result.onSuccess { page ->
                val existingIds = comments.mapTo(HashSet()) { it.commentId }
                comments = comments + page.comments.filter { it.commentId !in existingIds }
                continuation = page.continuation
                if (createCommentParams == null) createCommentParams = page.createCommentParams
            }.onFailure {
                Toaster.show(context, R.string.comments_error)
            }
            isLoadingMore = false
        }
    }

    fun toggleReplies(comment: CommentItem) {
        val current = repliesMap[comment.commentId]
        if (current != null && current.items.isNotEmpty()) {
            repliesMap[comment.commentId] = current.copy(isExpanded = !current.isExpanded)
            return
        }
        val token = comment.repliesContinuation ?: return
        scope.launch {
            repliesMap[comment.commentId] = (current ?: RepliesUiState()).copy(
                isLoading = true,
                isExpanded = true,
                error = null,
            )
            val result = withContext(Dispatchers.IO) {
                YouTube.commentReplies(token)
            }
            result.onSuccess { page ->
                repliesMap[comment.commentId] = RepliesUiState(
                    items = page.comments,
                    continuation = page.continuation,
                    isLoading = false,
                    isExpanded = true,
                )
            }.onFailure { err ->
                repliesMap[comment.commentId] = (repliesMap[comment.commentId] ?: RepliesUiState()).copy(
                    isLoading = false,
                    isExpanded = true,
                    error = err.localizedMessage ?: context.getString(R.string.comments_error),
                )
            }
        }
    }

    fun loadMoreReplies(parentCommentId: String) {
        val state = repliesMap[parentCommentId] ?: return
        val token = state.continuation ?: return
        if (state.isLoading) return
        scope.launch {
            repliesMap[parentCommentId] = state.copy(isLoading = true, error = null)
            val result = withContext(Dispatchers.IO) {
                YouTube.commentReplies(token)
            }
            result.onSuccess { page ->
                val existing = state.items.mapTo(HashSet()) { it.commentId }
                repliesMap[parentCommentId] = state.copy(
                    items = state.items + page.comments.filter { it.commentId !in existing },
                    continuation = page.continuation,
                    isLoading = false,
                    isExpanded = true,
                )
            }.onFailure {
                repliesMap[parentCommentId] = state.copy(isLoading = false)
                Toaster.show(context, R.string.comments_error)
            }
        }
    }

    fun submitComment() {
        val body = composerText.trim()
        if (body.isEmpty() || isPosting) return

        val targetReply = replyingTo
        val params = if (targetReply != null) targetReply.createReplyParams else createCommentParams
        if (params.isNullOrBlank()) {
            Toaster.show(context, R.string.comments_session_refresh)
            return
        }

        scope.launch {
            isPosting = true
            val result = withContext(Dispatchers.IO) {
                if (targetReply != null) {
                    YouTube.createCommentReply(params, body)
                } else {
                    YouTube.createComment(params, body)
                }
            }
            result.onSuccess {
                composerText = ""
                val optimistic = CommentItem(
                    commentId = "local_${System.currentTimeMillis()}",
                    authorName = "@you",
                    authorAvatarUrl = currentUserAvatarUrl,
                    text = body,
                    publishedTime = "Just now",
                )
                if (targetReply != null) {
                    val prev = repliesMap[targetReply.threadParentId] ?: RepliesUiState(isExpanded = true)
                    repliesMap[targetReply.threadParentId] = prev.copy(
                        items = prev.items + optimistic,
                        isExpanded = true,
                    )
                    replyingTo = null
                } else {
                    comments = listOf(optimistic) + comments
                }
                Toaster.show(context, R.string.comments_posted)
            }.onFailure { err ->
                Toaster.show(context, err.localizedMessage ?: context.getString(R.string.comments_post_failed))
            }
            isPosting = false
        }
    }

    val listState = rememberLazyListState()
    val stopSheetBounce = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = available

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = available
        }
    }

    LaunchedEffect(videoId) {
        loadInitial()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = landscape.panelWidth(BottomSheetDefaults.SheetMaxWidth),
        containerColor = SanfaObsidian,
        contentColor = SanfaPureWhite,
        dragHandle = { BottomSheetDefaults.DragHandle(color = SanfaCoolGray.copy(alpha = 0.6f)) },
        contentWindowInsets = {
            if (landscape.active) WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical) else WindowInsets.safeDrawing
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (landscape.active) 0.92f else 0.82f)
                .imePadding()
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Comment,
                    contentDescription = null,
                    tint = SanfaPureWhite,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val title = if (!totalCountText.isNullOrBlank()) {
                        stringResource(R.string.comments_count, totalCountText!!)
                    } else {
                        stringResource(R.string.comments)
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SanfaPureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = songTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = SanfaCoolGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { loadInitial() }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.retry),
                        tint = SanfaSilverFrost,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.problem_report_close),
                        tint = SanfaSilverFrost,
                    )
                }
            }

            HorizontalDivider(color = SanfaSilverFrost.copy(alpha = 0.12f))

            // Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp),
                        ) {
                            CircularProgressIndicator(
                                color = SanfaPureWhite,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.comments_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SanfaCoolGray,
                            )
                        }
                    }

                    errorMessage != null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.comments_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SanfaSilverFrost,
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = { loadInitial() }) {
                                Text(text = stringResource(R.string.retry), color = SanfaPureWhite)
                            }
                        }
                    }

                    commentsDisabled -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.comments_disabled),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SanfaCoolGray,
                            )
                        }
                    }

                    comments.isEmpty() -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.comments_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SanfaCoolGray,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .nestedScroll(stopSheetBounce),
                        ) {
                            items(
                                items = comments,
                                key = { it.commentId },
                            ) { comment ->
                                val repliesState = repliesMap[comment.commentId]
                                CommentThreadItem(
                                    comment = comment,
                                    repliesState = repliesState,
                                    isLoggedIn = isLoggedIn,
                                    onReplyClick = { clicked ->
                                        if (!isLoggedIn) {
                                            Toaster.show(context, R.string.comments_login_to_reply)
                                        } else {
                                            val isNestedReply = clicked.commentId != comment.commentId
                                            replyingTo = ReplyTarget(
                                                threadParentId = comment.commentId,
                                                authorName = clicked.authorName,
                                                createReplyParams = clicked.createReplyParams ?: comment.createReplyParams,
                                            )
                                            if (isNestedReply) {
                                                val handle = clicked.authorName.trim()
                                                    .takeIf { it.isNotEmpty() && !it.equals("Unknown", ignoreCase = true) }
                                                if (handle != null) {
                                                    val mention = if (handle.startsWith("@")) handle else "@$handle"
                                                    if (!composerText.trimStart().startsWith(mention, ignoreCase = true)) {
                                                        composerText = "$mention "
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onToggleReplies = { toggleReplies(comment) },
                                    onLoadMoreReplies = { loadMoreReplies(comment.commentId) },
                                )
                            }

                            if (continuation != null) {
                                item(key = "load_more_footer") {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                    ) {
                                        if (isLoadingMore) {
                                            CircularProgressIndicator(
                                                color = SanfaPureWhite,
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            OutlinedButton(onClick = { loadMore() }) {
                                                Text(
                                                    text = stringResource(R.string.comments_load_more),
                                                    color = SanfaPureWhite,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = SanfaSilverFrost.copy(alpha = 0.12f))

            // Footer: Login prompt when signed out, composer when signed in
            if (!isLoggedIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SanfaDarkSlate.copy(alpha = 0.92f))
                        .border(0.8.dp, SanfaSilverFrost.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = SanfaSilverFrost,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.comments_login_to_reply),
                        style = MaterialTheme.typography.bodySmall,
                        color = SanfaSilverFrost,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            onDismiss()
                            onNavigateToLogin()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SanfaPureWhite,
                            contentColor = SanfaObsidian,
                        ),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.comments_login_button),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SanfaObsidian)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (replyingTo != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SanfaDarkSlate)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Reply,
                                contentDescription = null,
                                tint = SanfaSilverFrost,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.comments_replying_to, replyingTo!!.authorName),
                                style = MaterialTheme.typography.labelMedium,
                                color = SanfaSilverFrost,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.problem_report_close),
                                tint = SanfaCoolGray,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { replyingTo = null },
                            )
                        }
                    }

                    val canWrite = if (replyingTo != null) {
                        !replyingTo?.createReplyParams.isNullOrBlank()
                    } else {
                        !createCommentParams.isNullOrBlank()
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            enabled = canWrite && !isPosting,
                            placeholder = {
                                Text(
                                    text = when {
                                        !canWrite -> stringResource(R.string.comments_session_refresh)
                                        replyingTo != null -> stringResource(R.string.comments_reply_hint)
                                        else -> stringResource(R.string.comments_add_hint)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SanfaCoolGray,
                                )
                            },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SanfaDarkSlate,
                                unfocusedContainerColor = SanfaDarkSlate,
                                disabledContainerColor = SanfaDarkSlate.copy(alpha = 0.6f),
                                focusedBorderColor = SanfaSilverFrost.copy(alpha = 0.45f),
                                unfocusedBorderColor = SanfaSilverFrost.copy(alpha = 0.16f),
                                focusedTextColor = SanfaPureWhite,
                                unfocusedTextColor = SanfaPureWhite,
                                cursorColor = SanfaPureWhite,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { submitComment() },
                            enabled = canWrite && composerText.isNotBlank() && !isPosting,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canWrite && composerText.isNotBlank()) SanfaPureWhite
                                    else SanfaDarkSlate
                                ),
                        ) {
                            if (isPosting) {
                                CircularProgressIndicator(
                                    color = SanfaObsidian,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.comments_reply),
                                    tint = if (canWrite && composerText.isNotBlank()) SanfaObsidian else SanfaCoolGray,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentThreadItem(
    comment: CommentItem,
    repliesState: RepliesUiState?,
    isLoggedIn: Boolean,
    onReplyClick: (CommentItem) -> Unit,
    onToggleReplies: () -> Unit,
    onLoadMoreReplies: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        CommentRowContent(
            comment = comment,
            avatarSize = 34.dp,
            showReplyButton = true,
            isLoggedIn = isLoggedIn,
            onReplyClick = { onReplyClick(comment) },
        )

        val hasReplies = !comment.repliesContinuation.isNullOrBlank() || !repliesState?.items.isNullOrEmpty()
        if (hasReplies) {
            val expanded = repliesState?.isExpanded == true
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(start = 42.dp, top = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleReplies)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = SanfaSilverFrost,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = when {
                        expanded -> stringResource(R.string.comments_hide_replies)
                        !comment.replyCountText.isNullOrBlank() ->
                            stringResource(R.string.comments_view_replies, comment.replyCountText!!)
                        else -> stringResource(R.string.comments_view_replies_plain)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SanfaSilverFrost,
                )
            }

            if (expanded && repliesState != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 44.dp, top = 8.dp),
                ) {
                    if (repliesState.isLoading && repliesState.items.isEmpty()) {
                        CircularProgressIndicator(
                            color = SanfaSilverFrost,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else if (repliesState.error != null && repliesState.items.isEmpty()) {
                        Text(
                            text = repliesState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = SanfaCoolGray,
                        )
                    } else {
                        repliesState.items.forEach { reply ->
                            CommentRowContent(
                                comment = reply,
                                avatarSize = 26.dp,
                                showReplyButton = true,
                                isLoggedIn = isLoggedIn,
                                onReplyClick = { onReplyClick(reply) },
                            )
                        }
                        if (repliesState.continuation != null) {
                            if (repliesState.isLoading) {
                                CircularProgressIndicator(
                                    color = SanfaSilverFrost,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                TextButton(
                                    onClick = onLoadMoreReplies,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.comments_load_more_replies),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SanfaSilverFrost,
                                    )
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
private fun CommentRowContent(
    comment: CommentItem,
    avatarSize: androidx.compose.ui.unit.Dp,
    showReplyButton: Boolean,
    isLoggedIn: Boolean,
    onReplyClick: () -> Unit,
) {
    var expanded by remember(comment.commentId) { mutableStateOf(false) }
    val canExpand = remember(comment.commentId, comment.text) {
        comment.text.length > 150 || comment.text.count { it == '\n' } >= 4
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (!comment.authorAvatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = comment.authorAvatarUrl,
                contentDescription = comment.authorName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(SanfaDarkSlate),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(SanfaDarkSlate),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = SanfaCoolGray,
                    modifier = Modifier.size(avatarSize * 0.6f),
                )
            }
        }

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (comment.isCreator) SanfaPureWhite else SanfaSilverFrost,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (comment.isVerified) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = SanfaSilverFrost,
                        modifier = Modifier.size(13.dp),
                    )
                }
                if (comment.publishedTime.isNotBlank()) {
                    Text(
                        text = "• ${comment.publishedTime}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SanfaCoolGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(3.dp))

            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium,
                color = SanfaPureWhite.copy(alpha = 0.94f),
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
            )

            if (canExpand) {
                Text(
                    text = stringResource(
                        if (expanded) R.string.comments_show_less else R.string.comments_read_more
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = SanfaCoolGray,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable { expanded = !expanded },
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.ThumbUpOffAlt,
                        contentDescription = null,
                        tint = SanfaCoolGray,
                        modifier = Modifier.size(15.dp),
                    )
                    if (!comment.likeCountText.isNullOrBlank()) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = comment.likeCountText!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = SanfaCoolGray,
                        )
                    }
                }

                if (showReplyButton) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onReplyClick)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = if (isLoggedIn) Icons.AutoMirrored.Rounded.Reply else Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.comments_reply),
                            tint = SanfaSilverFrost,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.comments_reply),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = SanfaSilverFrost,
                        )
                    }
                }
            }
        }
    }
}
