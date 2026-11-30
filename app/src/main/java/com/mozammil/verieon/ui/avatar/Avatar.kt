package com.mozammil.verieon.ui.avatar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Choosable profile avatars (organisation pass, 30 Nov 2026).
 *
 * Ten Compose-drawn vector avatars — 5 male, 5 female — rendered with
 * Canvas shapes only: no binary image assets, no generated images, so
 * the set is deterministic and CI-safe. Each avatar is one [AvatarSpec]:
 * a skin tone, a hair style + colour, an accent colour, and optional
 * beard / earrings. [AvatarView] renders a spec anywhere (picker, nav
 * icon, Settings row); [Avatar.resolve] maps a stored id back to a
 * spec, falling back to [Avatar.DEFAULT] for unknown ids.
 */
enum class AvatarGender { MALE, FEMALE }

enum class HairStyle {
    SHORT, SPIKY, CURLY, BUZZ, SIDE_PART,
    LONG, BUN, PONYTAIL, BOB, WAVY,
}

data class AvatarSpec(
    val id: String,
    val name: String,
    val gender: AvatarGender,
    val skinTone: Color,
    val hairStyle: HairStyle,
    val hairColor: Color,
    val accent: Color,
    val beard: Boolean = false,
    val earrings: Boolean = false,
)

object Avatar {
    // Skin tones (distinct per avatar) and hair colours.
    private val SKIN_DEEP = Color(0xFF8D5524)
    private val SKIN_DARK = Color(0xFF6F4E37)
    private val SKIN_MEDIUM = Color(0xFFC68642)
    private val SKIN_TAN = Color(0xFFB97A56)
    private val SKIN_LIGHT = Color(0xFFE8B98A)
    private val SKIN_FAIR = Color(0xFFD2A679)
    private val HAIR_BLACK = Color(0xFF1B1B1F)
    private val HAIR_BROWN = Color(0xFF4E342E)
    private val HAIR_AUBURN = Color(0xFF7B3F00)
    private val HAIR_BLONDE = Color(0xFFD9B36A)
    private val HAIR_GREY = Color(0xFF2E2E33)

    val all: List<AvatarSpec> = listOf(
        // --- Male ---
        AvatarSpec(
            id = "m1", name = "Arjun", gender = AvatarGender.MALE,
            skinTone = SKIN_MEDIUM, hairStyle = HairStyle.SHORT,
            hairColor = HAIR_BLACK, accent = Color(0xFFD4AF37),
        ),
        AvatarSpec(
            id = "m2", name = "Kabir", gender = AvatarGender.MALE,
            skinTone = SKIN_DEEP, hairStyle = HairStyle.CURLY,
            hairColor = HAIR_BLACK, accent = Color(0xFF2DD4BF),
            beard = true,
        ),
        AvatarSpec(
            id = "m3", name = "Dev", gender = AvatarGender.MALE,
            skinTone = SKIN_LIGHT, hairStyle = HairStyle.SPIKY,
            hairColor = HAIR_BROWN, accent = Color(0xFF64B5F6),
        ),
        AvatarSpec(
            id = "m4", name = "Neil", gender = AvatarGender.MALE,
            skinTone = SKIN_FAIR, hairStyle = HairStyle.SIDE_PART,
            hairColor = HAIR_AUBURN, accent = Color(0xFF4ADE80),
        ),
        AvatarSpec(
            id = "m5", name = "Aarav", gender = AvatarGender.MALE,
            skinTone = SKIN_DARK, hairStyle = HairStyle.BUZZ,
            hairColor = HAIR_GREY, accent = Color(0xFF7C4DFF),
        ),
        // --- Female ---
        AvatarSpec(
            id = "f1", name = "Meera", gender = AvatarGender.FEMALE,
            skinTone = SKIN_LIGHT, hairStyle = HairStyle.LONG,
            hairColor = HAIR_BLACK, accent = Color(0xFFF472B6),
            earrings = true,
        ),
        AvatarSpec(
            id = "f2", name = "Anaya", gender = AvatarGender.FEMALE,
            skinTone = SKIN_MEDIUM, hairStyle = HairStyle.BUN,
            hairColor = HAIR_BROWN, accent = Color(0xFFD4AF37),
            earrings = true,
        ),
        AvatarSpec(
            id = "f3", name = "Zara", gender = AvatarGender.FEMALE,
            skinTone = SKIN_DEEP, hairStyle = HairStyle.PONYTAIL,
            hairColor = HAIR_BLACK, accent = Color(0xFF00E5FF),
            earrings = true,
        ),
        AvatarSpec(
            id = "f4", name = "Nia", gender = AvatarGender.FEMALE,
            skinTone = SKIN_FAIR, hairStyle = HairStyle.BOB,
            hairColor = HAIR_AUBURN, accent = Color(0xFF7C4DFF),
        ),
        AvatarSpec(
            id = "f5", name = "Priya", gender = AvatarGender.FEMALE,
            skinTone = SKIN_TAN, hairStyle = HairStyle.WAVY,
            hairColor = HAIR_BLONDE, accent = Color(0xFFFF8F00),
            earrings = true,
        ),
    )

    /** Default avatar — assigned when the first-run popup is dismissed without a pick. */
    val DEFAULT: AvatarSpec = all.first()

    /** Resolve a stored id; unknown or blank ids fall back to [DEFAULT], never null. */
    fun resolve(id: String?): AvatarSpec =
        all.firstOrNull { it.id == id } ?: DEFAULT
}

/**
 * Renders one avatar: accent-tinted disc background, shoulders, face,
 * hair per [AvatarSpec.hairStyle], eyes + smile, and beard / earrings
 * when the spec has them. Pure Canvas — no assets.
 */
@Composable
fun AvatarView(
    spec: AvatarSpec,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        drawAvatar(spec, size.toPx())
    }
}

/** Resolve-then-render, for stored ids. */
@Composable
fun AvatarViewById(
    id: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    AvatarView(spec = Avatar.resolve(id), modifier = modifier, size = size)
}

private fun DrawScope.drawAvatar(spec: AvatarSpec, s: Float) {
    val cx = s / 2f
    val faceCy = s * 0.44f
    val faceR = s * 0.30f
    val dark = Color(0xFF1F1B16)

    // Background disc + hairline ring in the avatar's accent.
    drawCircle(color = spec.accent.copy(alpha = 0.22f), radius = s * 0.5f, center = Offset(cx, cx))
    drawCircle(
        color = spec.accent.copy(alpha = 0.6f),
        radius = s * 0.485f,
        center = Offset(cx, cx),
        style = Stroke(width = s * 0.025f),
    )

    // Long hair sits BEHIND the face; short styles are drawn on top.
    when (spec.hairStyle) {
        HairStyle.LONG -> {
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.36f,
                center = Offset(cx, s * 0.46f),
            )
        }
        HairStyle.BUN -> {
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.33f,
                center = Offset(cx, s * 0.44f),
            )
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.10f,
                center = Offset(cx, s * 0.10f),
            )
        }
        HairStyle.PONYTAIL -> {
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.33f,
                center = Offset(cx, s * 0.44f),
            )
            // Tail falling to the side.
            drawLine(
                color = spec.hairColor,
                start = Offset(cx + s * 0.30f, s * 0.34f),
                end = Offset(cx + s * 0.36f, s * 0.66f),
                strokeWidth = s * 0.10f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.08f,
                center = Offset(cx + s * 0.30f, s * 0.32f),
            )
        }
        HairStyle.BOB -> {
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.35f,
                center = Offset(cx, s * 0.44f),
            )
        }
        HairStyle.WAVY -> {
            drawCircle(
                color = spec.hairColor,
                radius = s * 0.35f,
                center = Offset(cx, s * 0.46f),
            )
        }
        else -> Unit
    }

    // Shoulders (accent clothing) — clipped by the disc visually.
    drawOval(
        color = spec.accent,
        topLeft = Offset(cx - s * 0.36f, s * 0.72f),
        size = androidx.compose.ui.geometry.Size(s * 0.72f, s * 0.45f),
    )

    // Face.
    drawCircle(color = spec.skinTone, radius = faceR, center = Offset(cx, faceCy))

    // Hair cap over the top of the face (all styles).
    when (spec.hairStyle) {
        HairStyle.SHORT, HairStyle.LONG, HairStyle.BUN,
        HairStyle.PONYTAIL, HairStyle.BOB, HairStyle.WAVY -> {
            drawArc(
                color = spec.hairColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - faceR * 1.02f, faceCy - faceR * 1.02f),
                size = androidx.compose.ui.geometry.Size(faceR * 2.04f, faceR * 2.04f),
            )
        }
        HairStyle.SPIKY -> {
            // Five spikes along the top of the face.
            val path = Path()
            val baseY = faceCy - faceR * 0.55f
            path.moveTo(cx - faceR, faceCy - faceR * 0.10f)
            var x = cx - faceR
            var up = true
            while (x < cx + faceR) {
                val nextX = (x + faceR * 0.4f).coerceAtMost(cx + faceR)
                path.lineTo(nextX, if (up) baseY - faceR * 0.35f else baseY)
                x = nextX
                up = !up
            }
            path.lineTo(cx + faceR, faceCy - faceR * 0.10f)
            path.close()
            drawPath(path = path, color = spec.hairColor)
        }
        HairStyle.CURLY -> {
            // A row of curls across the hairline.
            var i = 0
            while (i < 5) {
                val fx = cx - faceR * 0.8f + i * faceR * 0.4f
                drawCircle(
                    color = spec.hairColor,
                    radius = faceR * 0.26f,
                    center = Offset(fx, faceCy - faceR * 0.72f),
                )
                i++
            }
            drawArc(
                color = spec.hairColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - faceR, faceCy - faceR),
                size = androidx.compose.ui.geometry.Size(faceR * 2f, faceR * 1.2f),
            )
        }
        HairStyle.BUZZ -> {
            // Buzz cut: a thin hairline stroke hugging the face.
            drawArc(
                color = spec.hairColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - faceR, faceCy - faceR),
                size = androidx.compose.ui.geometry.Size(faceR * 2f, faceR * 2f),
                style = Stroke(width = s * 0.05f),
            )
        }
        HairStyle.SIDE_PART -> {
            drawArc(
                color = spec.hairColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - faceR * 1.02f, faceCy - faceR * 1.02f),
                size = androidx.compose.ui.geometry.Size(faceR * 2.04f, faceR * 2.04f),
            )
            // Swept fringe falling to one side.
            drawOval(
                color = spec.hairColor,
                topLeft = Offset(cx + s * 0.02f, faceCy - faceR * 0.95f),
                size = androidx.compose.ui.geometry.Size(s * 0.20f, s * 0.16f),
            )
        }
    }

    // Bob curtains framing the face (drawn after the face).
    if (spec.hairStyle == HairStyle.BOB) {
        drawRoundRect(
            color = spec.hairColor,
            topLeft = Offset(cx - faceR * 1.18f, faceCy - faceR * 0.55f),
            size = androidx.compose.ui.geometry.Size(s * 0.10f, s * 0.38f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.05f),
        )
        drawRoundRect(
            color = spec.hairColor,
            topLeft = Offset(cx + faceR * 1.18f - s * 0.10f, faceCy - faceR * 0.55f),
            size = androidx.compose.ui.geometry.Size(s * 0.10f, s * 0.38f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.05f),
        )
    }
    // Wavy fringe: three small waves on the hairline.
    if (spec.hairStyle == HairStyle.WAVY) {
        var i = 0
        while (i < 3) {
            val fx = cx - faceR * 0.55f + i * faceR * 0.55f
            drawCircle(
                color = spec.hairColor,
                radius = faceR * 0.20f,
                center = Offset(fx, faceCy - faceR * 0.78f),
            )
            i++
        }
    }

    // Beard: a chin band under the face.
    if (spec.beard) {
        drawArc(
            color = spec.hairColor,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - faceR, faceCy - faceR),
            size = androidx.compose.ui.geometry.Size(faceR * 2f, faceR * 2f),
            style = Stroke(width = s * 0.07f),
        )
    }

    // Eyes + smile.
    drawCircle(color = dark, radius = s * 0.028f, center = Offset(cx - s * 0.11f, faceCy + s * 0.01f))
    drawCircle(color = dark, radius = s * 0.028f, center = Offset(cx + s * 0.11f, faceCy + s * 0.01f))
    drawArc(
        color = dark,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(cx - s * 0.10f, faceCy + s * 0.04f),
        size = androidx.compose.ui.geometry.Size(s * 0.20f, s * 0.14f),
        style = Stroke(width = s * 0.025f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
    )

    // Earrings.
    if (spec.earrings) {
        drawCircle(
            color = spec.accent,
            radius = s * 0.032f,
            center = Offset(cx - faceR * 1.02f, faceCy + s * 0.10f),
        )
        drawCircle(
            color = spec.accent,
            radius = s * 0.032f,
            center = Offset(cx + faceR * 1.02f, faceCy + s * 0.10f),
        )
    }
}
