package com.mozammil.verieon.ui.avatar

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.R

/**
 * Choosable profile avatars — Style B (3D), approved by the user
 * 30 Nov 2026 ("Ye kro" on the Style B sheet).
 *
 * Ten Pixar-style 3D faces cropped from the approved sheet
 * (avatar-designs/media-generation-avatar-style-b-full-set-10),
 * shipped as PNG drawables: 5 male (bottom row of the sheet),
 * 5 female (top row). The avatars are NAMELESS by his rule — no
 * preset names anywhere. The user's own name is a separate
 * preference ([com.mozammil.verieon.data.local.PreferencesStore.userName]),
 * asked for when an avatar is picked and editable in Settings.
 * [AvatarView] renders a spec anywhere (picker, nav icon, Settings
 * row); [Avatar.resolve] maps a stored id back to a spec, falling
 * back to [Avatar.DEFAULT] for unknown ids. Stored ids (m1..m5 /
 * f1..f5) are unchanged from the old cartoon set, so an existing
 * choice keeps working — only the art changed.
 */
enum class AvatarGender { MALE, FEMALE }

data class AvatarSpec(
    val id: String,
    val gender: AvatarGender,
    @DrawableRes val resId: Int,
)

object Avatar {
    val all: List<AvatarSpec> = listOf(
        // --- Male (bottom row of the approved sheet) ---
        AvatarSpec(id = "m1", gender = AvatarGender.MALE, resId = R.drawable.avatar_b_m1),
        AvatarSpec(id = "m2", gender = AvatarGender.MALE, resId = R.drawable.avatar_b_m2),
        AvatarSpec(id = "m3", gender = AvatarGender.MALE, resId = R.drawable.avatar_b_m3),
        AvatarSpec(id = "m4", gender = AvatarGender.MALE, resId = R.drawable.avatar_b_m4),
        AvatarSpec(id = "m5", gender = AvatarGender.MALE, resId = R.drawable.avatar_b_m5),
        // --- Female (top row of the approved sheet) ---
        AvatarSpec(id = "f1", gender = AvatarGender.FEMALE, resId = R.drawable.avatar_b_f1),
        AvatarSpec(id = "f2", gender = AvatarGender.FEMALE, resId = R.drawable.avatar_b_f2),
        AvatarSpec(id = "f3", gender = AvatarGender.FEMALE, resId = R.drawable.avatar_b_f3),
        AvatarSpec(id = "f4", gender = AvatarGender.FEMALE, resId = R.drawable.avatar_b_f4),
        AvatarSpec(id = "f5", gender = AvatarGender.FEMALE, resId = R.drawable.avatar_b_f5),
    )

    /** Default avatar — assigned when the first-run popup is dismissed without a pick. */
    val DEFAULT: AvatarSpec = all.first()

    /** Resolve a stored id; unknown or blank ids fall back to [DEFAULT], never null. */
    fun resolve(id: String?): AvatarSpec =
        all.firstOrNull { it.id == id } ?: DEFAULT
}

/**
 * Renders one avatar image, clipped to a circle. The PNGs carry
 * their own dark background + cyan ring, so no extra disc is drawn.
 */
@Composable
fun AvatarView(
    spec: AvatarSpec,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Image(
        painter = painterResource(spec.resId),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape),
    )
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
