package com.dasaka.sentri.data

import java.io.File
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A cached list and the epoch millisecond when it was fetched from the API. */
data class CachedList<T>(val items: List<T>, val updatedAtMillis: Long)

/**
 * Stores only public transit catalog data (routes, stops, schedules, fares) for offline reading.
 * Never stores tokens, user accounts, or coordinates.
 */
interface TransitCache {
    fun routes(): CachedList<Route>?
    fun saveRoutes(items: List<Route>, updatedAtMillis: Long)

    fun stops(routeUuid: String): CachedList<Stop>?
    fun saveStops(routeUuid: String, items: List<Stop>, updatedAtMillis: Long)

    fun departures(routeUuid: String, dayType: DayType): CachedList<Departure>?
    fun saveDepartures(
        routeUuid: String,
        dayType: DayType,
        items: List<Departure>,
        updatedAtMillis: Long
    )

    fun fares(routeUuid: String): CachedList<Fare>?
    fun saveFares(routeUuid: String, items: List<Fare>, updatedAtMillis: Long)
}

/** In-memory cache used in tests. */
class MemoryTransitCache : TransitCache {
    private var cachedRoutes: CachedList<Route>? = null
    private val cachedStops = mutableMapOf<String, CachedList<Stop>>()
    private val cachedDepartures = mutableMapOf<Pair<String, DayType>, CachedList<Departure>>()
    private val cachedFares = mutableMapOf<String, CachedList<Fare>>()

    override fun routes() = cachedRoutes
    override fun saveRoutes(items: List<Route>, updatedAtMillis: Long) {
        cachedRoutes = CachedList(items, updatedAtMillis)
    }

    override fun stops(routeUuid: String) = cachedStops[routeUuid]
    override fun saveStops(routeUuid: String, items: List<Stop>, updatedAtMillis: Long) {
        cachedStops[routeUuid] = CachedList(items, updatedAtMillis)
    }

    override fun departures(routeUuid: String, dayType: DayType) =
        cachedDepartures[routeUuid to dayType]

    override fun saveDepartures(
        routeUuid: String,
        dayType: DayType,
        items: List<Departure>,
        updatedAtMillis: Long
    ) {
        cachedDepartures[routeUuid to dayType] = CachedList(items, updatedAtMillis)
    }

    override fun fares(routeUuid: String) = cachedFares[routeUuid]
    override fun saveFares(routeUuid: String, items: List<Fare>, updatedAtMillis: Long) {
        cachedFares[routeUuid] = CachedList(items, updatedAtMillis)
    }
}

/** Simple JSON file cache kept in the app's cache directory (never backed up). */
class FileTransitCache(private val file: File) : TransitCache {
    private val lock = Any()

    override fun routes(): CachedList<Route>? = synchronized(lock) {
        readSection("routes") { json ->
            Route(
                uuid = json.getString("uuid"),
                code = json.getString("code"),
                name = json.getString("name"),
                originName = json.getString("originName"),
                destinationName = json.getString("destinationName")
            )
        }
    }

    override fun saveRoutes(items: List<Route>, updatedAtMillis: Long) = synchronized(lock) {
        writeSection("routes", updatedAtMillis, items) { route ->
            JSONObject()
                .put("uuid", route.uuid)
                .put("code", route.code)
                .put("name", route.name)
                .put("originName", route.originName)
                .put("destinationName", route.destinationName)
        }
    }

    override fun stops(routeUuid: String): CachedList<Stop>? = synchronized(lock) {
        readSection("stops:$routeUuid") { json ->
            Stop(json.getString("uuid"), json.getString("name"), json.getInt("rank"))
        }
    }

    override fun saveStops(routeUuid: String, items: List<Stop>, updatedAtMillis: Long) =
        synchronized(lock) {
            writeSection("stops:$routeUuid", updatedAtMillis, items) { stop ->
                JSONObject()
                    .put("uuid", stop.uuid)
                    .put("name", stop.name)
                    .put("rank", stop.rank)
            }
        }

    override fun departures(routeUuid: String, dayType: DayType): CachedList<Departure>? =
        synchronized(lock) {
            readSection("departures:$routeUuid:${dayType.apiValue}") { json ->
                Departure(
                    uuid = json.getString("uuid"),
                    stopUuid = if (json.isNull("stopUuid")) null else json.getString("stopUuid"),
                    busType = if (json.isNull("busType")) null else json.getString("busType"),
                    time = LocalTime.parse(json.getString("time"))
                )
            }
        }

    override fun saveDepartures(
        routeUuid: String,
        dayType: DayType,
        items: List<Departure>,
        updatedAtMillis: Long
    ) = synchronized(lock) {
        writeSection("departures:$routeUuid:${dayType.apiValue}", updatedAtMillis, items) { dep ->
            JSONObject()
                .put("uuid", dep.uuid)
                .put("stopUuid", dep.stopUuid ?: JSONObject.NULL)
                .put("busType", dep.busType ?: JSONObject.NULL)
                .put("time", dep.time.toString())
        }
    }

    override fun fares(routeUuid: String): CachedList<Fare>? = synchronized(lock) {
        readSection("fares:$routeUuid") { json ->
            Fare(
                uuid = json.getString("uuid"),
                originStopUuid = json.getString("originStopUuid"),
                destinationStopUuid = json.getString("destinationStopUuid"),
                busType = if (json.isNull("busType")) null else json.getString("busType"),
                regularAmount = json.getString("regularAmount"),
                discountedAmount = if (json.isNull("discountedAmount")) null
                else json.getString("discountedAmount")
            )
        }
    }

    override fun saveFares(routeUuid: String, items: List<Fare>, updatedAtMillis: Long) =
        synchronized(lock) {
            writeSection("fares:$routeUuid", updatedAtMillis, items) { fare ->
                JSONObject()
                    .put("uuid", fare.uuid)
                    .put("originStopUuid", fare.originStopUuid)
                    .put("destinationStopUuid", fare.destinationStopUuid)
                    .put("busType", fare.busType ?: JSONObject.NULL)
                    .put("regularAmount", fare.regularAmount)
                    .put("discountedAmount", fare.discountedAmount ?: JSONObject.NULL)
            }
        }

    private fun readRoot(): JSONObject {
        if (!file.exists()) return JSONObject()
        return try {
            JSONObject(file.readText())
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun <T> readSection(key: String, parse: (JSONObject) -> T): CachedList<T>? {
        val section = readRoot().optJSONObject(key) ?: return null
        return try {
            val updated = section.getLong("updatedAtMillis")
            val array = section.getJSONArray("items")
            val list = buildList(array.length()) {
                for (i in 0 until array.length()) add(parse(array.getJSONObject(i)))
            }
            CachedList(list, updated)
        } catch (_: Exception) {
            null
        }
    }

    private fun <T> writeSection(
        key: String,
        updatedAtMillis: Long,
        items: List<T>,
        serialize: (T) -> JSONObject
    ) {
        try {
            val root = readRoot()
            val array = JSONArray()
            items.forEach { array.put(serialize(it)) }
            root.put(
                key,
                JSONObject()
                    .put("updatedAtMillis", updatedAtMillis)
                    .put("items", array)
            )
            file.parentFile?.mkdirs()
            file.writeText(root.toString())
        } catch (_: Exception) {
            // Cache failure must never crash browsing.
        }
    }
}
