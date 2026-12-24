package iq.pharmacy.app

import android.app.Application
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import iq.pharmacy.app.data.AppContainer
import iq.pharmacy.app.data.Notifications
import iq.pharmacy.app.ui.navigation.AppNavigation
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.theme.PharmacyTheme
import iq.pharmacy.app.ui.theme.isDark

class PharmacyApplication : Application() {
    /** يُنشأ عند أول حاجة إليه، لأن أندرويد قد يطلب إرسال تذكير قبل اكتمال التشغيل. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        container.start()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // بعض الهواتف تقلب ألوان التطبيقات تلقائياً، وللتطبيق وضعه الداكن الخاص
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.decorView.isForceDarkAllowed = false
        val container = (application as PharmacyApplication).container
        // عند فتح التطبيق من إشعار، سواء كان مغلقاً أو يعمل في الخلفية
        if (savedInstanceState == null) container.opened.value = intent?.getStringExtra(Notifications.OPEN).orEmpty()
        addOnNewIntentListener { container.opened.value = it.getStringExtra(Notifications.OPEN).orEmpty() }
        setContent {
            val state by container.store.state.collectAsStateWithLifecycle()
            val dark = isDark(state.appearance)
            // ساعة الهاتف وبطاريته تبقى واضحة حتى لو خالف المظهر المختار إعداد الهاتف
            LaunchedEffect(dark) {
                val clear = Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            PharmacyTheme(dark) {
                CompositionLocalProvider(LocalApp provides container) { AppNavigation() }
            }
        }
    }
}
