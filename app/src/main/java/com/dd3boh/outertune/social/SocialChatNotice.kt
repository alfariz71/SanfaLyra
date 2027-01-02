/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.social

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dd3boh.outertune.MainActivity
import com.dd3boh.outertune.R

object SocialChatNotice {
    const val CHANNEL_ID = "sanfalyra_social_chat"
    const val SOCIAL_CHANNEL_ID = "sanfalyra_social_events"

    const val ACTION_ROOM_ALLOW = "com.dd3boh.outertune.social.ROOM_ALLOW"
    const val ACTION_ROOM_DENY = "com.dd3boh.outertune.social.ROOM_DENY"
    const val EXTRA_REQUEST_ID = "request_id"

    private const val TAG = "SocialChatNotice"
    private const val ROOM_REQ_ID_OFFSET = 41000
    private var receiverRegistered = false

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val requestId = intent.getLongExtra(EXTRA_REQUEST_ID, -1L)
            if (requestId <= 0L) return
            when (intent.action) {
                ACTION_ROOM_ALLOW -> {
                    cancelRoomJoinRequest(context, requestId)
                    SocialRepository.respondRoomJoinFromBackground(requestId, approve = true)
                }
                ACTION_ROOM_DENY -> {
                    cancelRoomJoinRequest(context, requestId)
                    SocialRepository.respondRoomJoinFromBackground(requestId, approve = false)
                }
            }
        }
    }

    fun registerActionReceiver(context: Context) {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_ROOM_ALLOW)
            addAction(ACTION_ROOM_DENY)
        }
        receiverRegistered = runCatching {
            ContextCompat.registerReceiver(context, actionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess
    }

    fun inFront(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun showMessageNotification(
        context: Context,
        senderName: String,
        friendId: String,
        message: DirectMessage,
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val preview = when {
            !message.roomCode.isNullOrBlank() ->
                context.getString(R.string.social_notif_room_invite, senderName)
            !message.imageUrl.isNullOrBlank() && message.isViewOnce ->
                context.getString(R.string.social_notif_view_once_photo)
            !message.imageUrl.isNullOrBlank() ->
                context.getString(R.string.social_notif_photo_share)
            !message.songTitle.isNullOrBlank() && message.body.isBlank() ->
                context.getString(R.string.social_notif_song_share, message.songTitle)
            else -> message.body.ifBlank { context.getString(R.string.social_chat_title) }
        }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sanfalyra://chat/$friendId"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            friendId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(senderName)
            .setContentText(preview)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        post(context, friendId.hashCode(), notification)
    }

    fun showFriendRequestNotification(context: Context, sender: SocialProfile) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sanfalyra://friends?tab=requests"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            ("freq_${sender.id}").hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, SOCIAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(context.getString(R.string.social_notif_friend_request_title))
            .setContentText(context.getString(R.string.social_notif_friend_request_body, sender.displayName, sender.username))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        post(context, ("freq_${sender.id}").hashCode(), notification)
    }

    fun showFriendAcceptedNotification(context: Context, friend: SocialProfile) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sanfalyra://friends"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            ("facc_${friend.id}").hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, SOCIAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(context.getString(R.string.social_notif_friend_accepted_title))
            .setContentText(context.getString(R.string.social_notif_friend_accepted_body, friend.displayName, friend.username))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        post(context, ("facc_${friend.id}").hashCode(), notification)
    }

    fun showRoomJoinRequestNotification(context: Context, req: RoomJoinRequestRow) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val notifId = ROOM_REQ_ID_OFFSET + req.id.toInt()
        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse("sanfalyra://friends"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val allowPending = PendingIntent.getBroadcast(
            context,
            notifId * 2 + 1,
            Intent(ACTION_ROOM_ALLOW).setPackage(context.packageName).putExtra(EXTRA_REQUEST_ID, req.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val denyPending = PendingIntent.getBroadcast(
            context,
            notifId * 2 + 2,
            Intent(ACTION_ROOM_DENY).setPackage(context.packageName).putExtra(EXTRA_REQUEST_ID, req.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val name = req.requesterName.ifBlank { "Friend" }
        val notification = NotificationCompat.Builder(context, SOCIAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(context.getString(R.string.social_room_request_title))
            .setContentText(context.getString(R.string.social_room_request_body, name))
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, context.getString(R.string.social_deny), denyPending)
            .addAction(0, context.getString(R.string.social_allow), allowPending)
            .build()

        post(context, notifId, notification)
    }

    fun showRoomJoinResultNotification(
        context: Context,
        hostName: String,
        approved: Boolean,
        roomCode: String?,
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val uri = if (approved && !roomCode.isNullOrBlank()) {
            "sanfalyra://together/${roomCode.replace("-", "")}"
        } else {
            "sanfalyra://friends"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            ("rres_$hostName").hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val body = if (approved) {
            context.getString(R.string.social_room_request_approved, hostName)
        } else {
            context.getString(R.string.social_room_request_denied, hostName)
        }
        val notification = NotificationCompat.Builder(context, SOCIAL_CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(context.getString(R.string.social_room_request_title))
            .setContentText(body)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        post(context, ("rres_$hostName").hashCode(), notification)
    }

    fun cancelRoomJoinRequest(context: Context, requestId: Long) {
        runCatching { NotificationManagerCompat.from(context).cancel(ROOM_REQ_ID_OFFSET + requestId.toInt()) }
    }

    fun cancelForFriend(context: Context, friendId: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(friendId.hashCode()) }
    }

    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
            .onFailure { Log.w(TAG, "Failed to post social notification", it) }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        mgr.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.social_notif_channel_chat),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )
        mgr.createNotificationChannel(
            NotificationChannel(
                SOCIAL_CHANNEL_ID,
                context.getString(R.string.social_notif_channel_social),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )
    }
}
