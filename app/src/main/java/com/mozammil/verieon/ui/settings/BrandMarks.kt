package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale

/**
 * Brand marks for the Connected services cards (fix/spotify-normal-logos,
 * 1 Dec 2026).
 *
 * Drawn in code — own work, no trademarked logo files downloaded or
 * copied from anywhere. The shapes are the services' own marks, drawn
 * simply enough to read at card size: Spotify's green disc with its
 * three sound arcs, YouTube Music's red disc with its white play
 * triangle. The colours are the services' own brand colours, used
 * only for their marks (never as skin colours).
 *
 * Both marks draw in a 24-unit space scaled to the Canvas size, so
 * they stay sharp at any size the caller gives them.
 */

/** Spotify's brand green, used only for its own mark. */
private val SpotifyGreen = Color(0xFF1DB954)

/** YouTube Music's brand red, used only for its own mark. */
private val YoutubeMusicRed = Color(0xFFFF0000)

/**
 * Spotify's mark: green disc, three black arcs. The arcs are shallow
 * smiles that get longer and slightly thicker towards the bottom,
 * tilted the way the real mark tilts.
 */
@Composable
fun SpotifyLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 24f
        scale(u, u, pivot = Offset.Zero) {
            drawCircle(color = SpotifyGreen, radius = 12f, center = Offset(12f, 12f))
            val arcStroke = { width: Float ->
                Stroke(width = width, cap = StrokeCap.Round)
            }
            val arc1 = Path().apply {
                moveTo(6.2f, 7.6f)
                quadraticTo(12f, 10.8f, 17.8f, 8.4f)
            }
            val arc2 = Path().apply {
                moveTo(5.4f, 12f)
                quadraticTo(12f, 15.4f, 18.6f, 13f)
            }
            val arc3 = Path().apply {
                moveTo(4.8f, 16.4f)
                quadraticTo(12f, 20.2f, 19.2f, 17.6f)
            }
            drawPath(arc1, color = Color.Black, style = arcStroke(1.7f))
            drawPath(arc2, color = Color.Black, style = arcStroke(1.8f))
            drawPath(arc3, color = Color.Black, style = arcStroke(1.9f))
        }
    }
}

/**
 * YouTube Music's mark: red disc, white play triangle.
 */
@Composable
fun YoutubeMusicLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 24f
        scale(u, u, pivot = Offset.Zero) {
            drawCircle(color = YoutubeMusicRed, radius = 12f, center = Offset(12f, 12f))
            val triangle = Path().apply {
                moveTo(9.4f, 7.8f)
                lineTo(9.4f, 16.2f)
                lineTo(17f, 12f)
                close()
            }
            drawPath(triangle, color = Color.White)
        }
    }
}
