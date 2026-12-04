package com.cse489.landmarks

import android.app.Application
import androidx.room.Room
import com.cse489.landmarks.data.AppDatabase
import com.cse489.landmarks.data.LandmarkRepository
import org.osmdroid.config.Configuration

class App : Application() {

    val repo: LandmarkRepository by lazy {
        val db = Room.databaseBuilder(this, AppDatabase::class.java, "landmarks.db").build()
        LandmarkRepository(this, db)
    }

    override fun onCreate() {
        super.onCreate()
        // osmdroid needs a user agent so OpenStreetMap tile servers accept requests.
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName
    }
}
