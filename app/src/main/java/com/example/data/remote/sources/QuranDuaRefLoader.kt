package com.example.data.remote.sources

import android.content.Context
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
internal data class BundledQuranRefDto(
    @Json(name = "ref") val ref: String? = null,
    @Json(name = "titleBn") val titleBn: String? = null,
    @Json(name = "titleEn") val titleEn: String? = null,
    @Json(name = "category") val category: String? = null,
    @Json(name = "tags") val tags: String? = null,
)

object QuranDuaRefLoader {
    const val ASSET_FILE_NAME = "quran_duas.json"

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, BundledQuranRefDto::class.java)
    private val adapter = moshi.adapter<List<BundledQuranRefDto>>(listType)

    fun loadFromAssets(context: Context): List<QuranDuaRefItem> {
        return runCatching {
            val raw = context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
            parseJson(raw)
        }.getOrDefault(emptyList())
    }

    fun parseJson(rawJson: String): List<QuranDuaRefItem> {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()
        val parsed = runCatching { adapter.fromJson(cleaned) }.getOrNull().orEmpty()
        return parsed.mapNotNull { dto ->
            val ref = dto.ref?.trim().orEmpty()
            if (!REF_REGEX.matches(ref)) return@mapNotNull null
            QuranDuaRefItem(
                ref = ref,
                titleBn = dto.titleBn?.trim().orEmpty(),
                titleEn = dto.titleEn?.trim().orEmpty(),
                category = dto.category?.trim()?.ifBlank { "Quranic Duas" } ?: "Quranic Duas",
                tags = dto.tags?.trim()?.ifBlank { "quranic" } ?: "quranic",
            )
        }.distinctBy { it.ref }
    }

    private val REF_REGEX = Regex("^\\d{1,3}:\\d{1,3}$")
}
