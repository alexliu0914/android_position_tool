package com.alexliu.positionnotify

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.alexliu.positionnotify.databinding.ItemPlaceBinding
import java.util.Locale

class PlaceAdapter(
    private val onClick: (Place) -> Unit,
    private val onToggle: (Place, Boolean) -> Unit,
) : RecyclerView.Adapter<PlaceAdapter.Holder>() {

    private var places: List<Place> = emptyList()

    fun submit(list: List<Place>) {
        places = list
        notifyDataSetChanged()
    }

    override fun getItemCount() = places.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPlaceBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val place = places[position]
        val b = holder.binding
        val context = b.root.context
        b.name.text = place.name
        val coords = "%.6f, %.6f".format(Locale.US, place.latitude, place.longitude)
        b.detail.text = listOf(place.address, coords, context.getString(R.string.radius_label, place.radiusMeters.toInt()))
            .filter { it.isNotBlank() }
            .joinToString("\n")
        b.enabled.setOnCheckedChangeListener(null)
        b.enabled.isChecked = place.enabled
        b.enabled.setOnCheckedChangeListener { _, checked -> onToggle(place, checked) }
        b.root.setOnClickListener { onClick(place) }
    }

    class Holder(val binding: ItemPlaceBinding) : RecyclerView.ViewHolder(binding.root)
}
