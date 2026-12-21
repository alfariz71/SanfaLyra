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
import android.content.Context
import android.content.Intent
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
    private const val TAG = "SocialChatNotice"

    fun inFront(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    fun showMessageNotification(
        context: Context,
        senderName: String,
        friendId: String,
        message: DirectMessage,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val preview = when {
            !message.roomCode.isNullOrBlank() ->
                context.getString(R.string.social_notif_room_invite, senderName)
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

        runCatching {
            NotificationManagerCompat.from(context).notify(friendId.hashCode(), notification)
        }.onFailure {
            Log.w(TAG, "Failed to post chat notification", it)
        }
    }

    fun cancelForFriend(context: Context, friendId: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(friendId.hashCode()) }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.social_notif_channel_chat),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )
    }
}
