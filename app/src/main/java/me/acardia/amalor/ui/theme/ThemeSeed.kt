package me.acardia.amalor.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import me.acardia.amalor.R

enum class ThemeSeed(val color: Color, @StringRes val label: Int) {
    PURPLE(Color(0xFF6750A4), R.string.seed_purple),
    PINK(Color(0xFFB94073), R.string.seed_pink),
    RED(Color(0xFFBA1A1A), R.string.seed_red),
    ORANGE(Color(0xFF944A00), R.string.seed_orange),
    AMBER(Color(0xFF8C5300), R.string.seed_amber),
    YELLOW(Color(0xFF795900), R.string.seed_yellow),
    LIME(Color(0xFF5E6400), R.string.seed_lime),
    OLIVE(Color(0xFF4A672D), R.string.seed_olive),
    GREEN(Color(0xFF006D39), R.string.seed_green),
    TEAL(Color(0xFF006A64), R.string.seed_teal),
    CYAN(Color(0xFF006874), R.string.seed_cyan),
    SKY(Color(0xFF00639B), R.string.seed_sky),
    BLUE(Color(0xFF335BBC), R.string.seed_blue),
    INDIGO(Color(0xFF5355A9), R.string.seed_indigo),
    VIOLET(Color(0xFF7E42A4), R.string.seed_violet),
    SLATE(Color(0xFF575D7E), R.string.seed_slate),
    BROWN(Color(0xFF7D524A), R.string.seed_brown),
    GREY(Color(0xFF5F6162), R.string.seed_grey),
}
