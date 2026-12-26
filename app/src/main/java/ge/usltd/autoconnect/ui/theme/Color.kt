package ge.usltd.autoconnect.ui.theme

import androidx.compose.ui.graphics.Color

object AutoConnectColors {
    val Background = Color(0xFF101318)
    val Surface = Color(0xFF191F27)
    val SurfaceElevated = Color(0xFF202731)
    val LogBg = Color(0xFF0C1015)
    val White = Color(0xFFF4F7FC)
    val Ink = Color(0xFFE6EDF6)
    val Muted = Color(0xFF9BAABD)
    val Line = Color(0xFF303A48)
    val Blue = Color(0xFF83B8FF)
    val Green = Color(0xFF72DBA2)
    val Amber = Color(0xFFFFC477)
    val Red = Color(0xFFFF9298)
    val Button = Color(0xFF26364A)
    val SwitchTrackOn = Color(0xFF365B85)
    val SwitchTrackOff = Color(0xFF3D4958)
    val SwitchThumbOff = Color(0xFF8292A5)

    fun tint(color: Color): Color {
        val r = (color.red + Surface.red * 4f) / 5f
        val g = (color.green + Surface.green * 4f) / 5f
        val b = (color.blue + Surface.blue * 4f) / 5f
        return Color(red = r, green = g, blue = b, alpha = 1f)
    }
}
