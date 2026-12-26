package ge.usltd.autoconnect.ui.theme

import androidx.compose.ui.graphics.Color

object AutoConnectColors {
    val Background = Color(0xFF0B1017)
    val Surface = Color(0xFF121B26)
    val SurfaceElevated = Color(0xFF192433)
    val LogBg = Color(0xFF0C1015)
    val White = Color(0xFFF4F7FC)
    val Ink = Color(0xFFEFF5FC)
    val Muted = Color(0xFF9EADBF)
    val Line = Color(0xFF2B394B)
    val Purple = Color(0xFFB69AFF)
    val Cyan = Color(0xFF69D4FF)
    val Blue = Color(0xFF56AEFF)
    val Green = Color(0xFF42C8A4)
    val Amber = Color(0xFFFFC857)
    val Red = Color(0xFFFF6174)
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
