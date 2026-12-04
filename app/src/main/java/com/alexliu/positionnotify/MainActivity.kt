package com.alexliu.positionnotify

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.alexliu.positionnotify.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var store: PlaceStore
    private lateinit var adapter: PlaceAdapter

    private val foregroundPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh(); if (Permissions.hasFineLocation(this)) askBackgroundLocation() }

    private val backgroundPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        binding.appBar.padTopForSystemBars()
        binding.list.padBottomForSystemBarsAndKeyboard()
        binding.addButton.marginBottomForSystemBars()
        store = PlaceStore(this)
        Notifier.createChannel(this)

        adapter = PlaceAdapter(
            onClick = { startActivity(EditPlaceActivity.intent(this, it.id)) },
            onToggle = { place, enabled -> store.upsert(place.copy(enabled = enabled)); refresh() },
        )
        binding.list.adapter = adapter
        binding.addButton.setOnClickListener { startActivity(EditPlaceActivity.intent(this, null)) }
        binding.permissionButton.setOnClickListener { requestPermissions() }

        if (!Permissions.hasBackgroundLocation(this) || !Permissions.hasNotifications(this)) {
            requestPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val places = store.all()
        adapter.submit(places)
        binding.empty.visibility = if (places.isEmpty()) View.VISIBLE else View.GONE

        val ready = Permissions.hasBackgroundLocation(this) && Permissions.hasNotifications(this)
        binding.permissionCard.visibility = if (ready) View.GONE else View.VISIBLE
        if (!ready) {
            binding.status.text = ""
            return
        }
        lifecycleScope.launch {
            val result = GeofenceRegistrar.sync(this@MainActivity)
            binding.status.text = result.fold(
                onSuccess = { getString(R.string.status_monitoring, it) },
                onFailure = { getString(R.string.status_error, it.message ?: it.javaClass.simpleName) },
            )
        }
    }

    private fun requestPermissions() {
        if (Permissions.hasFineLocation(this) && Permissions.hasNotifications(this)) {
            askBackgroundLocation()
            return
        }
        val wanted = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted += Manifest.permission.POST_NOTIFICATIONS
        }
        foregroundPermissions.launch(wanted.toTypedArray())
    }

    private fun askBackgroundLocation() {
        if (Permissions.hasBackgroundLocation(this)) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.background_title)
            .setMessage(R.string.background_message)
            .setPositiveButton(R.string.go_settings) { _, _ ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    backgroundPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                } else {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    )
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
