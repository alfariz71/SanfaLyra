/*
 * Copyright (C) 2025 O‌ute‌rTu‌ne Project
 *
 * SPDX-License-Identifier: GPL-3.0
 *
 * For any other attributions, refer to the git commit history
 */
package com.dd3boh.outertune.ui.screens.settings

import com.dd3boh.outertune.ui.component.FloatingTopBar

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.dd3boh.outertune.R
import com.dd3boh.outertune.ui.component.ColumnWithContentPadding
import com.dd3boh.outertune.ui.component.ContributorCard
import com.dd3boh.outertune.ui.component.ContributorInfo
import com.dd3boh.outertune.ui.component.ContributorType.CUSTOM
import com.dd3boh.outertune.ui.component.ContributorType.LEAD_DEVELOPER
import com.dd3boh.outertune.ui.component.ContributorType.MAINTAINER
import com.dd3boh.outertune.utils.AddressBook

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttributionScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    ColumnWithContentPadding(
        modifier = Modifier.fillMaxHeight(),
        columnModifier = Modifier
            .padding(horizontal = 16.dp)
    ) {
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            maintainers.map {
                ContributorCard(it)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            contributors.map {
                ContributorCard(
                    contributor = it,
                    descriptionColour = MaterialTheme.colorScheme.secondary
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            ContributorCard(
                contributor = ContributorInfo (
                    name = stringResource(R.string.all_contributors),
                    type = listOf(CUSTOM),
                    url = contributorsPage(AddressBook.current.code)
                )
            )
        }
    }

    FloatingTopBar(title = stringResource(R.string.attribution_title), navController = navController)
}

/**
 * SanfaLyra maintainer & upstream GPL-3.0 credits (InterTune -> OuterTune -> InnerTune).
 */
val maintainers = mutableListOf(
    ContributorInfo(
        name = "SanfaLyra",
        alias = "alfariz71",
        type = listOf(LEAD_DEVELOPER, MAINTAINER),
        description = "SanfaLyra fork maintainer (Friends, Chat & Video Player)",
        url = AddressBook.current.code
    ),
)

val contributors = mutableListOf(
    ContributorInfo(
        name = "Mel Boro",
        alias = "ItzSkyeYT",
        type = listOf(CUSTOM),
        description = "InterTune developer & upstream maintainer",
        url = "https://github.com/ItzSkyeYT"
    ),
    ContributorInfo(
        name = "Michael Zh",
        alias = "mikooomich",
        type = listOf(CUSTOM),
        description = "OuterTune lead developer and maintainer",
        url = "https://github.com/mikooomich"
    ),
    ContributorInfo(
        name = "Davide Garberi",
        alias = "DD3Boh",
        type = listOf(CUSTOM),
        description = "OuterTune lead developer",
        url = "https://github.com/DD3Boh"
    ),
    ContributorInfo(
        name = "Zion Huang",
        alias = "z-huang",
        type = listOf(CUSTOM),
        description = "InnerTune creator",
        url = "https://github.com/z-huang"
    ),
)

//val translators = mutableListOf(
//)

/**
 * Everyone who wrote InterTune's code, OuterTune's and InnerTune's people among them (the history is one): GitHub's
 * contributors page while the code is on GitHub, else the code's own page.
 */
internal fun contributorsPage(code: String): String =
    if (AddressBook.onGitHub(code)) "${code.trimEnd('/')}/graphs/contributors" else code
