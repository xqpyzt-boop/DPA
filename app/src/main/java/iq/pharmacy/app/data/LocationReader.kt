package iq.pharmacy.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import iq.pharmacy.app.core.GeoPoint
import iq.pharmacy.app.core.PlaceName
import iq.pharmacy.app.core.Places
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** نقطة وجدها الـGPS، ودقتها بالأمتار، واسم مكانها. الاسم null إذا كانت خارج العراق. */
data class FoundPlace(val point: GeoPoint, val metres: Int, val name: PlaceName?)

/** موقع الهاتف. يُقرأ والتطبيق مفتوح فقط، ولا يُحفظ إلا ما حدده المستخدم بزر الـGPS. */
class LocationReader(private val context: Context) {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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

    /** ينتظر قراءة بالدقة المطلوبة، ثم يكتفي بأفضل ما وصل. null إذا لم تصل أي قراءة. */
    suspend fun find(goodMetres: Float, seconds: Int = 25): FoundPlace? {
        var best: Location? = null
        withTimeoutOrNull(seconds * 1_000L) {
            updates().first { fresh ->
                if (fresh.accuracy <= (best?.accuracy ?: Float.MAX_VALUE)) best = fresh
                fresh.accuracy <= goodMetres
            }
        }
        val found = best ?: return null
        val point = GeoPoint(found.latitude, found.longitude)
        // خدمة الخرائط قد لا تجيب بلا إنترنت، فلا ننتظرها طويلاً
        val asked = background.async { mapAddress(found) }
        val address = withTimeoutOrNull(4_000L) { asked.await() }
        val district = address?.subLocality ?: address?.locality?.takeIf { it != address.adminArea }
        return FoundPlace(point, found.accuracy.toInt().coerceAtLeast(1), Places.nameOf(point, address?.adminArea.orEmpty(), district.orEmpty()))
    }

    /** اسم الشارع أو المنطقة إن عرفته خدمة الخرائط في الهاتف، وإلا null. */
    suspend fun addressOf(location: Location): String? = withContext(Dispatchers.IO) { mapAddress(location)?.getAddressLine(0) }

    @Suppress("DEPRECATION")
    private fun mapAddress(location: Location): Address? {
        if (!Geocoder.isPresent()) return null
        return try {
            Geocoder(context, Locale("ar", "IQ"))
                .getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()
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
