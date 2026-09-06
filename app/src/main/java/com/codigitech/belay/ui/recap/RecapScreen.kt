package com.codigitech.belay.ui.recap

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayAvatar
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone
import com.codigitech.belay.ui.components.BrandPanel
import com.codigitech.belay.ui.components.EmptyState
import com.codigitech.belay.ui.components.Footnote
import com.codigitech.belay.ui.components.LoadingScreen
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.rememberAppearProgress
import com.codigitech.belay.ui.icons.BelayIcons
import kotlinx.coroutines.launch

@Composable
fun RecapRoute(modifier: Modifier = Modifier, viewModel: RecapViewModel = hiltViewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  RecapScreen(
    uiState = uiState,
    // asAndroidBitmap() is a view onto the already-captured layer, so this stays cheap and the
    // rasterisation itself happens inside the store, off the main thread.
    onSaveCard = { image -> viewModel.saveCard { image.asAndroidBitmap() } },
    onShareCard = { image -> viewModel.shareCard { image.asAndroidBitmap() } },
    onMessageShown = viewModel::onCardMessageShown,
    modifier = modifier,
  )
}

@Composable
fun RecapScreen(
  uiState: RecapUiState,
  modifier: Modifier = Modifier,
  onSaveCard: suspend (ImageBitmap) -> Unit = {},
  onShareCard: suspend (ImageBitmap) -> String? = { null },
  onMessageShown: () -> Unit = {},
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  // The card is drawn into this layer as well as to the screen, so "Save" and "Share" hand over
  // exactly the card the user is looking at rather than a second, re-laid-out copy of it.
  val cardLayer = rememberGraphicsLayer()

  Column(
    modifier =
      modifier.fillMaxWidth().background(colors.bg).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Spacer(Modifier.height(8.dp))

    Text(
      RecapCopy.TITLE,
      modifier = Modifier.semantics { heading() },
      style = type.displaySmall,
      color = colors.ink,
    )

    when {
      uiState.isLoading -> LoadingScreen(description = RecapCopy.LOADING)
      !uiState.hasRecap -> EmptyState(title = RecapCopy.EMPTY_TITLE, detail = RecapCopy.EMPTY_DETAIL)
      else -> {
        AnimatedEntrance {
          RecapCard(
            uiState,
            modifier =
              Modifier.drawWithContent {
                cardLayer.record { this@drawWithContent.drawContent() }
                drawLayer(cardLayer)
              },
          )
        }

        AnimatedEntrance(index = 1) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BelayButton(
              text = RecapCopy.SHARE_LABEL,
              onClick = {
                scope.launch {
                  val imageUri = onShareCard(cardLayer.toImageBitmap())?.let(Uri::parse)
                  val shareIntent =
                    Intent(Intent.ACTION_SEND).apply {
                      putExtra(Intent.EXTRA_TEXT, uiState.shareText)
                      if (imageUri == null) {
                        this.type = "text/plain"
                      } else {
                        // The card itself is the point of the recap (PRD §5.4) — the text is a
                        // caption for it, and the fallback when the image couldn't be written.
                        this.type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, imageUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      }
                    }
                  context.startActivity(Intent.createChooser(shareIntent, RecapCopy.SHARE_LABEL))
                }
              },
              modifier = Modifier.weight(1f),
              minHeight = 52.dp,
              leadingIcon = BelayIcons.Share,
            )
            BelayButton(
              text = RecapCopy.SAVE_LABEL,
              onClick = { scope.launch { onSaveCard(cardLayer.toImageBitmap()) } },
              modifier = Modifier.weight(1f),
              tone = BelayButtonTone.Secondary,
              minHeight = 52.dp,
              leadingIcon = BelayIcons.Download,
            )
          }
        }

        uiState.cardMessage?.let { message ->
          LaunchedEffect(message) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            onMessageShown()
          }
        }

        Footnote(RecapCopy.autoSendNote(uiState.witnessName))
      }
    }

    Spacer(Modifier.height(24.dp))
  }
}

@Composable
private fun RecapCard(uiState: RecapUiState, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Box(modifier = modifier) {
    BrandPanel(verticalArrangement = Arrangement.spacedBy(22.dp), contentPadding = PaddingValues(24.dp, 24.dp, 22.dp, 22.dp)) {
      Text(
        "${uiState.weekRangeLabel} · ${uiState.challengeTitle}",
        style = type.sectionLabel,
        color = colors.brandCardLabel,
      )

      // Drawn as a big figure plus a two-line gloss, spoken as one sentence.
      Row(
        modifier =
          Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription =
              RecapCopy.headlineDescription(uiState.checkInsTotal, uiState.checkInsPossible, uiState.perfectDays)
          },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(uiState.checkInsTotal.toString(), style = type.figureHuge, color = colors.accent)
        Text(
          RecapCopy.checkInsLine(uiState.checkInsTotal, uiState.checkInsPossible, uiState.perfectDays),
          modifier = Modifier.weight(1f).padding(bottom = 6.dp),
          style = type.bodyMedium,
          color = colors.brandCardMuted,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        uiState.habitRows.forEachIndexed { index, row -> HabitRecapRow(row, index) }
      }

      // A translucent inset rather than a filled chip: on the green card a `brandSoft` panel reads
      // as a white box punched through the artwork. The design's own value is rgba(255,255,255,.08).
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(colors.onBrandCard.copy(alpha = 0.10f), BelayShape.sm)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        BelayAvatar(
          name = uiState.witnessName,
          size = 30.dp,
          containerColor = colors.accent,
          contentColor = colors.onAccent,
        )
        Text(
          RecapCopy.witnessedByLine(uiState.witnessName),
          style = type.bodySmall,
          color = colors.onBrandCard,
        )
      }
    }
  }
}

/**
 * One habit's week, as seven cells.
 *
 * Seven coloured boxes carry the week's shape visually and nothing at all to a screen reader, so
 * the row is announced as one described item naming the days that were missed instead (PRD §7).
 *
 * A missed cell is a *dashed outline* rather than a differently-coloured fill, so the difference
 * survives without colour vision (WCAG 1.4.1) and the outline itself clears 3:1 against the panel
 * (1.4.11). The cells fill in with a stagger keyed to the row, which is the design's one bit of
 * delight on this screen.
 */
@Composable
private fun HabitRecapRow(row: RecapHabitRowUiState, rowIndex: Int, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val description = RecapCopy.habitGridDescription(row.name, row.score, row.cells)

  Column(
    modifier =
      modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = description
        isTraversalGroup = true
      },
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
      Text(row.name, modifier = Modifier.weight(1f), style = type.bodyMedium, color = colors.onBrandCard)
      Text(row.score, style = type.figureSmall, color = colors.brandCardLabel)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      row.cells.forEachIndexed { cellIndex, done ->
        val fill = rememberAppearProgress(index = rowIndex * 2 + cellIndex, durationMillis = BelayMotion.Standard)
        RecapCell(done = done, appear = fill, modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun RecapCell(done: Boolean, appear: Float, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  Box(
    modifier =
      modifier
        .height(26.dp)
        .graphicsLayer {
          alpha = appear
          scaleY = 0.6f + 0.4f * appear
        }
        .then(
          if (done) {
            Modifier.background(colors.accent, BelayShape.xs)
          } else {
            Modifier.drawBehind {
              drawOutline(
                outline = BelayShape.xs.createOutline(size, layoutDirection, this),
                color = colors.brandCardOutline,
                style =
                  Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                  ),
              )
            }
          }
        )
  )
}
