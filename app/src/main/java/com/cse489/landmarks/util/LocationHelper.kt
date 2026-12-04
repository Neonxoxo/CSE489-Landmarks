package com.cse489.landmarks.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
}

/** Asks for a fresh GPS fix, falling back to the last known location. Callback gets null if neither exists. */
@SuppressLint("MissingPermission")
fun fetchCurrentLocation(context: Context, onResult: (Location?) -> Unit) {
    val client = LocationServices.getFusedLocationProviderClient(context)
    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
        .addOnSuccessListener { fresh ->
            if (fresh != null) {
                onResult(fresh)
            } else {
                client.lastLocation.addOnCompleteListener { task ->
                    onResult(if (task.isSuccessful) task.result else null)
                }
            }
        }
        .addOnFailureListener { onResult(null) }
}
