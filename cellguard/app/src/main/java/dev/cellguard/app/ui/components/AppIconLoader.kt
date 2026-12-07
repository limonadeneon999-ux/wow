package dev.cellguard.app.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.cellguard.app.data.repo.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads and caches launcher icons off the main thread. */
class AppIconLoader(private val repository: AppRepository) {

    private val cache = LruCache<String, ImageBitmap>(160)

    suspend fun load(packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            val bitmap: Bitmap? = runCatching {
                repository.icon(packageName)?.toBitmap(width = 144, height = 144)
            }.getOrNull()
            val image = bitmap?.asImageBitmap()
            if (image != null) cache.put(packageName, image)
            image
        }
    }
}

val LocalAppIconLoader = staticCompositionLocalOf<AppIconLoader?> { null }
