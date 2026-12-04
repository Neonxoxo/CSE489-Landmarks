package com.cse489.landmarks.data

import android.util.Log
import okhttp3.Interceptor
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

const val BASE_URL = "https://labs.anontech.info/cse489/exm3/"
const val STUDENT_KEY = "23301518"

const val ACTION_GET = "get_landmarks"
const val ACTION_VISIT = "visit_landmark"
const val ACTION_JOB = "get_job_status"
const val ACTION_CREATE = "create_landmark"
const val ACTION_DELETE = "delete_landmark"
const val ACTION_RESTORE = "restore_landmark"

// Response/request models. Fields are nullable because Gson fills missing JSON fields with null.
data class LandmarkDto(
    val id: Int,
    val title: String?,
    val lat: Double?,
    val lon: Double?,
    val image: String?,
    val score: Double?,
    val visit_count: Int?,
    val avg_distance: Double?
)

data class VisitRequest(val landmark_id: Int, val user_lat: Double, val user_lon: Double)
data class VisitResponse(val job_id: Int?, val status: String?)
// status is "pending", "done" (with distance) or "failed" (with error).
data class JobStatusDto(val job_id: Int?, val status: String?, val distance: Double?, val error: String?)

interface LandmarkApi {
    @GET("api.php")
    suspend fun getLandmarks(
        @Query("action") action: String,
        @Query("key") key: String
    ): Response<List<LandmarkDto>>

    @POST("api.php")
    suspend fun visitLandmark(
        @Query("action") action: String,
        @Query("key") key: String,
        @Body body: VisitRequest
    ): Response<VisitResponse>

    @GET("api.php")
    suspend fun getJobStatus(
        @Query("action") action: String,
        @Query("key") key: String,
        @Query("job_id") jobId: Int
    ): Response<JobStatusDto>

    // Must be multipart/form-data, otherwise the server's $_FILES is empty.
    @Multipart
    @POST("api.php")
    suspend fun createLandmark(
        @Query("action") action: String,
        @Query("key") key: String,
        @Part("title") title: RequestBody,
        @Part("lat") lat: RequestBody,
        @Part("lon") lon: RequestBody,
        @Part image: MultipartBody.Part?
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api.php")
    suspend fun deleteLandmark(
        @Query("action") action: String,
        @Query("key") key: String,
        @Field("id") id: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api.php")
    suspend fun restoreLandmark(
        @Query("action") action: String,
        @Query("key") key: String,
        @Field("id") id: Int
    ): Response<ResponseBody>
}

object ApiClient {
    // Debug logging: filter Logcat by the tag "LANDMARKS" to see each request and reply.
    private val logger = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        val reply = response.peekBody(2048).string()
        val url = request.url.toString().replace(STUDENT_KEY, "***")
        Log.d("LANDMARKS", "${request.method} $url -> ${response.code} $reply")
        response
    }

    val api: LandmarkApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(
                OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .addInterceptor(logger)
                    .build()
            )
            .build()
            .create(LandmarkApi::class.java)
    }
}

// Image paths from the API are relative to the exm3 folder (e.g. "uploads/123.jpg").
fun imageUrl(path: String?): String? {
    if (path.isNullOrBlank()) return null
    return if (path.startsWith("http")) path else BASE_URL + path.trimStart('/')
}
