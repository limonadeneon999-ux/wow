package com.carstudio.app.data

import kotlinx.serialization.Serializable

@Serializable
data class ThemeSpec(
    val preset: String = "cuivre",
    val accent: Long = 0xFFFF8A4C,
    val secondary: Long = 0xFFFFC46B,
    val tertiary: Long = 0xFFB03A2E,
    val background: Long = 0xFF0A0705,
    val surface: Long = 0xFF1A120C,
    val onSurface: Long = 0xFFF8EEE3,
    val corner: Float = 26f,
    val glow: Float = 0.6f,
    val uiScale: Float = 1f,
    val font: String = "sora",
    val iconShape: String = "squircle",
    val gradient: Boolean = true,
    val animated: Boolean = true,
    val wallpaper: String = "cuivre",
    val clockStyle: String = "digital",
    val glassIntensity: Float = 0.9f,
    val grain: Float = 0.18f,
    val shadowDepth: Float = 1.15f,
    val metalSheen: Float = 0.55f,
    val ambientLight: Float = 0.32f,
    val borderGlow: Float = 0.32f,
    val scheme: String = "auto",
    val cardStyle: String = "glass",
    val iconSize: Float = 1f,
    val tabular: Boolean = true
)

data class ThemePreset(
    val id: String,
    val name: String,
    val tagline: String,
    val spec: ThemeSpec
)

object Presets {
    val all: List<ThemePreset> = listOf(
        ThemePreset(
            "cuivre", "Cuivre", "Nuit ambrée, verre chaud",
            ThemeSpec()
        ),
        ThemePreset(
            "ivoire", "Ivoire", "Papier clair, terracotta",
            ThemeSpec(
                preset = "ivoire", accent = 0xFFC0562F, secondary = 0xFF2F6B5E,
                tertiary = 0xFF8C6239, background = 0xFFF2EEE6, surface = 0xFFFFFFFF,
                onSurface = 0xFF191B20, corner = 22f, glow = 0.3f, wallpaper = "ivoire",
                grain = 0.05f, metalSheen = 0.2f, ambientLight = 0.2f, borderGlow = 0.15f,
                shadowDepth = 0.8f, glassIntensity = 0.95f, scheme = "day",
                cardStyle = "solid"
            )
        ),
        ThemePreset(
            "midnight", "Aurore", "Verre froid, bleu nuit",
            ThemeSpec(
                preset = "midnight", accent = 0xFF5B8CFF, secondary = 0xFFB06BFF,
                tertiary = 0xFF38D6C4, background = 0xFF07080D, surface = 0xFF12141D,
                onSurface = 0xFFEDF0F8, corner = 28f, wallpaper = "aurora",
                grain = 0.10f, metalSheen = 0.4f, ambientLight = 0.3f, borderGlow = 0.25f
            )
        ),
        ThemePreset(
            "forest", "Forêt", "Vert doux, sous-bois",
            ThemeSpec(
                preset = "forest", accent = 0xFF7CE38B, secondary = 0xFF38D6C4,
                tertiary = 0xFFE8C66A, background = 0xFF050D09, surface = 0xFF101A13,
                onSurface = 0xFFEAF4EC, wallpaper = "forest", corner = 30f,
                grain = 0.12f, metalSheen = 0.3f
            )
        ),
        ThemePreset(
            "neon", "Néon", "Cyan et magenta",
            ThemeSpec(
                preset = "neon", accent = 0xFF00F5FF, secondary = 0xFFFF00F5,
                tertiary = 0xFF8AFF80, background = 0xFF05010A, surface = 0xFF120A1E,
                onSurface = 0xFFF0F6FF, wallpaper = "neon", glow = 0.9f, grain = 0.14f,
                glassIntensity = 0.85f, shadowDepth = 1.3f, metalSheen = 0.7f,
                ambientLight = 0.4f, borderGlow = 0.45f, corner = 22f
            )
        ),
        ThemePreset(
            "mono", "Graphite", "Noir, blanc, rien d'autre",
            ThemeSpec(
                preset = "mono", accent = 0xFFE8ECF8, secondary = 0xFF9AA3B8,
                tertiary = 0xFF6E7689, background = 0xFF050607, surface = 0xFF141518,
                onSurface = 0xFFF2F4F8, wallpaper = "mono", glow = 0.25f, grain = 0.08f,
                corner = 18f, metalSheen = 0.15f
            )
        ),
        ThemePreset(
            "ember", "Braise", "Ambre incandescent",
            ThemeSpec(
                preset = "ember", accent = 0xFFFF7A45, secondary = 0xFFFFC24B,
                tertiary = 0xFFE8433F, background = 0xFF0C0806, surface = 0xFF1B1210,
                onSurface = 0xFFF8EEE6, wallpaper = "ember", corner = 24f
            )
        ),
        ThemePreset(
            "ocean", "Océan", "Turquoise profond",
            ThemeSpec(
                preset = "ocean", accent = 0xFF38D6C4, secondary = 0xFF4C8DFF,
                tertiary = 0xFFFFD166, background = 0xFF04100F, surface = 0xFF0D1A1A,
                onSurface = 0xFFE6F6F3, wallpaper = "ocean"
            )
        ),
        ThemePreset(
            "daylight", "Jour", "Clair, lisible au soleil",
            ThemeSpec(
                preset = "daylight", accent = 0xFF2F6BFF, secondary = 0xFFFF7A45,
                background = 0xFFF2F4FA, surface = 0xFFFFFFFF, onSurface = 0xFF10131A,
                wallpaper = "daylight", glow = 0.25f, grain = 0.03f, ambientLight = 0.15f,
                shadowDepth = 0.8f, scheme = "day"
            )
        )
    )
}

object Wallpapers {
    val all: List<Pair<String, String>> = listOf(
        "cuivre" to "Cuivre",
        "ivoire" to "Ivoire",
        "aurora" to "Aurore",
        "ember" to "Braise",
        "ocean" to "Océan",
        "forest" to "Forêt",
        "mono" to "Graphite",
        "daylight" to "Jour",
        "neon" to "Néon",
        "theme" to "Couleurs du thème"
    )
}
