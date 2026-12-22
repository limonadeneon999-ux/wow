package com.orbit.pedometer.ui.map

/**
 * Style MapLibre en tuiles raster OpenStreetMap.
 *
 * Conformité à la politique d'usage des tuiles OSM
 * (https://operations.osmfoundation.org/policies/tiles/) :
 * - HTTPS uniquement ;
 * - User-Agent applicatif explicite (voir [USER_AGENT], posé par un
 *   intercepteur OkHttp) ;
 * - attribution « © OpenStreetMap contributors » affichée en permanence ;
 * - aucun préchargement, aucun téléchargement massif : seules les tuiles
 *   visibles sont demandées, à la résolution de l'écran ;
 * - cache HTTP standard géré par MapLibre, sans contournement.
 */
object OsmMapStyle {
    const val ATTRIBUTION = "© OpenStreetMap contributors"
    const val ATTRIBUTION_URL = "https://www.openstreetmap.org/copyright"
    const val TILE_URL_TEMPLATE = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    const val USER_AGENT =
        "ORBIT-Pedometer/1.1 (Android; +https://github.com/limonadeneon999-ux/wow)"
    const val MIN_ZOOM = 2
    const val MAX_ZOOM = 19
    const val DEFAULT_ZOOM = 17.0

    /** Style raster complet, assombri en mode sombre pour rester lisible. */
    fun build(dark: Boolean): String {
        val brightnessMax = if (dark) "0.62" else "1.0"
        val saturation = if (dark) "-0.35" else "0.05"
        val contrast = if (dark) "0.12" else "0.02"
        val background = if (dark) "#070B16" else "#EEF3FB"
        return """
            {
              "version": 8,
              "name": "ORBIT · OpenStreetMap",
              "sources": {
                "osm": {
                  "type": "raster",
                  "tiles": ["$TILE_URL_TEMPLATE"],
                  "tileSize": 256,
                  "minzoom": $MIN_ZOOM,
                  "maxzoom": $MAX_ZOOM,
                  "attribution": "$ATTRIBUTION"
                }
              },
              "layers": [
                {
                  "id": "fond",
                  "type": "background",
                  "paint": { "background-color": "$background" }
                },
                {
                  "id": "osm",
                  "type": "raster",
                  "source": "osm",
                  "paint": {
                    "raster-opacity": 0.96,
                    "raster-brightness-max": $brightnessMax,
                    "raster-saturation": $saturation,
                    "raster-contrast": $contrast
                  }
                }
              ]
            }
            """.trimIndent()
    }

    /** URL réellement demandée pour une tuile (vérifiable en test). */
    fun tileUrl(
        zoom: Int,
        x: Int,
        y: Int,
    ): String =
        TILE_URL_TEMPLATE
            .replace("{z}", zoom.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())

    /** Une tuile n'est demandée que si le fournisseur est crédité à l'écran. */
    fun isCompliant(styleJson: String): Boolean =
        styleJson.contains(ATTRIBUTION) &&
            styleJson.contains("\"tiles\": [\"https://") &&
            styleJson.contains("\"type\": \"raster\"")
}
