package com.banasiak.coinflip

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.scopes.ActivityScoped
import javax.inject.Inject

/**
 * Where the main screen's placeholder coin is, so the splash screen's icon can land on it. The main
 * screen reports it once the placeholder is laid out, and [AppActivity] holds the splash until then.
 */
@ActivityScoped
class SplashHandoff @Inject constructor() {
  /** The placeholder's center and diameter, in window pixels, or null until it is laid out. */
  data class Coin(val centerX: Float, val centerY: Float, val diameter: Float)

  @Volatile
  var coin: Coin? = null

  /** True while the splash's icon glides to the placeholder, which is hidden until it arrives. */
  var placeholderHidden by mutableStateOf(false)
}