package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.DemoCatalog
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Offer
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.offers
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ChipRow
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.icon
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

@Composable
fun OffersTab(state: AppState) {
    val router = LocalRouter.current
    val today = LocalApp.current.store.now().day
    var type by rememberSaveable { mutableStateOf<ProviderType?>(null) }
    val offers = state.offers(today).filter { type == null || it.type == type }
    val filters = listOf<Pair<ProviderType?, String>>(null to "الكل") + ProviderType.entries.map { it to it.plural }

    TabScreen {
        item { TabTitle("العروض والتخفيضات", "عروض الصيدليات والأطباء والمختبرات القريبة منك") }
        item { SeasonBanner(DemoCatalog.seasonTitle(Fmt.monthOf(today))) }
        item { ChipRow(filters, type, { type = it }) }
        if (offers.isEmpty()) {
            item { EmptyState(AppIcons.Tag, "لا عروض في هذا القسم الآن", "جرّب قسماً آخر.") }
        }
        offers.forEach { offer ->
            item(key = offer.id) { OfferCard(offer, onClick = { router.go(Routes.profileOf(offer.providerId)) }) }
        }
    }
}

@Composable
private fun SeasonBanner(title: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.soft, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(AppIcons.Gift, background = colors.primary, tint = colors.onPrimary)
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.heading)
            Text("خصومات وتوصيل مجاني لفترة محدودة", style = AppType.small)
        }
    }
}

@Composable
fun OfferCard(offer: Offer, onClick: (() -> Unit)? = null, footer: @Composable () -> Unit = {}) {
    AppCard(onClick = onClick, padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(offer.type.icon, size = 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        offer.badge,
                        Modifier.background(colors.primary, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp),
                        style = AppType.captionStrong,
                        color = colors.onPrimary,
                    )
                    Text("حتى ${Fmt.shortDate(offer.endsOnDay)}", Modifier.weight(1f), style = AppType.caption, color = colors.muted)
                }
                Text(offer.title, style = AppType.strong)
                Text(offer.place, style = AppType.small, color = colors.muted)
                if (offer.extra.isNotBlank()) Badge(offer.extra, Tone.OK)
            }
        }
        footer()
    }
}
