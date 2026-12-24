package iq.pharmacy.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/** موقع الهاتف لصفحة الطوارئ. يُقرأ والصفحة مفتوحة فقط، ولا يُحفظ. */
class LocationReader(private val context: Context) {
    private val manager = ContextCompat.getSystemService(context, LocationManager::class.java)

    fun allowed(): Boolean = PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun turnedOn(): Boolean = manager != null && providers().isNotEmpty()

    private fun providers(): List<String> =
        manager?.getProviders(true).orEmpty().filter { it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER }

    @SuppressLint("MissingPermission")
    fun updates(): Flow<Location> = callbackFlow {
        // كائن كامل وليس دالة مختصرة: إصدارات أندرويد الأقدم من 11 تستدعي كل هذه الدوال
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(location)
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        if (allowed()) {
            providers().forEach { provider ->
                manager?.getLastKnownLocation(provider)?.takeIf { it.isRecent() }?.let { trySend(it) }
                manager?.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper())
            }
        }
        awaitClose { manager?.removeUpdates(listener) }
    }

    /** موقع قديم أخطر من عدم وجود موقع: قد يرسل الإسعاف إلى مكان غادره المتصل. */
    private fun Location.isRecent(): Boolean =
        SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos < TimeUnit.MINUTES.toNanos(1)

    /** اسم الشارع أو المنطقة إن عرفته خدمة الخرائط في الهاتف، وإلا null. */
    @Suppress("DEPRECATION")
    suspend fun addressOf(location: Location): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        try {
            Geocoder(context, Locale("ar", "IQ"))
                .getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()
                ?.getAddressLine(0)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    companion object {
        val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }
}
