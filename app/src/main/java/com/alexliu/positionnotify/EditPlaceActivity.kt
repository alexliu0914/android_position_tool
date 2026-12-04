package com.alexliu.positionnotify

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.alexliu.positionnotify.databinding.ActivityEditPlaceBinding
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

class EditPlaceActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEditPlaceBinding
    private lateinit var store: PlaceStore
    private var existing: Place? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityEditPlaceBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        binding.appBar.padTopForSystemBars()
        binding.scroll.padBottomForSystemBarsAndKeyboard()
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        store = PlaceStore(this)
        existing = intent.getStringExtra(EXTRA_ID)?.let(store::get)
        setTitle(if (existing == null) R.string.add_place else R.string.edit_place)

        if (savedInstanceState == null) {
            val p = existing
            if (p != null) {
                binding.name.setText(p.name)
                binding.address.setText(p.address)
                binding.latitude.setText(p.latitude.toString())
                binding.longitude.setText(p.longitude.toString())
                binding.radius.setText(p.radiusMeters.toInt().toString())
                binding.enabled.isChecked = p.enabled
            } else {
                binding.radius.setText(Place.DEFAULT_RADIUS.toInt().toString())
                binding.enabled.isChecked = true
            }
        }

        binding.lookupButton.setOnClickListener { lookupAddress() }
        binding.currentButton.setOnClickListener { useCurrentLocation() }
        binding.saveButton.setOnClickListener { save() }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (existing != null) menuInflater.inflate(R.menu.edit_place, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> { finish(); true }
        R.id.action_delete -> { confirmDelete(); true }
        else -> super.onOptionsItemSelected(item)
    }

    private fun lookupAddress() {
        val query = binding.address.text.toString().trim()
        if (query.isEmpty()) {
            binding.addressLayout.error = getString(R.string.error_address_empty)
            return
        }
        binding.addressLayout.error = null
        if (!Geocoder.isPresent()) return toast(R.string.error_no_geocoder)
        busy(true)
        lifecycleScope.launch {
            val address = geocode { geocoder, onResult ->
                geocodeByName(geocoder, query, onResult)
            }
            busy(false)
            if (address == null) return@launch toast(R.string.error_address_not_found)
            setCoordinates(address.latitude, address.longitude)
            toast(getString(R.string.found_address, address.getAddressLine(0) ?: query))
        }
    }

    @SuppressLint("MissingPermission")
    private fun useCurrentLocation() {
        if (!Permissions.hasFineLocation(this)) return toast(R.string.error_no_location_permission)
        busy(true)
        lifecycleScope.launch {
            val client = LocationServices.getFusedLocationProviderClient(this@EditPlaceActivity)
            val cancel = CancellationTokenSource()
            val location = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
                runCatching {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancel.token).await()
                }.getOrNull()
            } ?: runCatching { client.lastLocation.await() }.getOrNull()
            cancel.cancel()
            busy(false)
            if (location == null) return@launch toast(R.string.error_no_location)
            setCoordinates(location.latitude, location.longitude)

            // The coordinates are enough to save. Fill in the address in the background,
            // without blocking the form, and only if the user has not typed one meanwhile.
            if (!Geocoder.isPresent()) return@launch
            val typedBefore = binding.address.text.toString()
            val line = geocode { geocoder, onResult ->
                geocodeByLocation(geocoder, location.latitude, location.longitude, onResult)
            }?.getAddressLine(0)
            if (line != null && binding.address.text.toString() == typedBefore) {
                binding.address.setText(line)
            }
        }
    }

    /**
     * Runs one Geocoder query and gives the first result, or null on error or after
     * [GEOCODE_TIMEOUT_MS]. The blocking API used before Android 13 cannot be
     * interrupted, so it runs outside this coroutine's scope and is simply abandoned
     * on timeout.
     */
    private suspend fun geocode(query: (Geocoder, (List<Address>) -> Unit) -> Unit): Address? {
        val geocoder = Geocoder(this, Locale.getDefault())
        val result = CompletableDeferred<List<Address>>()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { query(geocoder) { result.complete(it) } }
                .onFailure { result.complete(emptyList()) }
        }
        return withTimeoutOrNull(GEOCODE_TIMEOUT_MS) { result.await() }?.firstOrNull()
    }

    @Suppress("DEPRECATION")
    private fun geocodeByName(geocoder: Geocoder, name: String, onResult: (List<Address>) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocoder.getFromLocationName(name, 1, listener(onResult))
        } else {
            onResult(geocoder.getFromLocationName(name, 1).orEmpty())
        }
    }

    @Suppress("DEPRECATION")
    private fun geocodeByLocation(geocoder: Geocoder, lat: Double, lng: Double, onResult: (List<Address>) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocoder.getFromLocation(lat, lng, 1, listener(onResult))
        } else {
            onResult(geocoder.getFromLocation(lat, lng, 1).orEmpty())
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun listener(onResult: (List<Address>) -> Unit) = object : Geocoder.GeocodeListener {
        override fun onGeocode(addresses: MutableList<Address>) = onResult(addresses)
        override fun onError(errorMessage: String?) = onResult(emptyList())
    }

    private fun setCoordinates(lat: Double, lng: Double) {
        binding.latitude.setText("%.6f".format(Locale.US, lat))
        binding.longitude.setText("%.6f".format(Locale.US, lng))
    }

    private fun save() {
        val name = binding.name.text.toString().trim()
        val lat = binding.latitude.text.toString().trim().toDoubleOrNull()
        val lng = binding.longitude.text.toString().trim().toDoubleOrNull()
        val radius = binding.radius.text.toString().trim().toFloatOrNull()

        binding.nameLayout.error = if (name.isEmpty()) getString(R.string.error_name_empty) else null
        binding.latitudeLayout.error =
            if (lat == null || lat !in -90.0..90.0) getString(R.string.error_latitude) else null
        binding.longitudeLayout.error =
            if (lng == null || lng !in -180.0..180.0) getString(R.string.error_longitude) else null
        binding.radiusLayout.error =
            if (radius == null || radius < MIN_RADIUS) getString(R.string.error_radius, MIN_RADIUS.toInt()) else null
        val firstError = listOf(binding.nameLayout, binding.latitudeLayout, binding.longitudeLayout, binding.radiusLayout)
            .firstOrNull { it.error != null }
        if (firstError != null) {
            firstError.requestFocus()
            return toast(firstError.error.toString())
        }

        val enabledCount = store.all().count { it.enabled && it.id != existing?.id }
        if (binding.enabled.isChecked && enabledCount >= GeofenceRegistrar.MAX_GEOFENCES) {
            return toast(getString(R.string.error_too_many, GeofenceRegistrar.MAX_GEOFENCES))
        }

        val base = existing ?: Place(name = name, address = "", latitude = 0.0, longitude = 0.0, radiusMeters = 0f)
        store.upsert(
            base.copy(
                name = name,
                address = binding.address.text.toString().trim(),
                latitude = lat!!,
                longitude = lng!!,
                radiusMeters = radius!!,
                enabled = binding.enabled.isChecked,
            )
        )
        finish() // MainActivity.onResume re-registers the geofences.
    }

    private fun confirmDelete() {
        val place = existing ?: return
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.confirm_delete, place.name))
            .setPositiveButton(R.string.delete) { _, _ -> store.delete(place.id); finish() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun busy(on: Boolean) {
        binding.progress.visibility = if (on) android.view.View.VISIBLE else android.view.View.GONE
        binding.lookupButton.isEnabled = !on
        binding.currentButton.isEnabled = !on
    }

    private fun toast(res: Int) = toast(getString(res))
    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val EXTRA_ID = "id"
        private const val MIN_RADIUS = 50f
        private const val LOCATION_TIMEOUT_MS = 15_000L
        private const val GEOCODE_TIMEOUT_MS = 10_000L

        fun intent(context: Context, id: String?) =
            Intent(context, EditPlaceActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
