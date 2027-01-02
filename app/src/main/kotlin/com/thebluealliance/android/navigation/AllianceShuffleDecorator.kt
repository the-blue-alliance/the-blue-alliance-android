package com.thebluealliance.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation3.runtime.NavEntryDecorator
import com.thebluealliance.android.ui.components.LocalAllianceSeed
import kotlin.random.Random

/**
 * Shuffles which alliance color each team avatar sits on every time a screen opens. The colors hold
 * while the screen is open, including on the way back to it, so this goes after the saveable-state
 * decorator.
 */
@Composable
fun <T : Any> rememberAllianceShuffleNavEntryDecorator(): NavEntryDecorator<T> =
    remember {
        NavEntryDecorator(
            decorate = { entry ->
                val seed = rememberSaveable { Random.nextInt() }
                CompositionLocalProvider(LocalAllianceSeed provides seed) { entry.Content() }
            },
        )
    }
