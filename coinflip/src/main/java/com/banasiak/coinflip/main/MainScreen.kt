package com.banasiak.coinflip.main

import android.content.res.Configuration
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.banasiak.coinflip.R
import com.banasiak.coinflip.SplashHandoff
import com.banasiak.coinflip.common.Coin
import com.banasiak.coinflip.extensions.formatNumber
import com.banasiak.coinflip.ui.DurationAnimationDrawable
import com.banasiak.coinflip.ui.theme.AppTheme
import com.banasiak.coinflip.ui.theme.Dimen
import com.banasiak.coinflip.ui.theme.faceColor
import com.banasiak.coinflip.ui.theme.headsColor
import com.banasiak.coinflip.ui.theme.tailsColor
import com.banasiak.coinflip.util.AnimationHelper

/** The launch's splash screen, told where the placeholder coin is drawn; null where there is none. */
val LocalSplashHandoff = staticCompositionLocalOf<SplashHandoff?> { null }

@Composable
fun MainScreen(
  viewModel: MainViewModel,
  onNavigate: (Int) -> Unit = { },
  onShowRate: () -> Unit = { }
) {
  val state by viewModel.stateFlow.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current
  var flipToken by remember { mutableIntStateOf(0) }

  LaunchedEffect(viewModel, lifecycleOwner) {
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
      viewModel.effectFlow.collect { effect ->
        when (effect) {
          MainEffect.FlipCoin -> flipToken++
          MainEffect.ToAbout -> onNavigate(R.id.toAbout)
          MainEffect.ToDiagnostics -> onNavigate(R.id.toDiagnostics)
          MainEffect.ToSettings -> onNavigate(R.id.toSettings)
          MainEffect.ShowRateDialog -> onShowRate()
        }
      }
    }
  }

  MainView(state, viewModel::postAction, flipToken)
}

@Composable
fun MainView(
  state: MainState,
  postAction: (MainAction) -> Unit = { },
  flipToken: Int = 0
) {
  AppTheme(dynamicColor = state.dynamicColors) {
    val headsRim = MaterialTheme.colorScheme.headsColor.toArgb()
    val tailsRim = MaterialTheme.colorScheme.tailsColor.toArgb()
    LaunchedEffect(headsRim, tailsRim) { postAction(MainAction.SetRimColors(headsRim, tailsRim)) }

    BoxWithConstraints {
      val rail = maxWidth > maxHeight
      val tablet = minOf(maxWidth, maxHeight) >= TABLET_MIN_SIDE
      val detailsScale = if (tablet) TABLET_DETAILS_SCALE else 1f
      val navigationColor =
        if (tablet) {
          // background, not transparent: the rail sits outside the Scaffold, with only the window behind it
          MaterialTheme.colorScheme.background
        } else {
          NavigationBarDefaults.containerColor
        }
      Row(modifier = Modifier.fillMaxSize()) {
        if (rail) {
          MainNavigationRail(postAction, navigationColor)
        }
        Scaffold(
          modifier = Modifier.weight(1f),
          // the display cutout sits alongside the content in landscape, not above it; a rail has
          // already padded the start edge, so the content must not pad it again
          contentWindowInsets =
            if (rail) {
              WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
            } else {
              WindowInsets.safeDrawing
            },
          bottomBar = { if (!rail) MainNavigationBar(postAction, navigationColor) }
        ) { contentPadding ->
          BoxWithConstraints(
            modifier =
              Modifier
                .padding(contentPadding)
                .fillMaxSize()
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null
                ) { postAction(MainAction.TapCoin) }
          ) {
            // the coin is emitted from two different call sites below; movableContent keeps the same
            // ImageView (and any in-flight animation) alive when the device rotates between them
            val coin =
              remember {
                movableContentOf<MainState, Int, Modifier, Dp> { coinState, token, modifier, coinPadding ->
                  CoinImage(coinState, token, modifier, coinPadding)
                }
              }

            val landscape = maxWidth > maxHeight
            val coinPadding = if (landscape) Dimen.large else Dimen.xlarge
            val maxCoinBox = Dimen.maxCoin + coinPadding * 2

            if (landscape) {
              // sized off the (much scarcer) height, capped at half the width so the text column still
              // gets its share of a square-ish window
              val coinSize = maxHeight.coerceAtMost(maxWidth / 2).coerceAtMost(maxCoinBox)
              // the coin keeps its half of the window and the text column takes the other
              Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Box(
                  modifier = Modifier.weight(1f),
                  contentAlignment = Alignment.Center
                ) {
                  coin(state, flipToken, Modifier.size(coinSize), coinPadding)
                }
                Column(
                  modifier = Modifier.weight(1f),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center
                ) {
                  CoinDetails(state, postAction, landscape = true, detailsScale, besideCoin = 0.dp)
                }
              }
            } else {
              val fullCoin = maxWidth.coerceAtMost(maxCoinBox)
              Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (maxWidth > maxCoinBox) Arrangement.Center else Arrangement.Top
              ) {
                coin(
                  state,
                  flipToken,
                  Modifier
                    // weighted, so it is measured after the details and gets only the height they
                    // leave; unweighted, it is measured first and squeezes them out of a window
                    // close to square
                    .weight(1f, fill = false)
                    // the cap has to come before aspectRatio, which measures everything after it at
                    // exactly the size it picked
                    .widthIn(max = maxCoinBox)
                    .aspectRatio(1f, matchHeightConstraintsFirst = true),
                  coinPadding
                )
                CoinDetails(state, postAction, landscape = false, detailsScale, besideCoin = fullCoin)
              }
            }
          }
        }
      }
    }
  }
}

/**
 * The result, instructions and stats, drawn [scale] times larger when they fit at that size and at
 * their phone size otherwise. Fitting means the width a phone gives them times [scale], and the
 * height of the larger block plus [besideCoin], the height the coin needs above it at full size.
 * The height is measured with the counts at [PROBE_COUNT], so the choice holds as they grow.
 */
@Composable
private fun CoinDetails(
  state: MainState,
  postAction: (MainAction) -> Unit,
  landscape: Boolean,
  scale: Float,
  besideCoin: Dp
) {
  SubcomposeLayout { constraints ->
    val loose = constraints.copy(minHeight = 0)
    val fits =
      scale > 1f &&
        constraints.maxWidth >= (PHONE_DETAILS_WIDTH * scale).roundToPx() &&
        subcompose(FIT_PROBE) {
          DetailsBlock(state.copy(headsCount = PROBE_COUNT, tailsCount = PROBE_COUNT), postAction, landscape, scale)
        }.single().measure(loose).let { probe ->
          !constraints.hasBoundedHeight || probe.height + besideCoin.roundToPx() <= constraints.maxHeight
        }
    val size = if (fits) scale else 1f
    val placeable = subcompose(size) { DetailsBlock(state, postAction, landscape, size) }.single().measure(loose)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
  }
}

@Composable
private fun DetailsBlock(state: MainState, postAction: (MainAction) -> Unit, landscape: Boolean, scale: Float) {
  val density = LocalDensity.current
  // fontScale carried over, so the user's own font size still applies on top of the scale
  CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      ResultText(state, landscape)
      InstructionsText(state, landscape)
      if (state.statsVisible) {
        StatsRow(state, landscape)
      }
      if (state.streakVisible || state.resetVisible) {
        StreakOrReset(state, postAction, landscape)
      }
    }
  }
}

private const val PLACEHOLDER_DESCRIPTION = "?"

private const val SLOT_FADE_MS = 300

private const val TABLET_DETAILS_SCALE = 1.5f

// the narrowest the details run at their phone size, on a 360dp-wide phone in portrait. Scaled, they
// need this times the scale to wrap no more than they do there.
private val PHONE_DETAILS_WIDTH = 360.dp

// the count the larger block is fitted against. A wrapping stats row grows taller with a wider count,
// so real counts up to this can't outgrow the fit and drop the text back mid-session.
private const val PROBE_COUNT = 9_999_999L

private const val FIT_PROBE = "fitProbe"

// a multiplication sign and a numeral, so the run needs no translating; the words are left to the
// content description, which keeps a plural rule per locale out of the most visible text in the app
private const val STREAK_PREFIX = "×"

// big enough to read across a table, small enough that 'HEADS ×12' still fits a portrait phone
private const val STREAK_SIZE_RATIO = 0.55f

// scaling to exactly the available width can still spill by a pixel, because glyph advances are not
// perfectly linear in font size; this keeps a sliver in hand
private const val FIT_MARGIN = 0.98f

// applied to both halves of the result line: it reserves the line's height before the first flip,
// and keeping it a constant multiple of each font size is what lets the two center against each other
private const val RESULT_LINE_HEIGHT_RATIO = 1.25f

@Composable
private fun CoinImage(state: MainState, flipToken: Int, modifier: Modifier, coinPadding: Dp) {
  val imageViewRef = remember { mutableStateOf<ImageView?>(null) }
  // the last flip started on a view; a view built for a flip that hasn't started yet is replacing
  // the placeholder
  var startedToken by remember { mutableIntStateOf(0) }

  Box(
    modifier = modifier,
    contentAlignment = Alignment.Center
  ) {
    when (state.coinImageType) {
      CoinImageType.PLACEHOLDER -> {
        val handoff = LocalSplashHandoff.current
        Image(
          painter = painterResource(R.drawable.coin_placeholder),
          contentDescription = PLACEHOLDER_DESCRIPTION,
          modifier =
            Modifier
              .fillMaxSize()
              // the same inset the coin gets, so the two are drawn at one size
              .padding(coinPadding)
              .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                handoff?.coin = SplashHandoff.Coin(bounds.center.x, bounds.center.y, bounds.minDimension)
              }.graphicsLayer { alpha = if (handoff?.placeholderHidden == true) 0f else 1f }
        )
      }
      else -> {
        AndroidView(
          modifier =
            Modifier
              .fillMaxSize()
              .padding(coinPadding),
          factory = { context ->
            ImageView(context).apply {
              // not CENTER_INSIDE: the flip runs as the view's background, which always fills the
              // view, so a landed face held to its intrinsic size shrinks wherever the view is larger
              scaleType = ImageView.ScaleType.FIT_CENTER
              contentDescription = context.getString(R.string.coin_animation)
              // a view built here is never mid-flip -- the running animation belonged to the view
              // that has gone -- so seed it with the landed face. CoinImageType.ANIMATION is a
              // no-op in update below, which would otherwise leave a view recreated by navigation
              // blank until the next state change. The exception is a flip about to start, from
              // the placeholder, where the landed face would show the result a frame early
              val starting = state.coinImageType == CoinImageType.ANIMATION && flipToken != startedToken
              setImageDrawable(if (starting) state.animation?.getFrame(0) else state.animation?.getLastFrame())
            }.also { imageViewRef.value = it }
          },
          update = { imageView ->
            when (state.coinImageType) {
              CoinImageType.IMAGE -> {
                imageView.setImageDrawable(state.animation?.getLastFrame())
                imageView.background = null
              }
              // CoinImageType.ANIMATION is driven imperatively by the flipToken LaunchedEffect below
              else -> { }
            }
          }
        )
      }
    }
  }

  // (re)start the frame animation only when a flip actually occurs, so unrelated
  // recompositions (e.g. the result text appearing) never restart it mid-flip
  LaunchedEffect(flipToken) {
    if (flipToken == 0) return@LaunchedEffect
    val imageView = imageViewRef.value ?: return@LaunchedEffect
    val animation = state.animation
    if (state.coinImageType == CoinImageType.ANIMATION && animation is DurationAnimationDrawable) {
      imageView.setImageDrawable(null)
      imageView.background = animation
      animation.stop()
      animation.start()
      startedToken = flipToken
    }
  }
}

@Composable
private fun ResultText(state: MainState, landscape: Boolean) {
  val resultColor = state.result.value.faceColor()
  val baseFontSize = if (landscape) 56.sp else 72.sp
  val label = state.result.customLabel ?: stringResource(state.result.value.string)
  val streakVisible = state.drawsRun(state.streakCount)
  val streakText = "$STREAK_PREFIX${state.streakCount}"
  val streakDescription = stringResource(R.string.streak_content_description, state.streakCount)

  BoxWithConstraints(
    // scaling fills whatever width it is given, so a long label would otherwise run to both edges;
    // the inset is what keeps it off them
    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimen.medium)
  ) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // a custom label long enough to wrap reads worse than a smaller one that fits, and once it wraps
    // there is nowhere for the run to sit beside it. Both halves shrink by one factor so the pair fits
    // on a single line -- one factor, so the run keeps its proportion to the label and stays centered.
    // The label is measured whether or not it is currently drawn, so the line does not change height
    // as a flip is revealed.
    val scale =
      run {
        val bold = FontWeight.Bold
        val labelWidth = measurer.measure(label, TextStyle(fontSize = baseFontSize, fontWeight = bold)).size.width
        val runWidth =
          if (streakVisible) {
            measurer.measure(streakText, TextStyle(fontSize = baseFontSize * STREAK_SIZE_RATIO, fontWeight = bold)).size.width
          } else {
            0
          }
        val gap = if (streakVisible) with(density) { Dimen.small.toPx() } else 0f
        val needed = labelWidth + runWidth + gap
        val available = with(density) { maxWidth.toPx() } * FIT_MARGIN
        if (needed > available && needed > 0f) available / needed else 1f
      }

    val fontSize = baseFontSize * scale
    val streakFontSize = fontSize * STREAK_SIZE_RATIO
    // the line keeps the height it would occupy unscaled, so shrinking a long label to fit does not
    // pull the instructions and stats up with it. The two halves still center against each other
    // inside it, because each keeps its line box proportional to its own font size.
    val unscaledHeight = with(density) { (baseFontSize * RESULT_LINE_HEIGHT_RATIO).toDp() }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = unscaledHeight)
          // alpha, not visibility, to preserve layout space
          .alpha(if (state.resultVisible || streakVisible) 1f else 0f)
          .then(
            if (streakVisible) {
              // '×7' reads as "times seven"; say what it means, and only when there is a run to say it about
              Modifier.semantics {
                contentDescription = if (state.resultVisible) "$label, $streakDescription" else streakDescription
              }
            } else {
              Modifier
            }
          ),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        modifier = Modifier.weight(1f, fill = false),
        text = if (state.resultVisible) label else "",
        color = resultColor,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        // a hidden result resolves to an empty string, which measures shorter than a word does; pinning
        // the line height keeps everything below from shifting when the first result lands
        lineHeight = fontSize * RESULT_LINE_HEIGHT_RATIO,
        textAlign = TextAlign.Center
      )
      if (streakVisible) {
        Text(
          // the gap belongs to the pair, so it goes away when the run is the only thing on the line
          modifier = if (state.resultVisible) Modifier.padding(start = Dimen.small) else Modifier,
          text = streakText,
          color = resultColor,
          fontWeight = FontWeight.Bold,
          fontSize = streakFontSize,
          lineHeight = streakFontSize * RESULT_LINE_HEIGHT_RATIO
        )
      }
    }
  }
}

@Composable
private fun InstructionsText(state: MainState, landscape: Boolean) {
  Text(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(top = if (landscape) Dimen.small else Dimen.medium),
    text = stringResource(state.instructionsText),
    style = MaterialTheme.typography.titleMedium,
    textAlign = TextAlign.Center
  )
}

// Current Streak and Quick Stats Reset share one slot under the counts: the run standing when the app
// opens, which the first flip fades out, and the button fading in where it was. Both are always laid
// out, so the slot is as tall as the taller of the two and nothing below it moves
@Composable
private fun StreakOrReset(state: MainState, postAction: (MainAction) -> Unit, landscape: Boolean) {
  val streakShown = state.drawsRun(state.standingStreak)
  val resetShown = state.resetVisible && !streakShown
  val streakAlpha by animateFloatAsState(if (streakShown) 1f else 0f, tween(SLOT_FADE_MS), label = "streak")
  val resetAlpha by animateFloatAsState(if (resetShown) 1f else 0f, tween(SLOT_FADE_MS), label = "reset")
  Box(
    modifier =
      Modifier.padding(
        top = if (landscape) Dimen.medium else Dimen.medium + Dimen.small,
        bottom = if (landscape) Dimen.small else Dimen.medium
      ),
    contentAlignment = Alignment.Center
  ) {
    if (state.streakVisible) {
      CurrentStreak(state, streakShown, Modifier.graphicsLayer { alpha = streakAlpha })
    }
    if (state.resetVisible) {
      Button(
        modifier =
          Modifier
            .graphicsLayer { alpha = resetAlpha }
            .then(if (resetShown) Modifier else Modifier.clearAndSetSemantics { }),
        enabled = resetShown,
        onClick = { postAction(MainAction.ResetStats) }
      ) {
        Text(stringResource(R.string.reset_stats))
      }
    }
  }
}

@Composable
private fun CurrentStreak(state: MainState, shown: Boolean, modifier: Modifier) {
  // the first flip zeroes the run the moment it starts, so the section draws the last run it showed
  // while it fades, rather than '×0'. A plain holder, not snapshot state, since it is written during
  // composition
  val shownRun = remember { arrayOf(state.stats.streakValue to state.standingStreak) }
  if (shown) shownRun[0] = state.stats.streakValue to state.standingStreak
  val (face, count) = shownRun[0]
  val faceLabel =
    when (face) {
      Coin.Value.HEADS -> state.labels.first ?: stringResource(R.string.heads)
      Coin.Value.TAILS -> state.labels.second ?: stringResource(R.string.tails)
      Coin.Value.UNKNOWN -> ""
    }
  val faceColor = face.faceColor()
  val title = stringResource(R.string.current_streak)
  val description = stringResource(R.string.streak_content_description, count)
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = Dimen.medium)
        .clearAndSetSemantics { if (shown) contentDescription = "$title: $faceLabel, $description" },
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = "$faceLabel $STREAK_PREFIX$count",
      style = MaterialTheme.typography.titleLarge,
      color = faceColor,
      // one line however long the custom label is, so the slot keeps its height
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun StatsRow(state: MainState, landscape: Boolean) {
  val headsLabel = state.labels.first ?: stringResource(R.string.heads)
  val tailsLabel = state.labels.second ?: stringResource(R.string.tails)
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(top = if (landscape) Dimen.medium else Dimen.large)
  ) {
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.End
    ) {
      Text(
        text = headsLabel,
        modifier = Modifier.padding(end = Dimen.medium),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.headsColor
      )
      Text(
        text = state.headsCount.formatNumber(),
        modifier = Modifier.padding(end = Dimen.medium),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.headsColor
      )
    }
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.Start
    ) {
      Text(
        text = tailsLabel,
        modifier = Modifier.padding(start = Dimen.medium, end = Dimen.medium),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.tailsColor
      )
      Text(
        text = state.tailsCount.formatNumber(),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.tailsColor
      )
    }
  }
}

// the smallest-width rule, sw600dp, not a width class: a tablet's window reaches it on its shorter
// side in either orientation, and a phone's never does
private val TABLET_MIN_SIDE = 600.dp

// the actions the bar and the rail both offer; none is a destination the main screen can be on, so
// neither ever shows one selected
private enum class MainNavigationItem(
  @DrawableRes val icon: Int,
  @StringRes val label: Int,
  val action: MainAction
) {
  DIAGNOSTICS(R.drawable.diagnostics, R.string.diagnostics_menu_title, MainAction.TapDiagnostics),
  SETTINGS(R.drawable.settings, R.string.settings_menu_title, MainAction.TapSettings),
  ABOUT(R.drawable.about, R.string.about_menu_title, MainAction.TapAbout)
}

@Composable
private fun MainNavigationIcon(item: MainNavigationItem) {
  Icon(
    painter = painterResource(item.icon),
    contentDescription = stringResource(item.label)
  )
}

@Composable
private fun MainNavigationBar(postAction: (MainAction) -> Unit, containerColor: Color) {
  NavigationBar(containerColor = containerColor) {
    for (item in MainNavigationItem.entries) {
      NavigationBarItem(
        selected = false,
        onClick = { postAction(item.action) },
        icon = { MainNavigationIcon(item) },
        label = { Text(stringResource(item.label)) }
      )
    }
  }
}

@Composable
private fun MainNavigationRail(postAction: (MainAction) -> Unit, containerColor: Color) {
  NavigationRail(
    containerColor = containerColor,
    // the default keeps clear of the system bars but not of the display cutout, which a landscape
    // window can have on this edge
    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
  ) {
    Spacer(Modifier.weight(1f))
    for (item in MainNavigationItem.entries) {
      NavigationRailItem(
        selected = false,
        onClick = { postAction(item.action) },
        icon = { MainNavigationIcon(item) },
        label = { Text(stringResource(item.label)) }
      )
    }
    Spacer(Modifier.weight(1f))
  }
}

private fun previewState() =
  MainState(
    coinImageType = CoinImageType.PLACEHOLDER,
    result = Coin.Result(Coin.Value.HEADS, AnimationHelper.Permutation.HEADS_HEADS),
    resultVisible = true,
    statsVisible = true,
    streakVisible = true,
    headsCount = 51,
    tailsCount = 49,
    streakCount = 7
  )

@PreviewLightDark
@Composable
fun MainViewPreview() {
  MainView(previewState())
}

@Preview(name = "landscape", widthDp = 892, heightDp = 411)
@Preview(name = "landscape dark", widthDp = 892, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun MainViewLandscapePreview() {
  MainView(previewState())
}

@Preview(name = "tablet", widthDp = 800, heightDp = 1280)
@Composable
fun MainViewTabletPreview() {
  MainView(previewState())
}