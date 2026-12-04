package com.alexliu.positionnotify

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.tasks.await

/**
 * Replaces every geofence this app has with one per enabled place.
 * Call it after any change to the places, after boot, and after an app update.
 */
object GeofenceRegistrar {
    private const val TAG = "GeofenceRegistrar"

    // Android allows at most 100 geofences per app.
    const val MAX_GEOFENCES = 100

    @SuppressLint("MissingPermission")
    suspend fun sync(context: Context): Result<Int> = runCatching {
        if (!Permissions.hasBackgroundLocation(context)) {
            error(context.getString(R.string.error_no_background_permission))
        }
        val client = LocationServices.getGeofencingClient(context)
        val intent = pendingIntent(context)
        client.removeGeofences(intent).await()

        val places = PlaceStore(context).all().filter { it.enabled }.take(MAX_GEOFENCES)
        if (places.isEmpty()) return@runCatching 0

        val geofences = places.map {
            Geofence.Builder()
                .setRequestId(it.id)
                .setCircularRegion(it.latitude, it.longitude, it.radiusMeters)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
                .build()
        }
        val request = GeofencingRequest.Builder()
            // 0 = do not notify just because the phone is already inside when the
            // geofences are (re-)registered; only a real arrival triggers.
            .setInitialTrigger(0)
            .addGeofences(geofences)
            .build()
        client.addGeofences(request, intent).await()
        places.size
    }.onFailure { Log.w(TAG, "Geofence sync failed", it) }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java)
        // Play services fills in the event extras, so the intent must be mutable.
        return PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }
}
