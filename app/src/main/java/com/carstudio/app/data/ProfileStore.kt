package com.carstudio.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Profile(
    val name: String,
    val settings: CarSettings
)

/** Profils nommés : chacun contient toute la configuration (thème, disposition, apps, météo). */
class ProfileStore(context: Context) {

    private val prefs = context.getSharedPreferences("car_studio_profiles", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): List<Profile> =
        prefs.getString(KEY, null)
            ?.let { runCatching { json.decodeFromString(ListSerializer, it) }.getOrNull() }
            ?: emptyList()

    fun save(profiles: List<Profile>) {
        prefs.edit().putString(KEY, json.encodeToString(ListSerializer, profiles)).apply()
    }

    private companion object {
        const val KEY = "profiles_v1"
        val ListSerializer = kotlinx.serialization.builtins.ListSerializer(Profile.serializer())
    }
}
