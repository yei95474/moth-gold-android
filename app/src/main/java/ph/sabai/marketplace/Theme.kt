package ph.sabai.marketplace

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/**
 * Mirrors moth-gold-specs/Design/UI/UX/tokens.css, the single token source.
 * Update both files together; composables read these values instead of literals.
 */
internal object Tokens {
    val canvas = Color(0xFFF7F5EF)
    val surface = Color(0xFFFFFFFF)
    val ink = Color(0xFF1D2924)
    val muted = Color(0xFF59665F)
    val brand = Color(0xFF315B47)
    val brandStrong = Color(0xFF244635)
    val accent = Color(0xFFD7AD52)
    val border = Color(0xFFDCE2DC)
    val focus = Color(0xFFA96800)
    val success = Color(0xFF216B4B)
    val danger = Color(0xFFA3332C)
    val onBrand = Color(0xFFFFFFFF)
    val chip = Color(0xFFE9EEE9)
    val warningBg = Color(0xFFFFF7E4)
    val warningBorder = Color(0xFFD5AA4B)

    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space8 = 32.dp

    val tapTarget = 44.dp
    val tapTargetLg = 48.dp
    val brandIcon = 40.dp
    val header = 76.dp
    val contentWidth = 736.dp
    val radiusSm = 8.dp
    val radiusMd = 14.dp
    val radiusLg = 20.dp
}

private const val BODY_LINE_HEIGHT = 1.65f

@Composable
internal fun SabaiTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Tokens.brand,
            onPrimary = Tokens.onBrand,
            primaryContainer = Tokens.chip,
            onPrimaryContainer = Tokens.brandStrong,
            secondary = Tokens.brandStrong,
            onSecondary = Tokens.onBrand,
            secondaryContainer = Tokens.chip,
            onSecondaryContainer = Tokens.brandStrong,
            tertiary = Tokens.accent,
            onTertiary = Tokens.ink,
            background = Tokens.canvas,
            onBackground = Tokens.ink,
            surface = Tokens.surface,
            onSurface = Tokens.ink,
            surfaceVariant = Tokens.chip,
            onSurfaceVariant = Tokens.muted,
            // Control outlines need 3:1 against white, which --color-border does not reach.
            outline = Tokens.muted,
            outlineVariant = Tokens.border,
            error = Tokens.danger,
            onError = Tokens.onBrand,
        ),
        shapes = Shapes(
            small = RoundedCornerShape(Tokens.radiusSm),
            medium = RoundedCornerShape(Tokens.radiusMd),
            large = RoundedCornerShape(Tokens.radiusLg),
        ),
        typography = base.copy(
            bodyLarge = base.bodyLarge.copy(lineHeight = BODY_LINE_HEIGHT.em),
            bodyMedium = base.bodyMedium.copy(lineHeight = BODY_LINE_HEIGHT.em),
            bodySmall = base.bodySmall.copy(lineHeight = BODY_LINE_HEIGHT.em),
        ),
        content = content,
    )
}
