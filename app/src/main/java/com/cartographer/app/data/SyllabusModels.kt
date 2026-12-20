package com.cartographer.app.data

import kotlinx.serialization.Serializable

@Serializable
data class SyllabusData(
    val districts: List<DistrictSpec>,
    val nodes: List<LessonNodeSpec>
)

@Serializable
data class DistrictSpec(
    val id: String,
    val name: String,
    val centerX: Float,
    val centerY: Float,
    val isTrialEnabled: Boolean
)

@Serializable
data class LessonNodeSpec(
    val id: String,
    val districtId: String,
    val unitId: String,
    val title: String,
    val focusNote: String,
    val worldX: Float,
    val worldY: Float,
    val prerequisiteIds: List<String> = emptyList(),
    val recommendedIds: List<String> = emptyList(),
    val evaluatorType: String,
    val usesLayers: Boolean = false,
    val isBoss: Boolean = false,
    val assetKey: String
)
