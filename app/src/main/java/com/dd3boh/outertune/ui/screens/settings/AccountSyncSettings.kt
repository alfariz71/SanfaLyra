/*
 * Copyright (C) 2024 z-huang/InnerTune
 * Copyright (C) 2025 O‌ute‌rTu‌ne Project
 *
 * SPDX-License-Identifier: GPL-3.0
 *
 * For any other attributions, refer to the git commit history
 */

package com.dd3boh.outertune.ui.screens.settings

import com.dd3boh.outertune.ui.component.FloatingTopBar

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.dd3boh.outertune.LocalPlayerConnection
import com.dd3boh.outertune.R
import com.dd3boh.outertune.constants.SocialShareListeningKey
import com.dd3boh.outertune.constants.Unreleased
import com.dd3boh.outertune.social.SocialRepository
import com.dd3boh.outertune.ui.component.ColumnWithContentPadding
import com.dd3boh.outertune.ui.component.PreferenceEntry
import com.dd3boh.outertune.ui.component.PreferenceGroupTitle
import com.dd3boh.outertune.ui.component.SwitchPreference
import com.dd3boh.outertune.utils.rememberPreference
import com.dd3boh.outertune.ui.screens.settings.fragments.AccountExtrasFrag
import com.dd3boh.outertune.ui.screens.settings.fragments.AccountFrag
import com.dd3boh.outertune.ui.screens.settings.fragments.LastFmFrag
import com.dd3boh.outertune.ui.screens.settings.fragments.ListenBrainzFrag
import com.dd3boh.outertune.ui.screens.settings.fragments.SyncAutoFrag
import com.dd3boh.outertune.ui.screens.settings.fragments.SyncManualFrag
import com.dd3boh.outertune.ui.screens.settings.fragments.SyncParamsFrag

@SuppressLint("PrivateResource")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSyncSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    ColumnWithContentPadding(
        modifier = Modifier.fillMaxHeight(),
        columnModifier = Modifier
            .padding(horizontal = 16.dp)
    ) {
        PreferenceGroupTitle(
            title = stringResource(R.string.account)
        )

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            AccountFrag(navController)
        }
        Spacer(modifier = Modifier.height(16.dp))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            AccountExtrasFrag()
        }
        Spacer(modifier = Modifier.height(16.dp))

        val mySocialProfile by SocialRepository.myProfile.collectAsState()
        val hasRecoveryPin by SocialRepository.hasRecoveryPin.collectAsState()
        val (shareListening, onShareListeningChange) = rememberPreference(SocialShareListeningKey, defaultValue = true)
        val playerConnection = LocalPlayerConnection.current

        PreferenceGroupTitle(
            title = stringResource(R.string.grp_social_friends)
        )
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            PreferenceEntry(
                modifier = Modifier.settingRow(R.string.social_settings_profile),
                title = { Text(stringResource(R.string.social_settings_profile)) },
                description = mySocialProfile?.let { "${it.displayName} (@${it.username})" }
                    ?: stringResource(R.string.social_settings_profile_desc_none),
                icon = { Icon(Icons.Rounded.Group, null) },
                onClick = { navController.navigate("friends") }
            )
            PreferenceEntry(
                modifier = Modifier.settingRow(R.string.social_settings_device_recovery),
                title = { Text(stringResource(R.string.social_settings_device_recovery)) },
                description = stringResource(
                    if (hasRecoveryPin) R.string.social_settings_device_linked
                    else R.string.social_settings_device_unlinked
                ),
                icon = { Icon(Icons.Rounded.Lock, null) },
                onClick = { navController.navigate("friends") }
            )
            SwitchPreference(
                modifier = Modifier.settingRow(R.string.social_share_listening),
                title = { Text(stringResource(R.string.social_share_listening)) },
                description = stringResource(R.string.social_share_listening_desc),
                icon = { Icon(Icons.Rounded.Headphones, null) },
                checked = shareListening,
                onCheckedChange = { enabled ->
                    onShareListeningChange(enabled)
                    val svc = playerConnection?.service
                    SocialRepository.onPlaybackStateChanged(
                        song = playerConnection?.mediaMetadata?.value ?: svc?.currentMediaMetadata?.value,
                        isPlaying = svc?.exoPlayer?.isPlaying == true,
                        roomCode = svc?.together?.value?.code?.pretty,
                    )
                }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        PreferenceGroupTitle(
            title = stringResource(R.string.grp_lastfm)
        )
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            LastFmFrag(navController)
        }
        Spacer(modifier = Modifier.height(16.dp))

        // In place of Last.fm, whose API wants a paid plan from 1 Dec 2026.
        if (Unreleased.LISTENBRAINZ) {
            PreferenceGroupTitle(
                title = stringResource(R.string.grp_listenbrainz)
            )
            ElevatedCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                ListenBrainzFrag()
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        PreferenceGroupTitle(
            title = stringResource(R.string.grp_sync)
        )

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            SyncAutoFrag()
        }
        Spacer(modifier = Modifier.height(16.dp))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            SyncManualFrag()
        }
        Spacer(modifier = Modifier.height(16.dp))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            SyncParamsFrag()
        }
    }

    FloatingTopBar(title = stringResource(R.string.grp_account_sync), navController = navController)
}

