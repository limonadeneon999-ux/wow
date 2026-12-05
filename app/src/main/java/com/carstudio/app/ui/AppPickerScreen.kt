package com.carstudio.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carstudio.app.CarState
import com.carstudio.app.data.AppEntry
import com.carstudio.app.data.DemoApps
import com.carstudio.app.ui.components.AppIcon
import com.carstudio.app.ui.components.GlassCard
import com.carstudio.app.ui.theme.iconShapeFor

@Composable
fun AppPickerScreen(state: CarState, onClose: () -> Unit) {
    val settings = state.settings
    var query by remember { mutableStateOf("") }
    val source = if (settings.demoMode && state.allApps.isEmpty()) DemoApps.list else state.allApps
    val apps = remember(source, query) {
        if (query.isBlank()) source
        else source.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.pkg.contains(query, ignoreCase = true)
        }
    }
    var filter by remember { mutableStateOf("all") }
    val visible = remember(apps, filter, settings.favorites, settings.hiddenApps) {
        when (filter) {
            "favoris" -> apps.filter { it.pkg in settings.favorites }
            "masquees" -> apps.filter { it.pkg in settings.hiddenApps }
            else -> apps
        }
    }
    val shape = iconShapeFor(settings.theme.iconShape, settings.theme.corner)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Applications", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Étoile = favori · œil = afficher ou masquer",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Fermer")
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = CircleShape,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text("Rechercher une app…") }
        )
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip("all", "Toutes", "${apps.size}", filter) { filter = it }
            FilterChip("favoris", "Favoris", "${settings.favorites.size}", filter) { filter = it }
            FilterChip("masquees", "Masquées", "${settings.hiddenApps.size}", filter) { filter = it }
        }
        Spacer(Modifier.height(10.dp))
        // Deux colonnes dès qu'il y a de la largeur : on voit 12 apps sans défiler.
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (wide) 2 else 1),
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            if (visible.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        when (filter) {
                            "favoris" -> "Aucun favori pour l'instant : touche l'étoile d'une app."
                            "masquees" -> "Aucune app masquée."
                            else -> "Aucune app ne correspond à « $query »."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            }
            items(visible, key = { it.pkg }) { app ->
                AppPickerRow(
                    app = app,
                    shape = shape,
                    favorite = app.pkg in settings.favorites,
                    hidden = app.pkg in settings.hiddenApps,
                    onLaunch = { state.launch(app.pkg) },
                    onFavorite = { state.toggleFavorite(app.pkg) },
                    onHidden = { state.toggleHidden(app.pkg) }
                )
            }
        }
        }
    }
}

@Composable
private fun FilterChip(
    id: String,
    label: String,
    count: String,
    selected: String,
    onSelect: (String) -> Unit
) {
    val active = id == selected
    Row(
        Modifier
            .clip(CircleShape)
            .background(
                if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
            )
            .clickable { onSelect(id) }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
        Text(
            count,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        )
    }
}

@Composable
private fun AppPickerRow(
    app: AppEntry,
    shape: androidx.compose.ui.graphics.Shape,
    favorite: Boolean,
    hidden: Boolean,
    onLaunch: () -> Unit,
    onFavorite: () -> Unit,
    onHidden: () -> Unit
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    GlassCard(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, 44.dp, shape, favorite = favorite)
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .clickable(onClick = onLaunch)
            ) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = onSurface.copy(alpha = if (hidden) 0.45f else 1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    when {
                        hidden -> "Masquée"
                        favorite -> "Favori"
                        else -> app.pkg
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hidden || favorite) primary.copy(alpha = 0.8f)
                    else onSurface.copy(alpha = 0.35f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                    modifier = Modifier.size(20.dp),
                    tint = if (favorite) primary else onSurface.copy(alpha = 0.4f)
                )
            }
            IconButton(onClick = onHidden) {
                Icon(
                    if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (hidden) "Afficher" else "Masquer",
                    modifier = Modifier.size(20.dp),
                    tint = if (hidden) primary else onSurface.copy(alpha = 0.4f)
                )
            }
        }
    }
}
