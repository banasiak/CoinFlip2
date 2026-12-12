package com.banasiak.coinflip

import android.animation.ValueAnimator
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.animation.PathInterpolator
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import androidx.core.content.res.ResourcesCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.min

// how many of the foreground's 108 units the splash's icon view spans. From API 31 the system's
// view shows the middle 72, as a launcher's mask does; below that, core-splashscreen's view shows
// the whole canvas, masked to a circle
private val ICON_VIEW_UNITS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 72f else 108f

// a cap on the hold, in case the placeholder is never laid out
private const val HOLD_LIMIT_MS = 1_000L

private const val EXIT_MS = 450L

// the share of the exit the splash's background takes to fade
private const val BACKGROUND_FADE = 0.6f

@AndroidEntryPoint
class AppActivity : AppCompatActivity() {
  @Inject lateinit var splashHandoff: SplashHandoff

  override fun onCreate(savedInstanceState: Bundle?) {
    val splash = installSplashScreen()
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    // only on a launch: both calls take effect on every onCreate, splash or not. The hold stops the
    // window drawing, and below 31 the exit listener builds its own splash, so a recreation for a
    // theme change would show the icon and wait out the hold for a placeholder that never appears
    if (savedInstanceState == null) {
      val shownAt = SystemClock.uptimeMillis()
      splash.setKeepOnScreenCondition { splashHandoff.coin == null && SystemClock.uptimeMillis() - shownAt < HOLD_LIMIT_MS }
      splash.setOnExitAnimationListener { provider -> exitSplash(provider, splashHandoff.coin) }
    }
    setContentView(R.layout.activity_app)
  }

  private fun exitSplash(provider: SplashScreenViewProvider, placeholder: SplashHandoff.Coin?) {
    val splash = provider.view
    val icon = provider.iconView
    // a launch from inside the app, such as Settings relaunching it for a new theme, gets a splash
    // with no icon, and an icon of no size would scale to NaN and crash; that splash just fades
    val coin = placeholder?.takeIf { icon.width > 0 && icon.height > 0 && it.diameter > 0f }
    val location = IntArray(2).also(icon::getLocationInWindow)
    // the coin's share of the icon view, with its size written by store/scripts/icon.py
    val coinShare = ResourcesCompat.getFloat(resources, R.dimen.icon_coin_units) / ICON_VIEW_UNITS
    val scale = coin?.let { it.diameter / (icon.width * coinShare) } ?: 1f
    val dx = coin?.let { it.centerX - (location[0] + icon.width / 2f) } ?: 0f
    val dy = coin?.let { it.centerY - (location[1] + icon.height / 2f) } ?: 0f
    // a ColorDrawable on every API level this has been tried on, but fading it is only a nicety
    val background = splash.background?.mutate()
    // hidden until the icon arrives over it, or the background's fade shows two coins
    splashHandoff.placeholderHidden = coin != null

    ValueAnimator.ofFloat(0f, 1f).apply {
      duration = EXIT_MS
      interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
      addUpdateListener {
        val t = it.animatedValue as Float
        if (coin != null) {
          icon.translationX = dx * t
          icon.translationY = dy * t
          icon.scaleX = 1f + (scale - 1f) * t
          icon.scaleY = icon.scaleX
          background?.alpha = (255 * (1f - min(1f, t / BACKGROUND_FADE))).toInt()
        } else {
          splash.alpha = 1f - t
        }
      }
      doOnEnd {
        splashHandoff.placeholderHidden = false
        // the placeholder recomposes a frame later, so removing the splash now would leave a frame
        // with no coin. The icon covers the placeholder exactly, so frames with both look the same
        splash.postOnAnimation { splash.postOnAnimation { provider.remove() } }
      }
      start()
    }
  }
}