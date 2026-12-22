package io.github.kebasaa.littlewardrobes.ui.inventory.components

import android.annotation.SuppressLint
import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.theme.BrandBrown
import io.github.kebasaa.littlewardrobes.ui.theme.look

/**
 * The drawing of an item or a category (work_plan.md B10), in its own colours. It stands next to
 * the name, so TalkBack does not read it out.
 *
 * @param name of the drawable, e.g. `InventoryItem.illustrationKey`.
 */
@Composable
fun ItemIllustration(name: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val resources = LocalResources.current
    val id = remember(name, resources) { illustrationId(resources, name) }
    val outline = MaterialTheme.look.drawingOutline
    val painter = if (outline == BrandBrown) {
        painterResource(id)
    } else {
        val drawing = ImageVector.vectorResource(id)
        rememberVectorPainter(remember(drawing, outline) { drawing.withOutline(outline) })
    }
    Image(painter = painter, contentDescription = null, modifier = modifier.size(size))
}

/**
 * The same drawing with its brown outline in another colour: on a dark page the brown would be lost. The drawings
 * have nothing behind them, so that they fit every row.
 */
private fun ImageVector.withOutline(outline: Color): ImageVector {
    val copy = ImageVector.Builder(
        name = name,
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )
    copy.addAll(root, outline)
    return copy.build()
}

private fun ImageVector.Builder.addAll(group: VectorGroup, outline: Color) {
    group.forEach { node ->
        when (node) {
            is VectorGroup -> {
                addGroup(
                    name = node.name,
                    rotate = node.rotation,
                    pivotX = node.pivotX,
                    pivotY = node.pivotY,
                    scaleX = node.scaleX,
                    scaleY = node.scaleY,
                    translationX = node.translationX,
                    translationY = node.translationY,
                    clipPathData = node.clipPathData,
                )
                addAll(node, outline)
                clearGroup()
            }
            is VectorPath -> addPath(
                pathData = node.pathData,
                pathFillType = node.pathFillType,
                name = node.name,
                fill = node.fill,
                fillAlpha = node.fillAlpha,
                stroke = if ((node.stroke as? SolidColor)?.value == BrandBrown) SolidColor(outline) else node.stroke,
                strokeAlpha = node.strokeAlpha,
                strokeLineWidth = node.strokeLineWidth,
                strokeLineCap = node.strokeLineCap,
                strokeLineJoin = node.strokeLineJoin,
                strokeLineMiter = node.strokeLineMiter,
            )
        }
    }
}

/** The neutral drawing if there is none of this name, e.g. for an item from a newer version. */
@DrawableRes
@SuppressLint("DiscouragedApi") // The names are data; res/raw/keep.xml keeps the drawables.
internal fun illustrationId(resources: Resources, name: String): Int {
    // The package the resources are really in, without the debug build's suffix.
    val resourcePackage = resources.getResourcePackageName(R.string.app_name)
    val id = resources.getIdentifier(name, "drawable", resourcePackage)
    return if (id == 0) R.drawable.ill_custom else id
}
