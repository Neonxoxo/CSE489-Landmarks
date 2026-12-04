package com.cse489.landmarks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.cse489.landmarks.R
import com.cse489.landmarks.data.LandmarkEntity
import com.cse489.landmarks.data.imageUrl

class LandmarksFragment : Fragment(R.layout.fragment_landmarks) {

    private val vm: LandmarkViewModel by activityViewModels()
    private val landmarkAdapter = LandmarkAdapter { landmark -> visitWithGps(vm, landmark) }
    private var all: List<LandmarkEntity> = emptyList()
    private var sortDesc = true
    private lateinit var minInput: EditText
    private lateinit var sortButton: Button

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        minInput = view.findViewById(R.id.minScore)
        sortButton = view.findViewById(R.id.sortBtn)

        view.findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = landmarkAdapter
        }

        minInput.doAfterTextChanged { render() }
        sortButton.setOnClickListener {
            sortDesc = !sortDesc
            render()
        }
        view.findViewById<Button>(R.id.refreshBtn).setOnClickListener { vm.refresh() }

        collectFlow(vm.landmarks) {
            all = it
            render()
        }
        observeMessages(vm)
    }

    /** Applies the minimum-score filter and the score sort to the cached landmarks. */
    private fun render() {
        val min = minInput.text.toString().toDoubleOrNull()
        val filtered = all.filter { min == null || it.score >= min }
        val sorted = if (sortDesc) filtered.sortedByDescending { it.score } else filtered.sortedBy { it.score }
        sortButton.text = if (sortDesc) "Sort: high to low" else "Sort: low to high"
        landmarkAdapter.submitList(sorted)
    }
}

class LandmarkAdapter(private val onVisit: (LandmarkEntity) -> Unit) :
    ListAdapter<LandmarkEntity, LandmarkAdapter.VH>(DIFF) {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.image)
        val title: TextView = view.findViewById(R.id.title)
        val score: TextView = view.findViewById(R.id.score)
        val visit: Button = view.findViewById(R.id.visitBtn)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_landmark, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val landmark = getItem(position)
        holder.title.text = landmark.title
        holder.score.text = "Score: %.1f".format(landmark.score)
        // Coil keeps a disk cache, so images still show when offline.
        holder.image.load(imageUrl(landmark.image)) {
            placeholder(android.R.drawable.ic_menu_gallery)
            error(android.R.drawable.ic_menu_gallery)
        }
        holder.visit.setOnClickListener { onVisit(landmark) }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<LandmarkEntity>() {
            override fun areItemsTheSame(a: LandmarkEntity, b: LandmarkEntity) = a.id == b.id
            override fun areContentsTheSame(a: LandmarkEntity, b: LandmarkEntity) = a == b
        }
    }
}
