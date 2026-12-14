package com.syedmsidsm.prayerreminder

import android.app.Application
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.Source
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.data.decodeTimetable

class SaffApp : Application() {
    val store by lazy { Store(filesDir).also(::addBundledTables) }

    /** Adds the official Bhatkal months shipped with the app; months already saved are left alone. */
    private fun addBundledTables(store: Store) {
        val id = "bhatkal-official"
        if (store.places().none { it.id == id }) {
            val role = if (store.state.value.main == null) Role.MAIN else Role.HIDDEN
            store.savePlace(Place(id, "Bhatkal", "Asia/Kolkata", Source.OFFICIAL, role))
        }
        val have = store.timetables(id).map { table -> table.days.minOf { it.date } }.toSet()
        assets.list("official").orEmpty()
            .map { name -> decodeTimetable(assets.open("official/$name").bufferedReader().use { it.readText() }) }
            .filter { table -> table.days.minOf { it.date } !in have }
            .forEach(store::save)
    }
}
