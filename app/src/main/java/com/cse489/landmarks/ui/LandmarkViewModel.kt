package com.cse489.landmarks.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cse489.landmarks.App
import com.cse489.landmarks.data.LandmarkEntity
import com.cse489.landmarks.data.VisitEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class LandmarkViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as App).repo

    val landmarks: StateFlow<List<LandmarkEntity>> =
        repo.landmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val visits: StateFlow<List<VisitEntity>> =
        repo.visits.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** One-shot success or error messages shown as Toasts by the visible screen. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    init {
        refresh()
    }

    fun refresh() = launchAction(null) {
        repo.refreshLandmarks()?.let { "Showing saved data. $it" }
    }

    fun queueVisit(landmarkId: Int, lat: Double, lon: Double) =
        launchAction("Visit saved. Its distance will appear in Activity when the server finishes.") {
            repo.queueVisit(landmarkId, lat, lon)
        }

    fun create(title: String, lat: Double, lon: Double, image: File?, mime: String?) =
        launchAction("Landmark created") { repo.createLandmark(title, lat, lon, image, mime) }

    fun delete(id: Int) = launchAction("Landmark deleted") { repo.deleteLandmark(id) }

    fun restoreLast() = launchAction("Landmark restored") { repo.restoreLast() }

    /** Runs a repository call; a returned error is shown instead of the success text. */
    private fun launchAction(success: String?, block: suspend () -> String?): Job =
        viewModelScope.launch {
            val text = block() ?: success
            if (text != null) messages.emit(text)
        }
}
