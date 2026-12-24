package iq.pharmacy.app.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.AppStore
import java.io.File
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** ما يحتاجه التطبيق كله طوال عمله: البيانات والصور والموقع والتذكير. */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val file = StateFile(context)

    val store = AppStore(file.read() ?: AppState(), Clock.systemDefaultZone())
    val images = ImageStore(context)
    val location = LocationReader(context)
    val reminders = Reminders(context, store)

    /** ما ضغطه المستخدم في الإشعار، وتفتحه الواجهة حالما تظهر. */
    val opened = MutableStateFlow("")

    fun start() {
        scope.launch {
            store.state.drop(1).conflate().collect { save() }
        }
        scope.launch {
            store.state
                .map { Triple(it.remindersOn, it.bookings, it.treatments) }
                .distinctUntilChanged()
                .collect { reminders.sync() }
        }
    }

    @Synchronized
    fun save() = file.write(store.state.value)

    fun deleteEverything() {
        store.deleteEverything()
        images.clear()
    }
}

/** يحفظ حالة التطبيق في ملف واحد داخل مساحة التطبيق الخاصة على الهاتف. */
class StateFile(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "state.json"))
    private val json = Json { ignoreUnknownKeys = true }

    fun read(): AppState? {
        if (!file.baseFile.exists()) return null
        return try {
            json.decodeFromString(AppState.serializer(), file.readFully().decodeToString())
        } catch (error: IOException) {
            Log.w(TAG, "Could not read the saved state", error)
            null
        } catch (error: SerializationException) {
            Log.w(TAG, "The saved state is not readable", error)
            null
        }
    }

    fun write(state: AppState) {
        val stream = try {
            file.startWrite()
        } catch (error: IOException) {
            Log.w(TAG, "Could not save the state", error)
            return
        }
        try {
            stream.write(json.encodeToString(AppState.serializer(), state).encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: IOException) {
            file.failWrite(stream)
            Log.w(TAG, "Could not save the state", error)
        }
    }

    private companion object {
        const val TAG = "StateFile"
    }
}
