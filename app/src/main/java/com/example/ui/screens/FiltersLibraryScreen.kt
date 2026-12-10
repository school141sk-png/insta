package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.filter.FilterEngine
import com.example.model.BuiltInFilters
import com.example.model.CustomFilter
import com.example.model.FilterSpec
import com.example.model.PhotoPost
import com.example.model.UiState
import com.example.ui.components.FilteredPhotoPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FiltersLibraryScreen(
    customFiltersState: UiState<List<CustomFilter>>,
    publicFeedState: UiState<List<PhotoPost>>,
    onTryFilterInStudio: (FilterSpec) -> Unit,
    onDeleteCustomFilter: (String, String) -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var previewThumb by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(Unit) {
        previewThumb = withContext(Dispatchers.IO) {
            val bmp = FilterEngine.loadScaledBitmapFromDrawable(
                context,
                R.drawable.img_sample_coast_1796878597778,
                320
            )
            bmp?.let { FilterEngine.createThumbnail(it, 180) }
        }
    }

    val communityRecipes = remember(publicFeedState) {
        (publicFeedState as? UiState.Success)?.data
            ?.distinctBy { "${it.filterName}_${it.filterSummary}" }
            ?.take(8)
            .orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "filters_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Filter Lab",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Your cloud presets & community recipes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = onOpenStudio) {
                        Icon(
                            Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create New")
                    }
                }
            }

            item(key = "saved_section_title") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Your Saved Custom Filters",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            when (customFiltersState) {
                is UiState.Loading -> {
                    item(key = "saved_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "saved_error") {
                        Text(
                            text = customFiltersState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    val saved = customFiltersState.data
                    if (saved.isEmpty()) {
                        item(key = "saved_empty") {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(18.dp)
                                    )
                            ) {
                                Column(modifier = Modifier.padding(18.dp)) {
                                    Text(
                                        text = "No custom presets saved yet",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Open Filter Studio -> Custom Mix, adjust sliders, and tap Save Preset to store reusable color grades here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(onClick = onOpenStudio) {
                                        Text("Launch Custom Mixer")
                                    }
                                }
                            }
                        }
                    } else {
                        items(items = saved, key = { it.id }) { filter ->
                            val spec = filter.toFilterSpec()
                            FilterRecipeCard(
                                title = filter.name,
                                subtitle = spec.summary(),
                                badge = "Custom",
                                previewThumb = previewThumb,
                                spec = spec,
                                onApply = { onTryFilterInStudio(spec) },
                                onDelete = { onDeleteCustomFilter(filter.id, filter.name) }
                            )
                        }
                    }
                }
            }

            if (communityRecipes.isNotEmpty()) {
                item(key = "community_section_title") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Trending Community Looks",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                items(items = communityRecipes, key = { "community_${it.id}" }) { post ->
                    val spec = post.toFilterSpec()
                    FilterRecipeCard(
                        title = post.filterName,
                        subtitle = "by @${post.authorHandle} · ${post.filterSummary}",
                        badge = "Live Feed",
                        previewThumb = previewThumb,
                        spec = spec,
                        onApply = { onTryFilterInStudio(spec) },
                        onDelete = null
                    )
                }
            }

            item(key = "curated_section_title") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Kroma Signature Presets",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(items = BuiltInFilters.presets.drop(1), key = { "builtin_${it.id}" }) { preset ->
                FilterRecipeCard(
                    title = preset.name,
                    subtitle = preset.summary(),
                    badge = "Signature",
                    previewThumb = previewThumb,
                    spec = preset,
                    onApply = { onTryFilterInStudio(preset) },
                    onDelete = null
                )
            }
        }
    }
}

@Composable
private fun FilterRecipeCard(
    title: String,
    subtitle: String,
    badge: String,
    previewThumb: Bitmap?,
    spec: FilterSpec,
    onApply: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (previewThumb != null) {
                    FilteredPhotoPreview(
                        bitmap = previewThumb,
                        filterSpec = spec,
                        showOriginal = false,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete custom filter",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            FilledTonalButton(
                onClick = onApply,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("apply_filter_${spec.id}")
            ) {
                Text("Use", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
