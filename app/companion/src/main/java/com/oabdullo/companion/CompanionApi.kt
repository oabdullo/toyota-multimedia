package com.oabdullo.companion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Vehicle(
    val lat: Double,
    val lon: Double,
    val heading: Float,
    val speedMph: Int,
    val gear: String,
    val driving: Boolean,
    val batteryPercent: Double,
    val rangeMiles: Int,
    val weatherLocation: String,
    val weatherTempF: Int,
    val weatherCondition: String,
    val nav: Trip?,
    val headUnitOnline: Boolean,
)

data class Trip(
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val arrived: Boolean,
    val remainingM: Int,
    val etaS: Int,
    val nextInstruction: String,
    val nextDistanceM: Int,
    val geometry: List<Pair<Double, Double>>,
    val progressIndex: Int,
)

data class Place(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val category: String,
)

data class Command(
    val id: Int,
    val type: String,
    val label: String,
    /** pending -> delivered -> done | failed */
    val status: String,
    val message: String,
    val createdAt: Double,
    val params: JSONObject,
)

/** REST client for the mock connected-services backend (backend/ in this repo). */
class CompanionApi(baseUrl: String) {
    val base = baseUrl.trim().trimEnd('/')

    suspend fun vehicle(): Vehicle = parseVehicle(JSONObject(get("/api/vehicle")))

    suspend fun places(query: String): List<Place> {
        val url = "$base/api/places".toHttpUrl().newBuilder().addQueryParameter("q", query).build()
        val arr = JSONArray(call(Request.Builder().url(url).build()))
        return (0 until arr.length()).map { i ->
            val p = arr.getJSONObject(i)
            Place(p.getString("id"), p.getString("name"), p.optString("address"), p.getDouble("lat"), p.getDouble("lon"), p.optString("category"))
        }
    }

    suspend fun commands(): List<Command> {
        val arr = JSONArray(get("/api/remote/commands"))
        return (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i)
            Command(
                c.getInt("id"), c.getString("type"), c.optString("label", c.getString("type")),
                c.optString("status"), c.optString("message"), c.optDouble("created_at"),
                c.optJSONObject("params") ?: JSONObject(),
            )
        }
    }

    suspend fun sendCommand(type: String, params: JSONObject = JSONObject()) {
        post("/api/remote/commands", JSONObject().put("type", type).put("params", params))
    }

    suspend fun sendDestination(place: Place) = sendCommand(
        "send_destination",
        JSONObject()
            .put("place_id", place.id)
            .put("name", place.name)
            .put("address", place.address)
            .put("lat", place.lat)
            .put("lon", place.lon),
    )

    // Demo-only scenario controls (the simulated car).
    suspend fun simDrive() = post("/api/sim/drive", JSONObject())
    suspend fun simStop() = post("/api/sim/stop", JSONObject())
    suspend fun clearTrip() = call(Request.Builder().url("$base/api/navigation").delete().build())

    private suspend fun get(path: String) = call(Request.Builder().url(base + path).build())

    private suspend fun post(path: String, body: JSONObject) = call(
        Request.Builder().url(base + path).post(body.toString().toRequestBody(JSON)).build(),
    )

    private suspend fun call(request: Request): String = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = runCatching { JSONObject(text).optString("detail") }.getOrNull()
                throw IOException(detail?.takeIf { it.isNotBlank() } ?: "HTTP ${resp.code}")
            }
            text
        }
    }

    private fun parseVehicle(d: JSONObject): Vehicle {
        val pos = d.getJSONObject("position")
        val bat = d.getJSONObject("battery")
        val w = d.optJSONObject("weather") ?: JSONObject()
        return Vehicle(
            lat = pos.getDouble("lat"),
            lon = pos.getDouble("lon"),
            heading = pos.optDouble("heading", 0.0).toFloat(),
            speedMph = d.optInt("speed_mph"),
            gear = d.optString("gear", "P"),
            driving = d.optBoolean("driving"),
            batteryPercent = bat.optDouble("percent"),
            rangeMiles = (bat.optDouble("range_m") / 1609.344).toInt(),
            weatherLocation = w.optString("location"),
            weatherTempF = w.optInt("temp_f"),
            weatherCondition = w.optString("condition"),
            nav = d.optJSONObject("navigation")?.let(::parseTrip),
            headUnitOnline = d.optInt("head_units_connected") > 0,
        )
    }

    private fun parseTrip(n: JSONObject): Trip {
        val dest = n.getJSONObject("destination")
        val next = n.optJSONObject("next") ?: JSONObject()
        val geo = n.optJSONArray("geometry") ?: JSONArray()
        return Trip(
            name = dest.optString("name"),
            address = dest.optString("address"),
            lat = dest.getDouble("lat"),
            lon = dest.getDouble("lon"),
            arrived = n.optBoolean("arrived"),
            remainingM = n.optInt("remaining_m"),
            etaS = n.optInt("eta_s"),
            nextInstruction = next.optString("instruction"),
            nextDistanceM = next.optInt("distance_to_m"),
            geometry = (0 until geo.length()).map { i -> geo.getJSONArray(i).let { it.getDouble(0) to it.getDouble(1) } },
            progressIndex = n.optInt("progress_index"),
        )
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        val http: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }
}
