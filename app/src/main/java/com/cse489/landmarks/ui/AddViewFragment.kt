package com.cse489.landmarks.ui

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.cse489.landmarks.R
import com.cse489.landmarks.data.LandmarkEntity
import com.cse489.landmarks.util.fetchCurrentLocation
import com.cse489.landmarks.util.hasLocationPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val MAX_IMAGE_BYTES = 2L * 1024 * 1024

class AddViewFragment : Fragment(R.layout.fragment_addview) {

    private val vm: LandmarkViewModel by activityViewModels()
    private val manageAdapter = ManageAdapter { confirmDelete(it) }
    private var pickedUri: Uri? = null
    private var previewView: ImageView? = null
    private lateinit var titleInput: EditText
    private lateinit var latInput: EditText
    private lateinit var lonInput: EditText

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedUri = uri
            previewView?.setImageURI(uri)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        titleInput = view.findViewById(R.id.titleInput)
        latInput = view.findViewById(R.id.latInput)
        lonInput = view.findViewById(R.id.lonInput)
        previewView = view.findViewById(R.id.preview)

        view.findViewById<Button>(R.id.gpsBtn).setOnClickListener { fillGps() }
        view.findViewById<Button>(R.id.pickBtn).setOnClickListener {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        view.findViewById<Button>(R.id.submitBtn).setOnClickListener { submit() }
        view.findViewById<Button>(R.id.restoreBtn).setOnClickListener { vm.restoreLast() }

        view.findViewById<RecyclerView>(R.id.list).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = manageAdapter
        }

        collectFlow(vm.landmarks) { manageAdapter.submitList(it) }
        observeMessages(vm)

        // Auto-fetch the GPS position for a new entry.
        if (latInput.text.isEmpty()) fillGps()
    }

    private fun fillGps() {
        val context = requireContext()
        if (!hasLocationPermission(context)) return
        fetchCurrentLocation(context) { location ->
            if (location != null && isAdded) {
                latInput.setText(location.latitude.toString())
                lonInput.setText(location.longitude.toString())
            }
        }
    }

    private fun submit() {
        val title = titleInput.text.toString().trim()
        val lat = latInput.text.toString().toDoubleOrNull()
        val lon = lonInput.text.toString().toDoubleOrNull()
        if (title.isEmpty() || lat == null || lon == null) {
            showError("Enter a title and a valid latitude and longitude.")
            return
        }
        val uri = pickedUri
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val upload = uri?.let { withContext(Dispatchers.IO) { prepareUpload(it) } }
                vm.create(title, lat, lon, upload?.first, upload?.second)
            } catch (e: IOException) {
                showError(e.message ?: "Could not read the image")
            }
        }
    }

    /** Copies the picked image into the app cache so it can be uploaded as multipart/form-data. */
    private fun prepareUpload(uri: Uri): Pair<File, String> {
        val context = requireContext()
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
        val file = File(context.cacheDir, "upload_${System.currentTimeMillis()}.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { input.copyTo(it) }
        } ?: throw IOException("Could not read the image")
        if (file.length() > MAX_IMAGE_BYTES) {
            file.delete()
            throw IOException("Image is larger than 2 MB")
        }
        return file to mime
    }

    private fun confirmDelete(landmark: LandmarkEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete ${landmark.title}?")
            .setMessage("It will be hidden from the list. Restore brings back the most recently deleted landmark.")
            .setPositiveButton("Delete") { _, _ -> vm.delete(landmark.id) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showError(message: String) {
        AlertDialog.Builder(requireContext())
            .setTitle("Something went wrong")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
}

class ManageAdapter(private val onDelete: (LandmarkEntity) -> Unit) :
    ListAdapter<LandmarkEntity, ManageAdapter.VH>(LandmarkAdapter.DIFF) {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.title)
        val score: TextView = view.findViewById(R.id.score)
        val delete: Button = view.findViewById(R.id.deleteBtn)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_manage, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val landmark = getItem(position)
        holder.title.text = landmark.title
        holder.score.text = "Score: %.1f".format(landmark.score)
        holder.delete.setOnClickListener { onDelete(landmark) }
    }
}
