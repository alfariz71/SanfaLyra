package com.zionhuang.innertube.models

data class CommentItem(
    val commentId: String,
    val authorName: String,
    val authorAvatarUrl: String?,
    val isVerified: Boolean = false,
    val isCreator: Boolean = false,
    val text: String,
    val publishedTime: String,
    val likeCountText: String? = null,
    val replyCountText: String? = null,
    val repliesContinuation: String? = null,
    val createReplyParams: String? = null,
)

data class CommentsPage(
    val comments: List<CommentItem>,
    val totalCountText: String? = null,
    val continuation: String? = null,
    val createCommentParams: String? = null,
    val currentUserAvatarUrl: String? = null,
    val commentsDisabled: Boolean = false,
)
