package com.cse489.landmarks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.cse489.landmarks.R
import com.cse489.landmarks.data.STATUS_DONE
import com.cse489.landmarks.data.STATUS_FAILED
import com.cse489.landmarks.data.STATUS_PENDING
import com.cse489.landmarks.data.STATUS_QUEUED
import com.cse489.landmarks.data.VisitEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ActivityFragment : Fragment(R.layout.fragment_activity) {

    private val vm: LandmarkViewModel by activityViewModels()
    private val visitAdapter = VisitAdapter()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = visitAdapter
        }
        collectFlow(vm.visits) { visitAdapter.submitList(it) }
        observeMessages(vm)
    }
}

class VisitAdapter : ListAdapter<VisitEntity, VisitAdapter.VH>(DIFF) {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.title)
        val time: TextView = view.findViewById(R.id.time)
        val detail: TextView = view.findViewById(R.id.detail)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_visit, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val visit = getItem(position)
        holder.title.text = visit.landmarkTitle
        holder.time.text = FORMAT.format(Date(visit.visitedAt))
        holder.detail.text = when (visit.status) {
            STATUS_DONE -> visit.distance?.let { "Distance: %.2f m".format(it) } ?: "Done (no distance)"
            STATUS_PENDING -> "Waiting for the server..."
            STATUS_QUEUED -> "Saved offline, will sync when online"
            STATUS_FAILED -> "Failed: ${visit.message ?: "unknown error"}"
            else -> visit.status
        }
    }

    companion object {
        private val FORMAT = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

        val DIFF = object : DiffUtil.ItemCallback<VisitEntity>() {
            override fun areItemsTheSame(a: VisitEntity, b: VisitEntity) = a.id == b.id
            override fun areContentsTheSame(a: VisitEntity, b: VisitEntity) = a == b
        }
    }
}
