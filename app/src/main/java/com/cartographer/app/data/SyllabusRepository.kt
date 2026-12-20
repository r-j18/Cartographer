package com.cartographer.app.data

import android.content.Context
import kotlinx.serialization.json.Json

class SyllabusRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    @Volatile
    private var cached: SyllabusData? = null

    fun loadSyllabus(): SyllabusData {
        cached?.let { return it }
        val raw = context.assets.open("syllabus.json").bufferedReader().use { it.readText() }
        return json.decodeFromString<SyllabusData>(raw).also { cached = it }
    }

    fun getPlayableDistrictIds(): Set<String> =
        loadSyllabus().districts.filter { it.isTrialEnabled }.map { it.id }.toSet()
}
