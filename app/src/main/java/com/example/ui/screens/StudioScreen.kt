package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.filter.FilterEngine
import com.example.model.BuiltInFilters
import com.example.model.CustomFilter
import com.example.model.FilterSpec
import com.example.model.UiState
import com.example.ui.components.FilteredPhotoPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class StudioSection {
    PRESETS,
    ADJUST,
    SHARE
}

@Composable
fun StudioScreen(
    studioBitmap: Bitmap?,
    studioThumb: Bitmap?,
    activeFilter: FilterSpec,
    customFiltersState: UiState<List<CustomFilter>>,
    caption: String,
    visibility: String,
    isPublishing: Boolean,
    onBitmapSelected: (Bitmap) -> Unit,
    onSelectFilter: (FilterSpec) -> Unit,
    onAdjustFilter: (Float, Float, Float, Float, Float, Float, Float) -> Unit,
    onResetFilter: () -> Unit,
    onSaveCustomFilter: (String) -> Unit,
    onCaptionChange: (String) -> Unit,
    onVisibilityChange: (String) -> Unit,
    onPublish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeSection by remember { mutableIntStateOf(StudioSection.PRESETS.ordinal) }
    var showOriginal by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var customFilterName by remember { mutableStateOf("") }

    // Auto-load sample neon photography on first Studio visit so editor is immediately active
    LaunchedEffect(studioBitmap) {
        if (studioBitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                FilterEngine.loadScaledBitmapFromDrawable(
                    context,
                    R.drawable.img_sample_neon_1796878597309
                )
            }
            if (loaded != null) {
                onBitmapSelected(loaded)
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    FilterEngine.loadScaledBitmapFromUri(context, uri, 1080)
                }
                if (bmp != null) {
                    onBitmapSelected(bmp)
                }
            }
        }
    }

    val customPresets = remember(customFiltersState) {
        (customFiltersState as? UiState.Success)?.data?.map { it.toFilterSpec() }.orEmpty()
    }
    val allPresets = remember(customPresets) {
        customPresets + BuiltInFilters.presets
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top Studio Action Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Filter Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = activeFilter.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_pick_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelLarge)
                    }

                    IconButton(
                        onClick = onResetFilter,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset filter",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sample Frame Switcher Pills (for instant testing on any device/emulator)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Samples:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        scope.launch {
                            val bmp = withContext(Dispatchers.IO) {
                                FilterEngine.loadScaledBitmapFromDrawable(
                                    context,
                                    R.drawable.img_sample_neon_1796878597309
                                )
                            }
                            if (bmp != null) onBitmapSelected(bmp)
                        }
                    },
                    label = { Text("Tokyo Neon", style = MaterialTheme.typography.labelMedium) }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        scope.launch {
                            val bmp = withContext(Dispatchers.IO) {
                                FilterEngine.loadScaledBitmapFromDrawable(
                                    context,
                                    R.drawable.img_sample_coast_1796878597778
                                )
                            }
                            if (bmp != null) onBitmapSelected(bmp)
                        }
                    },
                    label = { Text("Amalfi Coast", style = MaterialTheme.typography.labelMedium) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live Filtered Preview Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3.4f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(22.dp)
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                showOriginal = true
                                tryAwaitRelease()
                                showOriginal = false
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (studioBitmap != null) {
                    FilteredPhotoPreview(
                        bitmap = studioBitmap,
                        filterSpec = activeFilter,
                        showOriginal = showOriginal,
                        contentDescription = stringResource(R.string.cd_studio_preview),
                        modifier = Modifier.fillMaxSize()
                    )

                    Surface(
                        color = Color.Black.copy(alpha = 0.62f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Compare,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (showOriginal) "Original" else "Hold to compare",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    CircularProgressIndicator()
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Studio Section Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioTabChip(
                    label = "Presets",
                    selected = activeSection == StudioSection.PRESETS.ordinal,
                    onClick = { activeSection = StudioSection.PRESETS.ordinal },
                    modifier = Modifier.weight(1f)
                )
                StudioTabChip(
                    label = "Custom Mix",
                    selected = activeSection == StudioSection.ADJUST.ordinal,
                    onClick = { activeSection = StudioSection.ADJUST.ordinal },
                    modifier = Modifier.weight(1f)
                )
                StudioTabChip(
                    label = "Share",
                    selected = activeSection == StudioSection.SHARE.ordinal,
                    onClick = { activeSection = StudioSection.SHARE.ordinal },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (StudioSection.entries[activeSection]) {
                StudioSection.PRESETS -> {
                    Text(
                        text = if (customPresets.isNotEmpty()) {
                            "Custom & Curated Filters"
                        } else {
                            "Curated Filters (Customize in Mix tab)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = allPresets,
                            key = { "${it.isCustom}_${it.id}_${it.name}" }
                        ) { preset ->
                            val isSelected = activeFilter.name == preset.name &&
                                activeFilter.contrast == preset.contrast &&
                                activeFilter.warmth == preset.warmth
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(82.dp)
                                    .clickable { onSelectFilter(preset) }
                                    .testTag("preset_${preset.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(78.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    if (studioThumb != null) {
                                        FilteredPhotoPreview(
                                            bitmap = studioThumb,
                                            filterSpec = preset,
                                            showOriginal = false,
                                            contentDescription = preset.name,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (preset.isCustom) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.secondary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = "Custom preset",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = { activeSection = StudioSection.SHARE.ordinal },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("studio_next_to_share")
                    ) {
                        Text("Continue to Share")
                    }
                }

                StudioSection.ADJUST -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(20.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Custom Color Mixer",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        customFilterName = if (activeFilter.isCustom && activeFilter.name != "Custom Mix") {
                                            activeFilter.name
                                        } else {
                                            ""
                                        }
                                        showSaveDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("save_custom_filter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Preset", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            FilterSliderRow(
                                label = "Brightness",
                                value = activeFilter.brightness,
                                range = -0.5f..0.5f,
                                display = "${(activeFilter.brightness * 100).roundToInt()}",
                                onValueChange = {
                                    onAdjustFilter(
                                        it,
                                        activeFilter.contrast,
                                        activeFilter.saturation,
                                        activeFilter.warmth,
                                        activeFilter.tint,
                                        activeFilter.fade,
                                        activeFilter.vignette
                                    )
                                }
                            )
                            FilterSliderRow(
                                label = "Contrast",
                                value = activeFilter.contrast,
                                range = 0.6f..1.8f,
                                display = "${((activeFilter.contrast - 1f) * 100).roundToInt()}",
                                onValueChange = {
                                    onAdjustFilter(
                                        activeFilter.brightness,
                                        it,
                                        activeFilter.saturation,
                                        activeFilter.warmth,
                                        activeFilter.tint,
                                        activeFilter.fade,
                                        activeFilter.vignette
                                    )
                                }
                            )
                            FilterSliderRow(
                                label = "Saturation",
                                value = activeFilter.saturation,
                                range = 0f..1.8f,
                                display = "${(activeFilter.saturation * 100).roundToInt()}%",
                                onValueChange = {
                                    onAdjustFilter(
                                        activeFilter.brightness,
                                        activeFilter.contrast,
                                        it,
                                        activeFilter.warmth,
                                        activeFilter.tint,
                                        activeFilter.fade,
                                        activeFilter.vignette
                                    )
                                }
                            )
                            FilterSliderRow(
                                label = "Warmth",
                                value = activeFilter.warmth,
                                range = -0.6f..0.6f,
                                display = "${(activeFilter.warmth * 100).roundToInt()}",
                                onValueChange = {
                                    onAdjustFilter(
                                        activeFilter.brightness,
                                        activeFilter.contrast,
                                        activeFilter.saturation,
                                        it,
                                        activeFilter.tint,
                                        activeFilter.fade,
                                        activeFilter.vignette
                                    )
                                }
                            )
                            FilterSliderRow(
                                label = "Tint",
                                value = activeFilter.tint,
                                range = -0.6f..0.6f,
                                display = "${(activeFilter.tint * 100).roundToInt()}",
                                onValueChange = {
                                    onAdjustFilter(
                                        activeFilter.brightness,
                                        activeFilter.contrast,
                                        activeFilter.saturation,
                                        activeFilter.warmth,
                                        it,
                                        activeFilter.fade,
                                        activeFilter.vignette
                                    )
                                }
                            )
                            FilterSliderRow(
                                label = "Matte Fade",
                                value = activeFilter.fade,
                                range = 0f..0.7f,
                                display = "${(activeFilter.fade * 100).roundToInt()}%",
                                onValueChange = {
                                    onAdjustFilter(
                                        activeFilter.brightness,
                                        activeFilter.contrast,
                                        activeFilter.saturation,
                                        activeFilter.warmth,
                                        activeFilter.tint,
                                        it,
                                        activeFilter.vignette
                                    )
                                }
                            )
                            FilterSliderRow(
                                label = "Vignette",
                                value = activeFilter.vignette,
                                range = 0f..0.9f,
                                display = "${(activeFilter.vignette * 100).roundToInt()}%",
                                onValueChange = {
                                    onAdjustFilter(
                                        activeFilter.brightness,
                                        activeFilter.contrast,
                                        activeFilter.saturation,
                                        activeFilter.warmth,
                                        activeFilter.tint,
                                        activeFilter.fade,
                                        it
                                    )
                                }
                            )
                        }
                    }
                }

                StudioSection.SHARE -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(20.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Share Photo Live",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Filter: ${activeFilter.name} (${activeFilter.summary()})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = caption,
                                onValueChange = onCaptionChange,
                                label = { Text("Write a caption") },
                                placeholder = { Text("Tell the story behind this shot...") },
                                maxLines = 4,
                                supportingText = { Text("${caption.length}/300") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("studio_caption_input")
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Visibility",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = visibility == "public",
                                    onClick = { onVisibilityChange("public") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Public,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("Live Feed") }
                                )
                                FilterChip(
                                    selected = visibility == "private",
                                    onClick = { onVisibilityChange("private") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("Private Vault") }
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onPublish,
                                enabled = !isPublishing && studioBitmap != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("studio_publish_button")
                            ) {
                                if (isPublishing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Baking filter & sharing...")
                                } else {
                                    Icon(Icons.Rounded.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (visibility == "public") "Share to Live Feed" else "Save to Private Vault",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Custom Filter") },
            text = {
                Column {
                    Text(
                        text = "Save your current color recipe (${activeFilter.summary()}) to your cloud preset library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = customFilterName,
                        onValueChange = { customFilterName = it.take(32) },
                        label = { Text("Preset Name") },
                        placeholder = { Text("e.g. Dusk Velvet") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_filter_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCustomFilter(customFilterName)
                        showSaveDialog = false
                    },
                    enabled = customFilterName.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_save_filter_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StudioTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FilterSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = display,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}
