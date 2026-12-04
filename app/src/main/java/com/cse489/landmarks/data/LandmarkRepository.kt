package com.cse489.landmarks.data

import android.content.Context
import com.cse489.landmarks.work.VisitSyncWorker
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import java.io.File
import java.io.IOException

/**
 * Single source of truth for the UI: the Room cache is what screens observe.
 * Network calls refresh the cache; visits are written locally first and synced by WorkManager.
 */
class LandmarkRepository(context: Context, private val db: AppDatabase) {

    private val appContext = context.applicationContext
    private val api = ApiClient.api
    private val prefs = appContext.getSharedPreferences("landmark_prefs", Context.MODE_PRIVATE)

    val landmarks: Flow<List<LandmarkEntity>> = db.landmarkDao().observeAll()
    val visits: Flow<List<VisitEntity>> = db.visitDao().observeAll()

    /** Returns null on success, otherwise a readable error. Cached data stays usable. */
    suspend fun refreshLandmarks(): String? = guarded {
        val res = api.getLandmarks(ACTION_GET, STUDENT_KEY)
        if (res.isSuccessful) {
            db.landmarkDao().replaceAll((res.body() ?: emptyList()).map { it.toEntity() })
            null
        } else {
            httpError(res)
        }
    }

    /** Saves the visit locally and lets WorkManager submit it when the network is available. */
    suspend fun queueVisit(landmarkId: Int, lat: Double, lon: Double): String? {
        val landmark = db.landmarkDao().get(landmarkId) ?: return "This landmark no longer exists"
        db.visitDao().insert(
            VisitEntity(
                landmarkId = landmark.id,
                landmarkTitle = landmark.title,
                userLat = lat,
                userLon = lon,
                visitedAt = System.currentTimeMillis(),
                status = STATUS_QUEUED
            )
        )
        VisitSyncWorker.enqueue(appContext)
        return null
    }

    /**
     * Submits queued visits and polls pending jobs. Returns true only when nothing is left in flight.
     * Throws IOException on network trouble so WorkManager retries with backoff.
     */
    suspend fun syncVisits(): Boolean {
        val dao = db.visitDao()

        for (visit in dao.byStatus(STATUS_QUEUED)) {
            val res = api.visitLandmark(
                ACTION_VISIT,
                STUDENT_KEY,
                VisitRequest(visit.landmarkId, visit.userLat, visit.userLon)
            )
            val body = res.body()
            if (res.isSuccessful && body != null && body.job_id != null) {
                dao.update(visit.copy(status = STATUS_PENDING, jobId = body.job_id))
            } else {
                failOrRetry(visit, res)
            }
        }

        var allResolved = true
        for (visit in dao.byStatus(STATUS_PENDING)) {
            val jobId = visit.jobId ?: continue
            val res = api.getJobStatus(ACTION_JOB, STUDENT_KEY, jobId)
            val body = res.body()
            when {
                res.isSuccessful && body != null && body.status == "done" ->
                    dao.update(visit.copy(status = STATUS_DONE, distance = body.distance))
                res.isSuccessful && body != null && body.status == "failed" ->
                    dao.update(visit.copy(status = STATUS_FAILED, message = body.error ?: "The server could not process this visit"))
                res.isSuccessful -> allResolved = false
                else -> failOrRetry(visit, res)
            }
        }

        // A visit queued while this run was in progress must not be left behind.
        return allResolved && dao.byStatus(STATUS_QUEUED).isEmpty()
    }

    suspend fun createLandmark(title: String, lat: Double, lon: Double, image: File?, mime: String?): String? =
        guarded {
            val text = "text/plain".toMediaType()
            val imagePart = image?.let {
                MultipartBody.Part.createFormData(
                    "image", it.name, it.asRequestBody((mime ?: "image/jpeg").toMediaType())
                )
            }
            val res = api.createLandmark(
                ACTION_CREATE,
                STUDENT_KEY,
                title.toRequestBody(text),
                lat.toString().toRequestBody(text),
                lon.toString().toRequestBody(text),
                imagePart
            )
            if (res.isSuccessful) refreshLandmarks() else httpError(res)
        }

    suspend fun deleteLandmark(id: Int): String? = guarded {
        val res = api.deleteLandmark(ACTION_DELETE, STUDENT_KEY, id)
        if (res.isSuccessful) {
            prefs.edit().putInt(KEY_LAST_DELETED, id).apply()
            db.landmarkDao().remove(id)
            refreshLandmarks()
        } else {
            httpError(res)
        }
    }

    suspend fun restoreLast(): String? {
        val id = prefs.getInt(KEY_LAST_DELETED, -1)
        if (id < 0) return "Nothing has been deleted from this app yet"
        return guarded {
            val res = api.restoreLandmark(ACTION_RESTORE, STUDENT_KEY, id)
            if (res.isSuccessful) {
                prefs.edit().remove(KEY_LAST_DELETED).apply()
                refreshLandmarks()
            } else {
                httpError(res)
            }
        }
    }

    private suspend fun guarded(block: suspend () -> String?): String? = try {
        block()
    } catch (e: IOException) {
        "Could not reach the server. Check your connection, or try again later."
    } catch (e: Exception) {
        e.message ?: "Unexpected error"
    }

    /**
     * Permanent errors (bad key, missing landmark or job, bad request) mark the visit failed.
     * Anything else, such as a web-server block or a 5xx, throws so WorkManager retries later.
     */
    private suspend fun failOrRetry(visit: VisitEntity, res: Response<*>) {
        val error = httpError(res)
        val permanent = res.code() == 400 || res.code() == 404 || error == KEY_ERROR
        if (!permanent) throw IOException(error)
        db.visitDao().update(visit.copy(status = STATUS_FAILED, message = error))
    }

    /**
     * The exam API answers a bad key with JSON {"error":"invalid_or_expired_key"}.
     * A 403 without that text comes from the web server itself (nginx), not from the key check.
     */
    private fun httpError(res: Response<*>): String {
        val body = res.errorBody()?.string().orEmpty()
        return when {
            res.code() == 403 && body.contains("invalid_or_expired_key") -> KEY_ERROR
            res.code() == 403 -> "The server refused the request (403 Forbidden). Try again later or from another network."
            res.code() == 404 -> "Not found on server"
            else -> "Server error (${res.code()})"
        }
    }

    private fun LandmarkDto.toEntity() = LandmarkEntity(
        id = id,
        title = title ?: "Untitled",
        lat = lat ?: 0.0,
        lon = lon ?: 0.0,
        image = image,
        score = score ?: 0.0,
        visitCount = visit_count ?: 0,
        avgDistance = avg_distance
    )

    private companion object {
        const val KEY_LAST_DELETED = "last_deleted_id"
        const val KEY_ERROR = "Invalid or expired student key"
    }
}
