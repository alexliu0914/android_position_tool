package com.alexliu.positionnotify

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Address
import android.location.Geocoder
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.alexliu.positionnotify.databinding.ActivityEditPlaceBinding
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

class EditPlaceActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEditPlaceBinding
    private lateinit var store: PlaceStore
    private var existing: Place? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditPlaceBinding.inflate(layoutInflater)
        setContentView(binding.root)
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
            val result = runCatching { geocode { it.getFromLocationName(query, 1) } }
            busy(false)
            val address = result.getOrNull()?.firstOrNull()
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
            val location = runCatching {
                LocationServices.getFusedLocationProviderClient(this@EditPlaceActivity)
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            }.getOrNull()
            if (location == null) {
                busy(false)
                return@launch toast(R.string.error_no_location)
            }
            setCoordinates(location.latitude, location.longitude)
            if (Geocoder.isPresent()) {
                val line = runCatching {
                    geocode { it.getFromLocation(location.latitude, location.longitude, 1) }
                }.getOrNull()?.firstOrNull()?.getAddressLine(0)
                if (line != null) binding.address.setText(line)
            }
            busy(false)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun geocode(block: (Geocoder) -> List<Address>?): List<Address> =
        withContext(Dispatchers.IO) {
            block(Geocoder(this@EditPlaceActivity, Locale.getDefault())).orEmpty()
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
        if (listOf(binding.nameLayout, binding.latitudeLayout, binding.longitudeLayout, binding.radiusLayout)
                .any { it.error != null }
        ) return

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
        binding.saveButton.isEnabled = !on
    }

    private fun toast(res: Int) = toast(getString(res))
    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val EXTRA_ID = "id"
        private const val MIN_RADIUS = 50f

        fun intent(context: Context, id: String?) =
            Intent(context, EditPlaceActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
