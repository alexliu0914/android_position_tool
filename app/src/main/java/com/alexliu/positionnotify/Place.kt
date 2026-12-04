package com.alexliu.positionnotify

import org.json.JSONObject
import java.util.UUID

data class Place(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float,
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("address", address)
        .put("latitude", latitude)
        .put("longitude", longitude)
        .put("radiusMeters", radiusMeters.toDouble())
        .put("enabled", enabled)

    companion object {
        const val DEFAULT_RADIUS = 150f

        fun fromJson(o: JSONObject) = Place(
            id = o.getString("id"),
            name = o.getString("name"),
            address = o.optString("address"),
            latitude = o.getDouble("latitude"),
            longitude = o.getDouble("longitude"),
            radiusMeters = o.optDouble("radiusMeters", DEFAULT_RADIUS.toDouble()).toFloat(),
            enabled = o.optBoolean("enabled", true),
        )
    }
}
