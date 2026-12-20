package com.zionhuang.innertube.pages

import com.zionhuang.innertube.models.CommentItem
import com.zionhuang.innertube.models.CommentsPage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal object CommentsPageParser {

    data class InitialPanelInfo(
        val continuation: String?,
        val totalCountText: String?,
        val commentsDisabled: Boolean,
    )

    fun extractInitialPanel(root: JsonObject): InitialPanelInfo {
        val panels = root["engagementPanels"]?.asArrayOrNull() ?: return InitialPanelInfo(null, null, false)
        for (panelEl in panels) {
            val ep = panelEl.asObjectOrNull()?.get("engagementPanelSectionListRenderer")?.asObjectOrNull() ?: continue
            val panelId = ep["panelIdentifier"]?.strOrNull()
            if (panelId != "engagement-panel-comments-section") continue

            val header = ep["header"]?.asObjectOrNull()?.get("engagementPanelTitleHeaderRenderer")?.asObjectOrNull()
            val totalCount = header?.get("contextualInfo")?.readRunsText()

            val sectionContents = ep["content"]?.asObjectOrNull()
                ?.get("sectionListRenderer")?.asObjectOrNull()
                ?.get("contents")?.asArrayOrNull()
                .orEmpty()

            var token: String? = null
            var disabled = false
            for (sec in sectionContents) {
                val secObj = sec.asObjectOrNull() ?: continue
                if (secObj.containsKey("messageRenderer")) {
                    disabled = true
                }
                val itemContents = secObj["itemSectionRenderer"]?.asObjectOrNull()
                    ?.get("contents")?.asArrayOrNull()
                    .orEmpty()
                for (item in itemContents) {
                    val itemObj = item.asObjectOrNull() ?: continue
                    if (itemObj.containsKey("messageRenderer")) {
                        disabled = true
                    }
                    token = extractContinuationToken(itemObj) ?: token
                }
            }
            return InitialPanelInfo(
                continuation = token,
                totalCountText = totalCount,
                commentsDisabled = disabled && token == null,
            )
        }
        return InitialPanelInfo(null, null, false)
    }

    fun parseCommentsResponse(
        root: JsonObject,
        initialTotalCount: String? = null,
    ): CommentsPage {
        val entitiesByKey = mutableMapOf<String, JsonObject>()
        val toolbarsByKey = mutableMapOf<String, JsonObject>()

        val mutations = root["frameworkUpdates"]?.asObjectOrNull()
            ?.get("entityBatchUpdate")?.asObjectOrNull()
            ?.get("mutations")?.asArrayOrNull()
            .orEmpty()

        for (mut in mutations) {
            val mutObj = mut.asObjectOrNull() ?: continue
            val payload = mutObj["payload"]?.asObjectOrNull() ?: continue
            val entityKey = mutObj["entityKey"]?.strOrNull()

            payload["commentEntityPayload"]?.asObjectOrNull()?.let { commentPayload ->
                val key = commentPayload["key"]?.strOrNull() ?: entityKey
                if (key != null) entitiesByKey[key] = commentPayload
            }
            payload["engagementToolbarSurfaceEntityPayload"]?.asObjectOrNull()?.let { toolbarPayload ->
                val key = toolbarPayload["key"]?.strOrNull() ?: entityKey
                if (key != null) toolbarsByKey[key] = toolbarPayload
            }
        }

        val comments = mutableListOf<CommentItem>()
        var nextContinuation: String? = null
        var createCommentParams: String? = null
        var currentUserAvatar: String? = null

        val endpoints = root["onResponseReceivedEndpoints"]?.asArrayOrNull().orEmpty()
        for (epEl in endpoints) {
            val epObj = epEl.asObjectOrNull() ?: continue
            val action = epObj["reloadContinuationItemsCommand"]?.asObjectOrNull()
                ?: epObj["appendContinuationItemsAction"]?.asObjectOrNull()
                ?: continue
            val items = action["continuationItems"]?.asArrayOrNull().orEmpty()

            for (itemEl in items) {
                val itemObj = itemEl.asObjectOrNull() ?: continue

                itemObj["commentsHeaderRenderer"]?.asObjectOrNull()?.let { header ->
                    val simplebox = header["createRenderer"]?.asObjectOrNull()
                        ?.get("commentSimpleboxRenderer")?.asObjectOrNull()
                    if (simplebox != null) {
                        currentUserAvatar = simplebox["authorThumbnail"]?.asObjectOrNull()
                            ?.get("thumbnails")?.asArrayOrNull()
                            ?.lastOrNull()?.asObjectOrNull()
                            ?.get("url")?.strOrNull()
                            ?: currentUserAvatar
                        createCommentParams = findStringByKey(simplebox, "createCommentParams")
                            ?: createCommentParams
                    }
                }

                itemObj["commentThreadRenderer"]?.asObjectOrNull()?.let { thread ->
                    parseThread(thread, entitiesByKey, toolbarsByKey)?.let(comments::add)
                }

                itemObj["commentViewModel"]?.asObjectOrNull()?.let { viewModel ->
                    val inner = viewModel["commentViewModel"]?.asObjectOrNull() ?: viewModel
                    parseViewModelComment(inner, null, entitiesByKey, toolbarsByKey)?.let(comments::add)
                }

                itemObj["commentRenderer"]?.asObjectOrNull()?.let { renderer ->
                    parseLegacyCommentRenderer(renderer, null)?.let(comments::add)
                }

                extractContinuationToken(itemObj)?.let { token ->
                    nextContinuation = token
                }
            }
        }

        return CommentsPage(
            comments = comments,
            totalCountText = initialTotalCount,
            continuation = nextContinuation,
            createCommentParams = createCommentParams,
            currentUserAvatarUrl = currentUserAvatar,
            commentsDisabled = false,
        )
    }

    private fun parseThread(
        thread: JsonObject,
        entitiesByKey: Map<String, JsonObject>,
        toolbarsByKey: Map<String, JsonObject>,
    ): CommentItem? {
        val repliesRenderer = thread["replies"]?.asObjectOrNull()
            ?.get("commentRepliesRenderer")?.asObjectOrNull()
        val repliesContinuation = repliesRenderer?.get("contents")?.asArrayOrNull()
            ?.firstNotNullOfOrNull { extractContinuationToken(it.asObjectOrNull()) }
        val replyCountFromThread = repliesRenderer?.get("viewReplies")?.asObjectOrNull()
            ?.get("buttonRenderer")?.asObjectOrNull()
            ?.get("text")?.readRunsText()

        thread["commentViewModel"]?.asObjectOrNull()?.let { outerVm ->
            val vm = outerVm["commentViewModel"]?.asObjectOrNull() ?: outerVm
            return parseViewModelComment(vm, repliesRenderer, entitiesByKey, toolbarsByKey)
        }

        thread["comment"]?.asObjectOrNull()?.get("commentRenderer")?.asObjectOrNull()?.let { legacy ->
            return parseLegacyCommentRenderer(
                renderer = legacy,
                repliesContinuation = repliesContinuation,
                fallbackReplyCountText = replyCountFromThread,
            )
        }

        return null
    }

    private fun parseViewModelComment(
        vm: JsonObject,
        repliesRenderer: JsonObject?,
        entitiesByKey: Map<String, JsonObject>,
        toolbarsByKey: Map<String, JsonObject>,
    ): CommentItem? {
        val commentKey = vm["commentKey"]?.strOrNull() ?: return null
        val entity = entitiesByKey[commentKey] ?: return null
        val props = entity["properties"]?.asObjectOrNull() ?: return null
        val commentId = props["commentId"]?.strOrNull() ?: vm["commentId"]?.strOrNull() ?: commentKey
        val text = props["content"]?.asObjectOrNull()?.get("content")?.strOrNull() ?: ""
        val publishedTime = props["publishedTime"]?.strOrNull() ?: ""

        val author = entity["author"]?.asObjectOrNull()
        val authorName = author?.get("displayName")?.strOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: props["authorButtonA11y"]?.strOrNull()
            ?: "Unknown"
        val avatarUrl = author?.get("avatarThumbnailUrl")?.strOrNull()
        val isVerified = author?.get("isVerified")?.asPrimitiveOrNull()?.booleanOrNull ?: false
        val isCreator = author?.get("isCreator")?.asPrimitiveOrNull()?.booleanOrNull ?: false

        val toolbar = entity["toolbar"]?.asObjectOrNull()
        val likeCount = toolbar?.get("likeCountNotliked")?.strOrNull()
            ?.takeIf { it.isNotBlank() && it != "0" }
            ?: toolbar?.get("likeCountLiked")?.strOrNull()?.takeIf { it.isNotBlank() && it != "0" }

        val replyCountRaw = toolbar?.get("replyCount")?.strOrNull()?.takeIf { it.isNotBlank() && it != "0" }
            ?: repliesRenderer?.get("viewReplies")?.asObjectOrNull()
                ?.get("buttonRenderer")?.asObjectOrNull()
                ?.get("text")?.readRunsText()

        val repliesContinuation = repliesRenderer?.get("contents")?.asArrayOrNull()
            ?.firstNotNullOfOrNull { extractContinuationToken(it.asObjectOrNull()) }

        val toolbarSurfaceKey = vm["toolbarSurfaceKey"]?.strOrNull()
        val toolbarSurface = toolbarSurfaceKey?.let { toolbarsByKey[it] }
        val createReplyParams = toolbarSurface?.let { findStringByKey(it, "createReplyParams") }

        return CommentItem(
            commentId = commentId,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
            isVerified = isVerified,
            isCreator = isCreator,
            text = text,
            publishedTime = publishedTime,
            likeCountText = likeCount,
            replyCountText = replyCountRaw,
            repliesContinuation = repliesContinuation,
            createReplyParams = createReplyParams,
        )
    }

    private fun parseLegacyCommentRenderer(
        renderer: JsonObject,
        repliesContinuation: String?,
        fallbackReplyCountText: String? = null,
    ): CommentItem? {
        val commentId = renderer["commentId"]?.strOrNull() ?: return null
        val authorName = renderer["authorText"]?.readRunsText() ?: "Unknown"
        val avatarUrl = renderer["authorThumbnail"]?.asObjectOrNull()
            ?.get("thumbnails")?.asArrayOrNull()
            ?.lastOrNull()?.asObjectOrNull()
            ?.get("url")?.strOrNull()
        val text = renderer["contentText"]?.readRunsText() ?: ""
        val publishedTime = renderer["publishedTimeText"]?.readRunsText() ?: ""
        val likeCount = renderer["voteCount"]?.readRunsText()?.takeIf { it.isNotBlank() && it != "0" }
        val replyCount = renderer["replyCount"]?.asPrimitiveOrNull()?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "0" }
            ?: fallbackReplyCountText
        val createReplyParams = findStringByKey(renderer, "createReplyParams")

        return CommentItem(
            commentId = commentId,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
            isVerified = false,
            isCreator = renderer["authorIsChannelOwner"]?.asPrimitiveOrNull()?.booleanOrNull ?: false,
            text = text,
            publishedTime = publishedTime,
            likeCountText = likeCount,
            replyCountText = replyCount,
            repliesContinuation = repliesContinuation,
            createReplyParams = createReplyParams,
        )
    }

    private fun extractContinuationToken(obj: JsonObject?): String? {
        obj ?: return null
        return obj["continuationItemRenderer"]?.asObjectOrNull()
            ?.get("continuationEndpoint")?.asObjectOrNull()
            ?.get("continuationCommand")?.asObjectOrNull()
            ?.get("token")?.strOrNull()
    }

    private fun findStringByKey(element: JsonElement?, targetKey: String): String? {
        when (element) {
            is JsonObject -> {
                element[targetKey]?.strOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
                for (value in element.values) {
                    findStringByKey(value, targetKey)?.let { return it }
                }
            }
            is JsonArray -> {
                for (item in element) {
                    findStringByKey(item, targetKey)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun JsonElement?.readRunsText(): String? {
        val obj = asObjectOrNull() ?: return strOrNull()
        obj["simpleText"]?.strOrNull()?.let { return it }
        val runs = obj["runs"]?.asArrayOrNull() ?: return null
        val joined = buildString {
            for (run in runs) {
                append(run.asObjectOrNull()?.get("text")?.strOrNull().orEmpty())
            }
        }
        return joined.takeIf { it.isNotBlank() }
    }

    private fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonElement?.asPrimitiveOrNull(): JsonPrimitive? = this as? JsonPrimitive
    private fun JsonElement?.strOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
}
