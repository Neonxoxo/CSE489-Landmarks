package com.cse489.landmarks.ui

import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.cse489.landmarks.data.LandmarkEntity
import com.cse489.landmarks.util.fetchCurrentLocation
import com.cse489.landmarks.util.hasLocationPermission
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Collects a state flow only while the fragment's view is visible. */
fun <T> Fragment.collectFlow(flow: StateFlow<T>, onEach: (T) -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect { onEach(it) }
        }
    }
}

fun Fragment.observeMessages(vm: LandmarkViewModel) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm.messages.collect {
                Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Gets the GPS position and queues a visit for the landmark. The UI thread is never blocked. */
fun Fragment.visitWithGps(vm: LandmarkViewModel, landmark: LandmarkEntity) {
    val context = requireContext()
    if (!hasLocationPermission(context)) {
        Toast.makeText(context, "Location permission is needed to visit a landmark", Toast.LENGTH_LONG).show()
        return
    }
    fetchCurrentLocation(context) { location ->
        if (location == null) {
            Toast.makeText(context, "Could not get your GPS location", Toast.LENGTH_LONG).show()
        } else {
            vm.queueVisit(landmark.id, location.latitude, location.longitude)
        }
    }
}
