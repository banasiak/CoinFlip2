package com.banasiak.coinflip.main

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banasiak.coinflip.R
import com.banasiak.coinflip.common.Coin
import com.banasiak.coinflip.common.CoinType
import com.banasiak.coinflip.common.CustomCoin
import com.banasiak.coinflip.common.Stats
import com.banasiak.coinflip.extensions.restore
import com.banasiak.coinflip.extensions.save
import com.banasiak.coinflip.settings.SettingsManager
import com.banasiak.coinflip.util.AnimationHelper
import com.banasiak.coinflip.util.SoundHelper
import com.banasiak.coinflip.util.VibrationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * How long a run has to be before beating your own record earns the fanfare. Short records are set
 * within the first handful of flips, so celebrating those would fire a five-second sound constantly
 * early on. Ten is also the bar the bit itself uses — "ten heads in a row" is the win condition
 * everyone who built one of these settled on — and it is genuinely rare: the wait roughly doubles
 * per step, so a first run of ten takes about 1,000 flips, an eleven about 2,000.
 */
private const val FANFARE_THRESHOLD = 10L

/** Decided in [MainViewModel.flipCoin]: a new record compares against the stats from before the flip, which are gone once they are committed. */
private enum class Landing { ORDINARY, NEW_RECORD, HUNDREDTH }

@HiltViewModel
class MainViewModel @Inject constructor(
  private val animationHelper: AnimationHelper,
  private val coin: Coin,
  private val settings: SettingsManager,
  private val soundHelper: SoundHelper,
  private val vibrationHelper: VibrationHelper,
  private val savedState: SavedStateHandle
) : ViewModel() {
  private var state = savedState.restore() ?: MainState()
    private set(value) {
      field = value
      // emit the new state when it changes
      Timber.d("emitState(): $value")
      _stateFlow.tryEmit(value)
    }

  private val _stateFlow = MutableStateFlow(state)
  val stateFlow = _stateFlow.asStateFlow()

  private val _effectFlow = MutableSharedFlow<MainEffect>(extraBufferCapacity = 1)
  val effectFlow = _effectFlow.asSharedFlow()

  // postAction() and viewModelScope coroutines all run on the main dispatcher, so a plain field suffices
  private var isFlipping = false

  // the screen re-reports these on every composition, so there is nothing here to restore across
  // process death
  private var rimColors: AnimationHelper.RimColors? = null

  // whether the next resume is the app opening, which shows the placeholder, rather than a return
  // from Settings. A new ViewModel means the app is starting, cold or after process death
  private var opening = true

  fun postAction(action: MainAction) {
    Timber.d("postAction(): $action")
    when (action) {
      MainAction.OnBackground -> opening = true
      MainAction.OnPause -> onPause()
      is MainAction.SetRimColors -> onSetRimColors(action.heads, action.tails)
      MainAction.OnResume -> onResume()
      MainAction.ResetStats -> onResetStats()
      MainAction.TapAbout -> _effectFlow.tryEmit(MainEffect.ToAbout)
      MainAction.TapCoin -> flipCoin()
      MainAction.Shake -> flipCoin()
      MainAction.TapDiagnostics -> _effectFlow.tryEmit(MainEffect.ToDiagnostics)
      MainAction.TapSettings -> _effectFlow.tryEmit(MainEffect.ToSettings)
    }
  }

  private fun onResume() {
    val instructions = if (settings.shakeEnabled) R.string.instructions_tap_shake else R.string.instructions_tap
    val stats = settings.loadStats()

    state =
      state.copy(
        dynamicColors = settings.dynamicColorsEnabled,
        instructionsText = instructions,
        labels = Pair(settings.customHeadsText, settings.customTailsText),
        paused = false,
        resetVisible = settings.showStats && settings.showQuickReset,
        shakeEnabled = settings.shakeEnabled,
        shakeSensitivity = settings.shakeSensitivity,
        stats = stats,
        statsVisible = settings.showStats,
        streakVisible = settings.showStreak
      )

    // mid-flip, state.result already holds what the animation has not revealed yet: restoring the
    // "previous" state here shows the result the coin is about to land on
    if (!isFlipping) restoreDisplay(stats)
    // cleared even mid-flip, or the next return from Settings would put the placeholder up as if
    // the app had just opened
    opening = false

    generateAnimations()
  }

  private fun restoreDisplay(stats: Stats) {
    val identity = animationHelper.identity(settings.coinPrefix)
    val placeholder =
      opening ||
        // already showing from the previous resume, and a return from Settings keeps it
        state.coinImageType == CoinImageType.PLACEHOLDER ||
        settings.coinPrefix == CoinType.RANDOM.prefix ||
        state.drawnCoin != identity
    val result =
      if (placeholder) {
        // the result line names the face on the coin, and the placeholder has none
        Coin.Result(Coin.Value.UNKNOWN, AnimationHelper.Permutation.UNKNOWN, null)
      } else {
        // the label can have been edited in Settings while the screen was away; the face it names has not
        state.result.copy(customLabel = state.result.value.customLabel(settings))
      }

    val animation = if (placeholder) null else animationHelper.animations[result.permutation]
    state =
      state.copy(
        animation = animation,
        coinImageType = if (animation == null) CoinImageType.PLACEHOLDER else CoinImageType.IMAGE,
        drawnCoin = identity,
        result = result,
        resultVisible = settings.textEnabled && result.value != Coin.Value.UNKNOWN,
        headsCount = stats.count(Coin.Value.HEADS),
        tailsCount = stats.count(Coin.Value.TAILS),
        streakCount = if (result.value == Coin.Value.UNKNOWN) 0 else stats.streak,
        standingStreak = if (placeholder) stats.streak else 0
      )
  }

  private fun onPause() {
    state = state.copy(paused = true, shakeEnabled = false)

    settings.persistStats(state.stats)
    savedState.save(state)
  }

  private fun flipCoin() {
    if (isFlipping) {
      Timber.d("flipCoin() already in progress. Ignoring.")
      return
    }
    // set before launching so the guard doesn't depend on the coroutine dispatching immediately
    isFlipping = true
    viewModelScope.launch {
      // the animation starts from the face the coin holds, so it has to be the one on screen. The
      // Diagnostics sheet flips the same coin without pausing this screen
      coin.restoreFace(if (state.coinImageType == CoinImageType.PLACEHOLDER) Coin.Value.UNKNOWN else state.result.value)
      // the heart and soul of this entire endeavor
      val result = coin.flip()

      val previous = state.stats
      val stats = previous.afterFlip(result.value)
      // the fanfare is for beating your own record, and only once the run is long enough to deserve
      // one (see FANFARE_THRESHOLD). Records are still kept when the display is switched off; the
      // sound is part of that display, so it goes quiet with it.
      val fanfare =
        state.streakVisible &&
          stats.streak >= FANFARE_THRESHOLD &&
          stats.record(result.value) > previous.record(result.value)

      // keeping it &#128175;...
      val landing =
        when {
          // the hundredth flip outranks a new record: it is the rarer of the two and it comes with a dialog
          stats.total % 100 == 0L -> Landing.HUNDREDTH
          fanfare -> Landing.NEW_RECORD
          else -> Landing.ORDINARY
        }

      val animationEnabled = settings.animationEnabled
      val animation = animationHelper.animations[result.permutation]

      state =
        state.copy(
          animation = animation,
          coinImageType = if (animationEnabled) CoinImageType.ANIMATION else CoinImageType.IMAGE,
          result = result,
          resultVisible = false,
          shakeEnabled = false,
          stats = stats,
          streakCount = 0,
          standingStreak = 0
        )
      _effectFlow.emit(MainEffect.FlipCoin)

      if (animationEnabled) {
        animation?.let {
          // vibrate and whir while animating
          vibrationHelper.vibrate(VibrationHelper.Vibration.SPIN)
          soundHelper.startSpin()
          try {
            // hold back the last 4 frames: onFlipFinished plays the landing sound and the THUD
            // haptic, and firing those a beat early is what makes them land with the coin settling
            // rather than trailing it. Latency compensation, not slack -- at 0 the audio arrives late.
            // Awaited, not delayed: a frame lasts whole vsyncs rather than its declared 20 ms, so a
            // delay summed from the durations lands after the coin does
            if (!it.awaitFrames(withoutFinal = 4)) Timber.d("the flip stopped drawing, landed on its declared timing")
          } finally {
            // a flip cancelled mid-air, by the screen closing, would otherwise leave both running
            vibrationHelper.stop()
            soundHelper.stopSpin()
          }
        }
      }

      onFlipFinished(landing)
      isFlipping = false
    }
  }

  private suspend fun onFlipFinished(landing: Landing) {
    // note: the displayed counts are updated here (after the flip lands), not in flipCoin()
    state =
      state.copy(
        resultVisible = settings.textEnabled,
        shakeEnabled = settings.shakeEnabled && !state.paused,
        headsCount = state.stats.count(Coin.Value.HEADS),
        tailsCount = state.stats.count(Coin.Value.TAILS),
        streakCount = state.stats.streak
      )

    // ask for free internet points every 100 flips
    if (landing == Landing.HUNDREDTH) {
      _effectFlow.emit(MainEffect.ShowRateDialog)
    }

    val sound =
      when (landing) {
        Landing.HUNDREDTH -> SoundHelper.Sound.ONEUP // Happy Easter, Ryan!
        Landing.NEW_RECORD -> SoundHelper.Sound.STREAK
        Landing.ORDINARY -> SoundHelper.Sound.COIN
      }
    soundHelper.playSound(sound)

    vibrationHelper.vibrate(VibrationHelper.Vibration.THUD)
  }

  private fun onSetRimColors(heads: Int, tails: Int) {
    val colors = AnimationHelper.RimColors(heads, tails)
    if (colors == rimColors) return
    rimColors = colors
    // a theme change has to redraw the custom coin's rim, and the helper is a singleton that
    // outlives the activity recreation a light/dark switch causes. Guarded because RANDOM rerolls
    // rather than taking the cache hit: an unconditional call would draw a second, different coin.
    if (needsRimColors()) generateAnimations()
  }

  // whether the coin on screen is drawn in the theme's colors, and so has to follow them
  private fun needsRimColors(): Boolean = settings.coinPrefix == CustomCoin.PREFIX && settings.customCoinRim

  private fun generateAnimations() {
    val prefix = settings.coinPrefix
    val rim = if (needsRimColors()) rimColors ?: return else null

    viewModelScope.launch {
      animationHelper.loadAnimationsForCoin(prefix, rim)
      showFace()
    }
  }

  private fun showFace() {
    // the placeholder is never swapped for a face that loaded behind it; only the next flip replaces it
    if (isFlipping || state.coinImageType == CoinImageType.PLACEHOLDER) return
    val animation = animationHelper.animations[state.result.permutation] ?: return
    state = state.copy(animation = animation, coinImageType = CoinImageType.IMAGE)
  }

  private fun onResetStats() {
    settings.resetStats()
    val stats = settings.loadStats()
    state =
      state.copy(
        stats = stats,
        headsCount = stats.count(Coin.Value.HEADS),
        tailsCount = stats.count(Coin.Value.TAILS),
        streakCount = stats.streak,
        standingStreak = 0
      )
  }
}