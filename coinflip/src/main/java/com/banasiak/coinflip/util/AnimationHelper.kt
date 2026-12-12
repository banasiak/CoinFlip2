package com.banasiak.coinflip.util

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.util.DisplayMetrics
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.VisibleForTesting
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import com.banasiak.coinflip.R
import com.banasiak.coinflip.common.BuildInfo
import com.banasiak.coinflip.common.CoinType
import com.banasiak.coinflip.common.CustomCoin
import com.banasiak.coinflip.settings.Setting
import com.banasiak.coinflip.ui.DurationAnimationDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnimationHelper @Inject constructor(
  private val buildInfo: BuildInfo,
  private val clock: Clock,
  private val resources: Resources,
  private val customCoins: CustomCoinStore
) {
  companion object {
    private const val FRAME_DURATION = 20 // milliseconds

    // the edge sits between the two faces, so it takes an even mix of their two rim colors
    private const val EDGE_BLEND = 0.5f
  }

  // the colors the custom coin's rim is drawn in; null for a shipped coin, which has its own
  // artwork, and for a custom coin whose owner turned the rim off
  data class RimColors(@param:ColorInt val heads: Int, @param:ColorInt val tails: Int)

  // written on Dispatchers.IO and read on Main during flips, so publish as a single volatile reference swap
  @Volatile
  var animations: Map<Permutation, DurationAnimationDrawable> = emptyMap()
    private set

  @Volatile
  private var loadedKey: String? = null

  suspend fun loadAnimationsForCoin(prefix: String, rim: RimColors?) {
    withContext(Dispatchers.IO) {
      val key = cacheKey(prefix, rim)
      // skip the bitmap work when the same coin is already loaded; "random" rerolls on every load
      if (key == loadedKey && prefix != CoinType.RANDOM.prefix) return@withContext
      val startTime = clock.millis()
      // a stored prefix can name a coin this build no longer ships -- or a custom coin whose files
      // have since been removed -- so fall back rather than leave the screen nothing to draw
      val own = facesForPrefix(prefix, rim)
      val faces = own ?: facesForPrefix(Setting.COIN.default, rim)
      loadedKey = key
      if (faces == null) {
        Timber.w("No artwork for '$prefix', nor for the default coin. Leaving the coin unanimated.")
        animations = emptyMap()
        return@withContext
      }
      // the edge is tinted only when the custom coin's own artwork is what actually loaded and its
      // rim is on; a fallback to a shipped coin takes the shipped grey with it, and so does a coin
      // the user asked to leave unringed
      generateAnimations(faces.first, faces.second, edge(rim.takeIf { own != null && prefix == CustomCoin.PREFIX }))
      Timber.i("Animations generated in: ${clock.millis() - startTime} milliseconds")
    }
  }

  /**
   * What makes one coin's artwork a *different coin* rather than the same one redrawn: the prefix,
   * plus [CustomCoinStore.revision] for the custom coin. Free of the rim colors, unlike [cacheKey].
   */
  fun identity(prefix: String): String = if (prefix == CustomCoin.PREFIX) "$prefix:${customCoins.revision}" else prefix

  // the colors are what survive a light/dark switch, which recreates the activity but not this singleton
  @VisibleForTesting
  internal fun cacheKey(prefix: String, rim: RimColors?): String =
    if (prefix == CustomCoin.PREFIX) "${identity(prefix)}:${rim?.heads}:${rim?.tails}" else prefix

  private fun facesForPrefix(prefix: String, rim: RimColors?): Pair<BitmapDrawable, BitmapDrawable>? =
    if (prefix == CustomCoin.PREFIX) customFaces(rim) else shippedFaces(prefix)

  // the rim goes on the full-size face, before resizeBitmapDrawable squashes the frames: a ring
  // added afterwards would stay round while the coin turned inside it
  private fun customFaces(rim: RimColors?): Pair<BitmapDrawable, BitmapDrawable>? {
    val (heads, tails) = customCoins.faces() ?: return null
    if (rim != null) {
      CoinImage.drawRim(heads, rim.heads)
      CoinImage.drawRim(tails, rim.tails)
    }
    return Pair(heads.toDrawable(resources), tails.toDrawable(resources))
  }

  private fun shippedFaces(prefix: String): Pair<BitmapDrawable, BitmapDrawable>? {
    val (heads, tails) = getIdentifiersForPrefix(prefix)
    return Pair(bitmapDrawable(heads) ?: return null, bitmapDrawable(tails) ?: return null)
  }

  private fun edge(rim: RimColors?): BitmapDrawable {
    val edge = ResourcesCompat.getDrawable(resources, R.drawable.edge, null) as BitmapDrawable
    if (rim == null) return edge
    val color = ColorUtils.blendARGB(rim.heads, rim.tails, EDGE_BLEND)
    return CoinImage.tinted(edge.bitmap, color).toDrawable(resources)
  }

  // the coin drawables are addressed by name, so one this build no longer ships is a runtime fact
  // rather than a build error; null here is what reaches the fallback above instead of crashing
  private fun bitmapDrawable(@DrawableRes id: Int): BitmapDrawable? =
    if (id == 0) null else ResourcesCompat.getDrawable(resources, id, null) as? BitmapDrawable

  @SuppressLint("DiscouragedApi") // lol
  @VisibleForTesting
  internal fun getIdentifiersForPrefix(prefix: String): Pair<Int, Int> {
    val newPrefix = if (prefix == CoinType.RANDOM.prefix) CoinType.flippable.random().prefix else prefix
    Timber.d("coin selected: $newPrefix")
    val heads = resources.getIdentifier("${newPrefix}_heads", "drawable", buildInfo.packageName)
    val tails = resources.getIdentifier("${newPrefix}_tails", "drawable", buildInfo.packageName)
    return Pair(heads, tails)
  }

  // heads and tails are the full-size faces; the narrower frames are derived from them here
  private fun generateAnimations(heads: BitmapDrawable, tails: BitmapDrawable, edge: BitmapDrawable) {
    val a = Face(heads, backdrop)
    val b = Face(tails, backdrop)

    animations =
      Permutation.entries
        .mapNotNull { permutation ->
          // a permutation with no frames gets no entry at all: an empty AnimationDrawable is worse
          // than a missing one, because getLastFrame() reads index -1 on it and callers' null checks
          // never get the chance to fire
          val faces = permutation.faces(a, b, placeholder) ?: return@mapNotNull null
          permutation to animatedDrawable(faces, edge)
        }.toMap()
  }

  // the backdrop ships with the app rather than being addressed by name, so unlike the faces it
  // cannot go missing
  private val backdrop by lazy { ResourcesCompat.getDrawable(resources, R.drawable.background, null) as BitmapDrawable }

  // the same for every coin, so drawn once rather than on every load
  private val placeholder by lazy { Face(placeholderFace(backdrop), backdrop) }

  // drawn at the backdrop's pixel size and tagged mdpi, exactly as the resource loader hands back a
  // shipped face, or it would overflow the backdrop it is composited onto
  private fun placeholderFace(bg: BitmapDrawable): BitmapDrawable {
    val bitmap = createBitmap(bg.bitmap.width, bg.bitmap.height)
    val vector = ResourcesCompat.getDrawable(resources, R.drawable.coin_placeholder, null)!!
    vector.setBounds(0, 0, bitmap.width, bitmap.height)
    vector.draw(Canvas(bitmap))
    bitmap.density = DisplayMetrics.DENSITY_MEDIUM
    return bitmap.toDrawable(resources)
  }

  // one side of the coin at each width a turn shows it at, full width first
  private inner class Face(full: BitmapDrawable, bg: BitmapDrawable) {
    val widths =
      listOf(full, resizeBitmapDrawable(full, bg, 0.75f), resizeBitmapDrawable(full, bg, 0.5f), resizeBitmapDrawable(full, bg, 0.25f))
  }

  // each half turn narrows one face to the edge and widens the next to just short of full, and the
  // last face lands at full width. The whir's swells and the landing's frame are timed against these
  // counts: 8 frames a half turn, 41 frames for five half turns and 49 for six
  private fun animatedDrawable(faces: List<Face>, edge: BitmapDrawable): DurationAnimationDrawable {
    val animation = DurationAnimationDrawable()
    animation.isOneShot = true
    for ((from, to) in faces.zipWithNext()) {
      from.widths.forEach { animation.addFrame(it, FRAME_DURATION) }
      animation.addFrame(edge, FRAME_DURATION)
      to.widths.reversed().dropLast(1).forEach { animation.addFrame(it, FRAME_DURATION) }
    }
    animation.addFrame(faces.last().widths.first(), FRAME_DURATION)
    return animation
  }

  private fun resizeBitmapDrawable(
    image: BitmapDrawable,
    background: BitmapDrawable,
    widthScale: Float
  ): BitmapDrawable {
    // load the transparent background and convert to a bitmap
    val backgroundBitmap = background.bitmap

    // convert the passed in image to a bitmap and resize according to parameters
    val imageBitmap = image.bitmap
    val width = (imageBitmap.width * widthScale).toInt()
    val height = imageBitmap.height
    val scaledBitmap = imageBitmap.scale(width, height)
    scaledBitmap.density = Bitmap.DENSITY_NONE

    // create a new canvas to combine the two images on
    val comboImageBitmap = createBitmap(backgroundBitmap.width, backgroundBitmap.height)
    comboImageBitmap.density = Bitmap.DENSITY_NONE
    val canvas = Canvas(comboImageBitmap)

    // add the background as well as the new image to the horizontal center of the image
    canvas.drawBitmap(backgroundBitmap, 0f, 0f, null)
    canvas.drawBitmap(scaledBitmap, (backgroundBitmap.width - scaledBitmap.width) / 2f, 0f, null)

    // convert the new combo image bitmap to a BitmapDrawable
    return comboImageBitmap.toDrawable(resources)
  }

  enum class Permutation {
    HEADS_HEADS,
    HEADS_TAILS,
    TAILS_HEADS,
    TAILS_TAILS,

    // from the placeholder coin, which only the first half turn shows
    UNKNOWN_HEADS,
    UNKNOWN_TAILS,
    UNKNOWN;

    /**
     * The faces the coin shows in turn, from the one it starts on to the one it lands on: six half
     * turns when it lands where it started and five when it changes face, so every flip lasts as
     * long as it always has. Null for [UNKNOWN], which has no flip to draw.
     */
    internal fun <T> faces(heads: T, tails: T, placeholder: T): List<T>? {
      val (start, landing) =
        when (this) {
          HEADS_HEADS -> heads to heads
          HEADS_TAILS -> heads to tails
          TAILS_HEADS -> tails to heads
          TAILS_TAILS -> tails to tails
          UNKNOWN_HEADS -> placeholder to heads
          UNKNOWN_TAILS -> placeholder to tails
          UNKNOWN -> return null
        }
      val other = if (landing == heads) tails else heads
      val halfTurns = if (start == landing) 6 else 5
      // the faces alternate counting back from the landing face, and the starting face goes first
      return listOf(start) + (1..halfTurns).map { if ((halfTurns - it) % 2 == 0) landing else other }
    }
  }
}