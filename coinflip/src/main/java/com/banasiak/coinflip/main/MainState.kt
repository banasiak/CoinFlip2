package com.banasiak.coinflip.main

import android.os.Parcelable
import androidx.annotation.StringRes
import com.banasiak.coinflip.R
import com.banasiak.coinflip.common.Coin
import com.banasiak.coinflip.common.Stats
import com.banasiak.coinflip.ui.DurationAnimationDrawable
import com.banasiak.coinflip.util.AnimationHelper
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize

/**
 * How long a run has to be before it is drawn. A run of one is just "the last flip" — every flip
 * would carry a `×1` that says nothing — so the line reads exactly as it always did until a result
 * actually repeats. [MainState.streakCount] and [MainState.standingStreak] still hold the true run
 * at one; this is a display rule, which [MainState.drawsRun] applies.
 */
const val MIN_DRAWN_STREAK = 2L

@Parcelize
data class MainState(
  @IgnoredOnParcel val animation: DurationAnimationDrawable? = null,
  val coinImageType: CoinImageType = CoinImageType.PLACEHOLDER,
  val drawnCoin: String? = null,
  val dynamicColors: Boolean = false,
  @param:StringRes val instructionsText: Int = R.string.instructions_tap_shake,
  val labels: Pair<String?, String?> = Pair(null, null),
  val paused: Boolean = false,
  val resetVisible: Boolean = false,
  val result: Coin.Result = Coin.Result(Coin.Value.UNKNOWN, AnimationHelper.Permutation.UNKNOWN, null),
  val resultVisible: Boolean = false,
  val shakeEnabled: Boolean = false,
  val shakeSensitivity: Int = 0,
  val stats: Stats = Stats(),
  val statsVisible: Boolean = true,
  val streakVisible: Boolean = false,
  val headsCount: Long = 0,
  val tailsCount: Long = 0,
  val streakCount: Long = 0,
  // the current run while the placeholder is up, for the Current Streak section; zero once a flip
  // starts, when the result line takes over showing the run
  val standingStreak: Long = 0
) : Parcelable {
  /** Whether a run of [count] is drawn, as `×n` on the result line or in Current Streak. */
  fun drawsRun(count: Long): Boolean = streakVisible && count >= MIN_DRAWN_STREAK

  /**
   * This state with the counts on screen caught up to [stats], and the run on the result line at
   * [streak]. They lag [stats] while a flip is in the air, so they don't give the result away.
   */
  fun withCounts(stats: Stats, streak: Long = stats.streak): MainState =
    copy(headsCount = stats.count(Coin.Value.HEADS), tailsCount = stats.count(Coin.Value.TAILS), streakCount = streak)
}

sealed class MainAction {
  data object OnBackground : MainAction()
  data object OnPause : MainAction()
  data class SetRimColors(val heads: Int, val tails: Int) : MainAction()
  data object OnResume : MainAction()
  data object ResetStats : MainAction()
  data object Shake : MainAction()
  data object TapAbout : MainAction()
  data object TapCoin : MainAction()
  data object TapDiagnostics : MainAction()
  data object TapSettings : MainAction()
}

sealed class MainEffect {
  data object FlipCoin : MainEffect()
  data object ToAbout : MainEffect()
  data object ToDiagnostics : MainEffect()
  data object ToSettings : MainEffect()
  data object ShowRateDialog : MainEffect()
}

enum class CoinImageType {
  ANIMATION,
  IMAGE,
  PLACEHOLDER
}