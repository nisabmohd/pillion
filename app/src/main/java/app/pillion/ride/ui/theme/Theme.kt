package app.pillion.ride.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable

/** Dark only, black and white only. No dynamic colour. */
@Composable
fun PillionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PillionScheme,
        typography = Typography(
            bodyLarge = PillionType.body,
            bodyMedium = PillionType.bodySmall,
            labelLarge = PillionType.button,
            titleLarge = PillionType.title,
        ),
        content = content,
    )
}
