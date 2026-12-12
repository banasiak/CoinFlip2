package com.banasiak.coinflip.common

import android.os.Parcelable
import androidx.annotation.StringRes
import com.banasiak.coinflip.R
import com.banasiak.coinflip.settings.SettingsManager
import com.banasiak.coinflip.util.AnimationHelper
import kotlinx.parcelize.Parcelize
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Coin @Inject constructor(
  private val random: RNG,
  private val settings: SettingsManager
) {
  enum class Value(@param:StringRes val string: Int) {
    HEADS(R.string.heads),
    TAILS(R.string.tails),
    UNKNOWN(R.string.empty);

    fun customLabel(settingsManager: SettingsManager): String? =
      when (this) {
        HEADS -> settingsManager.customHeadsText
        TAILS -> settingsManager.customTailsText
        else -> null
      }
  }

  private var currentValue: Value = Value.HEADS

  fun flip(): Result {
    val current = currentValue
    val next = random.nextValue()
    currentValue = next
    return Result(next, permutation(current, next), next.customLabel(settings))
  }

  /**
   * Puts the coin back on [value], the face the screen is showing, which the next flip's animation
   * starts from. [Value.UNKNOWN] is the placeholder coin, which the flip turns away from into a face.
   */
  fun restoreFace(value: Value) {
    currentValue = value
  }

  fun isSecure(): Boolean = random.useSecureRandom

  private fun permutation(current: Value, next: Value): AnimationHelper.Permutation =
    when {
      current == Value.HEADS && next == Value.HEADS -> AnimationHelper.Permutation.HEADS_HEADS
      current == Value.HEADS && next == Value.TAILS -> AnimationHelper.Permutation.HEADS_TAILS
      current == Value.TAILS && next == Value.HEADS -> AnimationHelper.Permutation.TAILS_HEADS
      current == Value.TAILS && next == Value.TAILS -> AnimationHelper.Permutation.TAILS_TAILS
      current == Value.UNKNOWN && next == Value.HEADS -> AnimationHelper.Permutation.UNKNOWN_HEADS
      current == Value.UNKNOWN && next == Value.TAILS -> AnimationHelper.Permutation.UNKNOWN_TAILS
      else -> AnimationHelper.Permutation.UNKNOWN
    }

  private fun RNG.nextValue(): Value {
    val next = this.nextBoolean()
    return if (next) Value.HEADS else Value.TAILS
  }

  @Parcelize
  data class Result(val value: Value, val permutation: AnimationHelper.Permutation, val customLabel: String? = null) : Parcelable
}