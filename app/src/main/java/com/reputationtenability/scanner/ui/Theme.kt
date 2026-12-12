package com.reputationtenability.scanner.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The website's client portal palette (src/styles/portal.css and site.css): cream paper, white cards, ink text, text-safe gold.
/** Text-safe gold on a light background (--c-gold). */
val Gold = Color(0xFFB07F38)
/** Brighter gold for fills and the logo tone (--rt-gold-bright). */
val GoldBright = Color(0xFFC0924E)
/** Headline ink (--c-ink). Also the dark side of the primary button. */
val Ink = Color(0xFF141311)
/** Body text (--c-text). */
val InkText = Color(0xFF2A2824)
/** Page background (--rt-white). */
val Paper = Color(0xFFFFFDF9)
/** Header and sidebar background (#fbf8f2). */
val PaperDeep = Color(0xFFFBF8F2)
/** Tinted panels and the active menu row (--c-tint). */
val Tint = Color(0xFFF5EFE4)
/** Cards. */
val Card = Color(0xFFFFFFFF)
/** Hairlines and card borders (--c-line). */
val Line = Color(0xFFE6DFD2)
/** Field borders (#d8cfbf). */
val FieldLine = Color(0xFFD8CFBF)
/** Secondary text (--c-muted). */
val Muted = Color(0xFF6B655B)
val Good = Color(0xFF2F6B4F)
val Bad = Color(0xFFB42318)

/** The primary button's fill (--c-grad: ink → brown → gold). */
val InkGradient = Brush.linearGradient(listOf(Ink, Color(0xFF3A2F1C), Gold))

private val Scheme = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    secondary = Gold,
    onSecondary = Color.White,
    background = Paper,
    onBackground = InkText,
    surface = Card,
    onSurface = InkText,
    surfaceVariant = Tint,
    onSurfaceVariant = Muted,
    surfaceContainer = Card,
    surfaceContainerHigh = Card,
    surfaceContainerHighest = Tint,
    surfaceContainerLow = Paper,
    outline = FieldLine,
    outlineVariant = Line,
    error = Bad,
)

// Fields and cards round to 12dp like the portal's inputs; dialogs and sheets a little more.
private val RtShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** The portal's primary ("gold-button") colors: ink with white text. */
@Composable
fun rtPrimary(): ButtonColors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Color.White)

@Composable
fun RTTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Scheme, shapes = RtShapes, content = content)
