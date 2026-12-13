package com.banasiak.coinflip.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.banasiak.coinflip.common.Coin

/**
 * The name this face goes by: its custom label from [labels], heads first and tails second, or
 * else the default name. [Coin.Value.UNKNOWN], no face at all, has no name and reads as empty.
 */
@Composable
fun Coin.Value.label(labels: Pair<String?, String?>): String =
  when (this) {
    Coin.Value.HEADS -> labels.first
    Coin.Value.TAILS -> labels.second
    Coin.Value.UNKNOWN -> null
  } ?: stringResource(string)