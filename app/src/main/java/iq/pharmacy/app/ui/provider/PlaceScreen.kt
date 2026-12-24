package iq.pharmacy.app.ui.provider

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.GeoPoint
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.LocationSheet
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.place
import iq.pharmacy.app.ui.components.placeFields
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.patient.MissingScreen

/** موقع العيادة أو الصيدلية المفتوحة الآن. */
@Composable
fun PlaceScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val account = state.providerAccount ?: return MissingScreen()
    var governorate by rememberSaveable { mutableStateOf(account.governorate) }
    var area by rememberSaveable { mutableStateOf(account.area) }
    var landmark by rememberSaveable { mutableStateOf(account.landmark) }
    var point by rememberSaveable { mutableStateOf(account.point?.text.orEmpty()) }
    var metres by rememberSaveable { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }

    AppScreen(
        title = "موقع ${account.type.place}",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ الموقع",
                {
                    store.setPlace(governorate, area, landmark, GeoPoint.parse(point))
                    message("حُفظ الموقع، ويراه المراجعون في صفحتك")
                    router.back()
                },
                Modifier.fillMaxWidth(),
                large = true,
            )
        },
    ) {
        placeFields(
            account.type, governorate, area, landmark, GeoPoint.parse(point), metres,
            onFound = { found, name ->
                point = found.point.text
                metres = found.metres
                governorate = name.governorate
                area = name.area
            },
            onPickArea = { picking = true },
            onLandmark = { landmark = it },
        )
    }
    if (picking) {
        LocationSheet(governorate, area, { picking = false }) { newGovernorate, newArea ->
            governorate = newGovernorate
            area = newArea
        }
    }
}
