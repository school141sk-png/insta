package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.roundToInt

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val bio: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomFilter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val brightness: Double = 0.0,
    val contrast: Double = 1.0,
    val saturation: Double = 1.0,
    val warmth: Double = 0.0,
    val tint: Double = 0.0,
    val fade: Double = 0.0,
    val vignette: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toFilterSpec(): FilterSpec = FilterSpec(
        id = id,
        name = name,
        brightness = brightness.toFloat(),
        contrast = contrast.toFloat(),
        saturation = saturation.toFloat(),
        warmth = warmth.toFloat(),
        tint = tint.toFloat(),
        fade = fade.toFloat(),
        vignette = vignette.toFloat(),
        isCustom = true
    )
}

@Keep
@IgnoreExtraProperties
data class PhotoPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorPhotoUrl: String? = null,
    val imageBase64: String = "",
    val caption: String = "",
    val filterName: String = "Original",
    val filterSummary: String = "",
    val brightness: Double = 0.0,
    val contrast: Double = 1.0,
    val saturation: Double = 1.0,
    val warmth: Double = 0.0,
    val tint: Double = 0.0,
    val fade: Double = 0.0,
    val vignette: Double = 0.0,
    val visibility: String = "public",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toFilterSpec(): FilterSpec = FilterSpec(
        id = "post_$id",
        name = filterName.ifBlank { "Custom" },
        brightness = brightness.toFloat(),
        contrast = contrast.toFloat(),
        saturation = saturation.toFloat(),
        warmth = warmth.toFloat(),
        tint = tint.toFloat(),
        fade = fade.toFloat(),
        vignette = vignette.toFloat(),
        isCustom = true
    )
}

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val userId: String = "",
    val postOwnerId: String = "",
    val postVisibility: String = "public",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorPhotoUrl: String? = null,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class FilterSpec(
    val id: String = "original",
    val name: String = "Original",
    val brightness: Float = 0f,     // -1.0..1.0
    val contrast: Float = 1f,       // 0.5..2.0
    val saturation: Float = 1f,     // 0.0..2.0
    val warmth: Float = 0f,         // -1.0..1.0
    val tint: Float = 0f,           // -1.0..1.0
    val fade: Float = 0f,           // 0.0..1.0
    val vignette: Float = 0f,       // 0.0..1.0
    val isCustom: Boolean = false
) {
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (warmth > 0.05f) parts += "Warm +${(warmth * 100).roundToInt()}"
        else if (warmth < -0.05f) parts += "Cool ${(warmth * 100).roundToInt()}"
        if (contrast > 1.08f) parts += "Contrast +${((contrast - 1f) * 100).roundToInt()}"
        else if (contrast < 0.92f) parts += "Soft ${((contrast - 1f) * 100).roundToInt()}"
        if (saturation < 0.1f) parts += "Mono"
        else if (saturation > 1.15f) parts += "Vivid +${((saturation - 1f) * 100).roundToInt()}"
        if (fade > 0.05f) parts += "Fade ${(fade * 100).roundToInt()}%"
        if (vignette > 0.08f) parts += "Vignette ${(vignette * 100).roundToInt()}%"
        return if (parts.isEmpty()) "Natural Balance" else parts.take(3).joinToString(" · ").take(80)
    }

    fun isNeutral(): Boolean =
        brightness in -0.01f..0.01f &&
            contrast in 0.99f..1.01f &&
            saturation in 0.99f..1.01f &&
            warmth in -0.01f..0.01f &&
            tint in -0.01f..0.01f &&
            fade < 0.01f &&
            vignette < 0.01f
}

object BuiltInFilters {
    val presets: List<FilterSpec> = listOf(
        FilterSpec(id = "original", name = "Original"),
        FilterSpec(
            id = "solaris",
            name = "Solaris",
            brightness = 0.06f,
            contrast = 1.14f,
            saturation = 1.24f,
            warmth = 0.28f,
            tint = 0.04f,
            fade = 0.08f,
            vignette = 0.22f
        ),
        FilterSpec(
            id = "noir_35",
            name = "Noir 35mm",
            brightness = -0.04f,
            contrast = 1.42f,
            saturation = 0.0f,
            warmth = 0.0f,
            tint = 0.0f,
            fade = 0.14f,
            vignette = 0.45f
        ),
        FilterSpec(
            id = "cyber_neon",
            name = "Cyber Neon",
            brightness = -0.05f,
            contrast = 1.28f,
            saturation = 1.38f,
            warmth = -0.22f,
            tint = 0.28f,
            fade = 0.05f,
            vignette = 0.38f
        ),
        FilterSpec(
            id = "kodachrome",
            name = "Kodachrome",
            brightness = 0.03f,
            contrast = 1.22f,
            saturation = 1.18f,
            warmth = 0.16f,
            tint = -0.06f,
            fade = 0.18f,
            vignette = 0.30f
        ),
        FilterSpec(
            id = "matte_nordic",
            name = "Matte Nordic",
            brightness = 0.05f,
            contrast = 0.92f,
            saturation = 0.78f,
            warmth = -0.18f,
            tint = -0.05f,
            fade = 0.28f,
            vignette = 0.16f
        ),
        FilterSpec(
            id = "velvet_dusk",
            name = "Velvet Dusk",
            brightness = -0.06f,
            contrast = 1.18f,
            saturation = 1.12f,
            warmth = -0.10f,
            tint = 0.34f,
            fade = 0.20f,
            vignette = 0.42f
        ),
        FilterSpec(
            id = "riviera",
            name = "Riviera",
            brightness = 0.08f,
            contrast = 1.12f,
            saturation = 1.30f,
            warmth = 0.12f,
            tint = -0.12f,
            fade = 0.04f,
            vignette = 0.14f
        )
    )
}
