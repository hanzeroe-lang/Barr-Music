package com.music.bitchord.ui.components

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Provides real liquid-glass modifier for pill/chip surfaces when available (Android). */
val LocalGlassPillModifier = compositionLocalOf<((shape: CornerBasedShape, tint: Color?) -> Modifier)?> { null }
