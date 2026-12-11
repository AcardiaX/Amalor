package me.acardia.amalor.ui.about

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import me.acardia.amalor.BuildConfig
import me.acardia.amalor.R
import me.acardia.amalor.ui.theme.LocalAmalorDarkTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AboutAppCard(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val darkTheme = LocalAmalorDarkTheme.current
    val assets = LocalContext.current.assets
    val brandFont = remember(assets) {
        FontFamily(Font("fonts/GoogleSansRounded-Bold.ttf", assets, weight = FontWeight.Bold))
    }

    var step by rememberSaveable { mutableIntStateOf(0) }
    val position = animateFloatAsState(
        targetValue = step.toFloat(),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "About card shape step",
    )
    val nextShapesLabel = stringResource(R.string.about_next_shapes)
    Card(
        onClick = { step++ },
        modifier = modifier.semantics { onClick(label = nextShapesLabel, action = null) },
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardHeight = (maxWidth * 0.52f).coerceIn(176.dp, 224.dp)
            val isStacked = maxWidth < 300.dp * LocalDensity.current.fontScale
            val typography = MaterialTheme.typography
            val titleStyle = if (maxWidth >= 600.dp) typography.displayLargeEmphasized else typography.displayMediumEmphasized
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = cardHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = if (isStacked) 24.dp else 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        modifier = Modifier.semantics { heading() },
                        style = titleStyle,
                        fontFamily = brandFont,
                        fontWeight = FontWeight.Bold,
                    )
                    if (isStacked) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VersionLabel(Modifier.weight(1f, fill = false))
                            Box(
                                modifier = Modifier.padding(start = 12.dp).size(56.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AboutIndicatorShape(
                                    initialShape = MaterialShapes.SoftBurst,
                                    position = position,
                                    targetStep = step,
                                    color = if (darkTheme) colors.tertiaryContainer else colors.primary,
                                    modifier = Modifier.matchParentSize(),
                                )
                                AboutIndicatorShape(
                                    initialShape = MaterialShapes.Cookie4Sided,
                                    position = position,
                                    targetStep = step,
                                    color = if (darkTheme) colors.onTertiaryContainer else colors.primaryContainer,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    } else {
                        VersionLabel()
                    }
                }
                if (!isStacked) AboutBrandArtwork(position, step, Modifier.weight(1f).height(cardHeight))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VersionLabel(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = "v${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = colors.onSecondaryContainer,
        modifier = modifier.background(colors.secondaryContainer, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutBrandArtwork(position: State<Float>, targetStep: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterEnd) {
        val artworkWidth = minOf(maxWidth, maxHeight * 1.35f)
        val markSize = minOf(artworkWidth, maxHeight) * 0.57f
        Box(
            modifier = Modifier.width(artworkWidth).fillMaxHeight().drawBehind {
                // Let the card's own outline crop the color field at the trailing edge.
                val oval = Size(size.width * 1.46f, size.height * 1.28f)
                val inset = size.width * 0.04f
                val left = if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset - oval.width
                drawOval(colors.primary, Offset(left, (size.height - oval.height) / 2f), oval)
            },
            contentAlignment = Alignment.Center,
        ) {
            AboutIndicatorShape(
                initialShape = MaterialShapes.Cookie4Sided,
                position = position,
                targetStep = targetStep,
                color = colors.primaryContainer,
                modifier = Modifier.offset(x = artworkWidth * 0.09f, y = 4.dp).size(markSize),
            )
            AboutIndicatorShape(
                initialShape = MaterialShapes.SoftBurst,
                position = position,
                targetStep = targetStep,
                color = colors.tertiaryContainer,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 20.dp)
                    .size(minOf(24.dp, artworkWidth * 0.15f)),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val indicatorPolygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons
private val indicatorMorphs = indicatorPolygons.mapIndexed { index, polygon ->
    Morph(polygon, indicatorPolygons[(index + 1) % indicatorPolygons.size])
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutIndicatorShape(
    initialShape: RoundedPolygon,
    position: State<Float>,
    targetStep: Int,
    color: Color,
    modifier: Modifier,
) {
    val startIndex = remember(initialShape) { indicatorPolygons.indexOf(initialShape) }
    Spacer(modifier.drawWithCache {
        val path = Path()
        val toPixels = Matrix().apply { scale(size.minDimension, size.minDimension) }
        onDrawBehind {
            val progress = position.value
            // Let the angle overshoot without letting the outline enter an unrequested next shape.
            val shapePosition = progress.coerceIn(0f, targetStep.toFloat())
            val shapeStep = shapePosition.toInt()
            indicatorMorphs[(startIndex + shapeStep) % indicatorMorphs.size].toPath(shapePosition - shapeStep, path)
            path.transform(toPixels)
            path.translate(center - path.getBounds().center)
            rotate((progress * 90f) % 360f, pivot = center) { drawPath(path, color) }
        }
    })
}
