package com.oabdullo.launcher.core.connect

import org.json.JSONObject

/** What the cloud backend knows about this car, refreshed about once a second. */
data class CloudVehicleState(
    val receivedAtMs: Long,
    val lat: Double,
    val lon: Double,
    val headingDeg: Float,
    val speedMps: Float,
    val gear: String,
    val weather: CloudWeather?,
    val navigation: CloudNavigation?,
)

data class CloudWeather(
    val location: String,
    val tempF: Int,
    val tempC: Int,
    val condition: String,
    /** sun | partly-cloudy | cloud | rain | storm | snow */
    val icon: String,
    val attribution: String,
)

data class CloudNavigation(
    val destinationName: String,
    val destinationAddress: String,
    val destinationLat: Double,
    val destinationLon: Double,
    val arrived: Boolean,
    val remainingM: Int,
    val etaS: Int,
    val next: NavStep,
    val then: NavStep?,
    /** Route polyline as (lat, lon) pairs. */
    val geometry: List<Pair<Double, Double>>,
    /** Index into [geometry] of the car's current position. */
    val progressIndex: Int,
    /** "osrm" or "straight-line". */
    val source: String,
)

data class NavStep(
    val instruction: String,
    /** OSRM maneuver type: depart | turn | arrive | merge | roundabout ... */
    val maneuver: String,
    /** left | right | slight left | straight | uturn ... */
    val modifier: String,
    val street: String,
    /** Distance from the car to this maneuver (only set on the next step). */
    val distanceToM: Int,
)

/** A Remote Connect command sent from the phone app / dashboard to the car. */
data class RemoteCommand(
    val id: Int,
    val type: String,
    val label: String,
    val params: JSONObject,
)

internal object ConnectedJson {
    fun vehicle(d: JSONObject, now: Long) = CloudVehicleState(
        receivedAtMs = now,
        lat = d.getJSONObject("position").getDouble("lat"),
        lon = d.getJSONObject("position").getDouble("lon"),
        headingDeg = d.getJSONObject("position").optDouble("heading", 0.0).toFloat(),
        speedMps = d.optDouble("speed_mps", 0.0).toFloat(),
        gear = d.optString("gear", "P"),
        weather = d.optJSONObject("weather")?.let(::weather),
        navigation = d.optJSONObject("navigation")?.let(::navigation),
    )

    private fun weather(w: JSONObject) = CloudWeather(
        location = w.optString("location"),
        tempF = w.optInt("temp_f"),
        tempC = w.optInt("temp_c"),
        condition = w.optString("condition"),
        icon = w.optString("icon", "sun"),
        attribution = w.optString("attribution"),
    )

    private fun navigation(n: JSONObject): CloudNavigation {
        val dest = n.getJSONObject("destination")
        val geo = n.optJSONArray("geometry")
        val points = (0 until (geo?.length() ?: 0)).map { i ->
            val p = geo!!.getJSONArray(i)
            p.getDouble(0) to p.getDouble(1)
        }
        return CloudNavigation(
            destinationName = dest.optString("name"),
            destinationAddress = dest.optString("address"),
            destinationLat = dest.optDouble("lat"),
            destinationLon = dest.optDouble("lon"),
            arrived = n.optBoolean("arrived"),
            remainingM = n.optInt("remaining_m"),
            etaS = n.optInt("eta_s"),
            next = step(n.getJSONObject("next")),
            then = n.optJSONObject("then")?.let(::step),
            geometry = points,
            progressIndex = n.optInt("progress_index"),
            source = n.optString("source"),
        )
    }

    private fun step(s: JSONObject) = NavStep(
        instruction = s.optString("instruction"),
        maneuver = s.optString("maneuver"),
        modifier = s.optString("modifier"),
        street = s.optString("street"),
        distanceToM = s.optInt("distance_to_m"),
    )

    fun command(c: JSONObject) = RemoteCommand(
        id = c.getInt("id"),
        type = c.getString("type"),
        label = c.optString("label", c.getString("type")),
        params = c.optJSONObject("params") ?: JSONObject(),
    )
}
