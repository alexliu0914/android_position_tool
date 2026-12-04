package com.alexliu.positionnotify

import android.content.Context
import org.json.JSONArray

/** Saves the list of places as a JSON array in SharedPreferences. */
class PlaceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("places", Context.MODE_PRIVATE)

    fun all(): List<Place> {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        return (0 until array.length()).map { Place.fromJson(array.getJSONObject(it)) }
    }

    fun get(id: String): Place? = all().find { it.id == id }

    fun upsert(place: Place) {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == place.id }
        if (index >= 0) list[index] = place else list.add(place)
        save(list)
    }

    fun delete(id: String) = save(all().filterNot { it.id == id })

    private fun save(list: List<Place>) {
        val array = JSONArray().apply { list.forEach { put(it.toJson()) } }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "places"
    }
}
