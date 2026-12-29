package com.oabdullo.launcher.core.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

data class LatLon(val lat: Double, val lon: Double)

/** What the map shows: a point at a zoom level, or the smallest view that fits some points. */
sealed interface MapCamera {
    data class Center(val at: LatLon, val zoom: Int) : MapCamera
    data class Fit(val points: List<LatLon>, val maxZoom: Int = 17) : MapCamera
}

/** Map looks. Both use the same OpenStreetMap tiles; DARK recolours them on the device. */
object MapStyle {
    const val DARK = "dark"
    const val LIGHT = "light"
}

const val MAP_ATTRIBUTION = "© OpenStreetMap contributors"

/** Tile set requested from the backend's /tiles proxy. */
private const val BASE_TILES = "osm"

/**
 * Night-map recolouring of the standard OSM style: invert, rotate hue 180°
 * (so water stays blue and parks green) and dim, the usual "dark mode"
 * filter for raster maps.
 */
private val DarkMapFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        // invert + hue-rotate(180deg), half desaturated, at ~82% brightness
        floatArrayOf(
            0.149f, -0.880f, -0.089f, 0f, 209f,
            -0.262f, -0.470f, -0.089f, 0f, 209f,
            -0.270f, -0.908f, 0.339f, 0f, 214f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

/** Tiles are 256 px; drawn at this size so road labels stay readable on car and phone screens. */
private const val TILE_DP = 200f
private const val MIN_ZOOM = 3

/**
 * A slippy map (Web Mercator tiles from [loader]) with an optional route
 * (travelled part dimmed), the car as a heading arrow, and a destination pin.
 */
@Composable
fun TileMap(
    loader: TileLoader,
    camera: MapCamera,
    modifier: Modifier = Modifier,
    style: String = MapStyle.DARK,
    route: List<LatLon> = emptyList(),
    progressIndex: Int = 0,
    car: LatLon? = null,
    carHeading: Float = 0f,
    destination: LatLon? = null,
    routeColor: Color = Color(0xFF3D8BFF),
    showAttribution: Boolean = true,
) {
    val tileSizePx = with(LocalDensity.current) { TILE_DP.dp.toPx() }
    val scale = tileSizePx / 256f
    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        if (w <= 0f || h <= 0f) return@BoxWithConstraints
        val (zoom, center) = remember(camera, w, h, scale) { resolve(camera, w, h, scale) }
        // Screen position of the scaled world's origin.
        val originX = center.x * scale - w / 2
        val originY = center.y * scale - h / 2
        val n = 1 shl zoom
        val keys = remember(zoom, originX.toInt() / 32, originY.toInt() / 32, w, h) {
            val x0 = floor(originX / tileSizePx).toInt()
            val x1 = floor((originX + w) / tileSizePx).toInt()
            val y0 = floor(originY / tileSizePx).toInt().coerceAtLeast(0)
            val y1 = floor((originY + h) / tileSizePx).toInt().coerceAtMost(n - 1)
            buildList { for (y in y0..y1) for (x in x0..x1) add(TileKey(zoom, x, y)) }
        }
        val images = remember { mutableStateMapOf<TileKey, ImageBitmap>() }
        LaunchedEffect(keys) {
            images.keys.retainAll(keys.toSet())
            keys.forEach { k ->
                if (k in images) return@forEach
                val hit = loader.cached(BASE_TILES, k)
                if (hit != null) images[k] = hit else launch { loader.load(BASE_TILES, k)?.let { images[k] = it } }
            }
        }

        val dark = style == MapStyle.DARK
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(if (dark) Color(0xFF1B1D21) else Color(0xFFEDEAE3))
            val tilePx = ceil(tileSizePx).toInt() + 1
            for (k in keys) {
                val img = images[k] ?: continue
                drawImage(
                    img,
                    dstOffset = IntOffset((k.x * tileSizePx - originX).roundToInt(), (k.y * tileSizePx - originY).roundToInt()),
                    dstSize = IntSize(tilePx, tilePx),
                    filterQuality = FilterQuality.Medium,
                    colorFilter = if (dark) DarkMapFilter else null,
                )
            }
            fun proj(p: LatLon): Offset {
                val wp = worldPx(p, zoom)
                return Offset((wp.x * scale - originX).toFloat(), (wp.y * scale - originY).toFloat())
            }
            drawRoute(route.map(::proj), progressIndex.coerceIn(0, (route.size - 1).coerceAtLeast(0)), routeColor, dark)
            destination?.let { drawPin(proj(it)) }
            car?.let { drawCar(proj(it), carHeading, routeColor) }
        }
        if (showAttribution) {
            Text(
                MAP_ATTRIBUTION,
                fontSize = 9.sp,
                color = if (dark) Color.White.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(if (dark) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.5f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

private data class WorldPoint(val x: Double, val y: Double)

/** Web Mercator position in 256-px tile pixels at [zoom]. */
private fun worldPx(p: LatLon, zoom: Int): WorldPoint {
    val size = 256.0 * (1 shl zoom)
    val lat = p.lat.coerceIn(-85.05, 85.05) * PI / 180
    return WorldPoint(
        (p.lon + 180) / 360 * size,
        (1 - ln(tan(lat) + 1 / kotlin.math.cos(lat)) / PI) / 2 * size,
    )
}

private fun resolve(camera: MapCamera, w: Float, h: Float, scale: Float): Pair<Int, WorldPoint> = when (camera) {
    is MapCamera.Center -> camera.zoom to worldPx(camera.at, camera.zoom)
    is MapCamera.Fit -> {
        val pts = camera.points.ifEmpty { listOf(LatLon(0.0, 0.0)) }
        val pad = 0.82 // leave a margin around the fitted points
        var zoom = camera.maxZoom
        while (zoom > MIN_ZOOM) {
            val wp = pts.map { worldPx(it, zoom) }
            val spanX = (wp.maxOf { it.x } - wp.minOf { it.x }) * scale
            val spanY = (wp.maxOf { it.y } - wp.minOf { it.y }) * scale
            if (spanX <= w * pad && spanY <= h * pad) break
            zoom--
        }
        val wp = pts.map { worldPx(it, zoom) }
        zoom to WorldPoint((wp.maxOf { it.x } + wp.minOf { it.x }) / 2, (wp.maxOf { it.y } + wp.minOf { it.y }) / 2)
    }
}

private fun DrawScope.drawRoute(pts: List<Offset>, split: Int, color: Color, dark: Boolean) {
    if (pts.size < 2) return
    fun path(from: Int, to: Int) = Path().apply {
        moveTo(pts[from].x, pts[from].y)
        for (i in from + 1..to) lineTo(pts[i].x, pts[i].y)
    }
    val casing = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val line = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (split > 0) drawPath(path(0, split), (if (dark) Color.White else Color.Gray).copy(alpha = 0.45f), style = line)
    if (split < pts.lastIndex) {
        val ahead = path(split, pts.lastIndex)
        drawPath(ahead, Color(0xFF0B3A8C), style = casing)
        drawPath(ahead, color, style = line)
    }
}

private fun DrawScope.drawPin(at: Offset) {
    drawCircle(Color.White, radius = 9.dp.toPx(), center = at)
    drawCircle(Color(0xFFE0533D), radius = 6.5.dp.toPx(), center = at)
}

/** Navigation-style arrow pointing along [heading] (degrees clockwise from north). */
private fun DrawScope.drawCar(at: Offset, heading: Float, color: Color) {
    val r = 13.dp.toPx()
    drawCircle(Color.Black.copy(alpha = 0.25f), radius = r + 3.dp.toPx(), center = at)
    drawCircle(Color.White, radius = r, center = at)
    rotate(heading, pivot = at) {
        val arrow = Path().apply {
            moveTo(at.x, at.y - r * 0.72f)
            lineTo(at.x + r * 0.55f, at.y + r * 0.55f)
            lineTo(at.x, at.y + r * 0.25f)
            lineTo(at.x - r * 0.55f, at.y + r * 0.55f)
            close()
        }
        drawPath(arrow, color)
    }
}
