package com.runes.sunrex.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.R
import com.runes.sunrex.alarm.PermissionState.Item
import com.runes.sunrex.alarm.PermissionState.Snapshot
import com.runes.sunrex.alarm.PermissionState.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** PERMS-2 (which steps to ask) and PERMS-4 (state -> banners). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionUiTest {
    private fun state(vararg missing: Item, other: Status = Status.ALLOWED) =
        Snapshot(Item.entries.associateWith { if (it in missing) Status.MISSING else other })

    @Test
    fun allAllowedMeansNoBannersAndNoSteps() {
        assertEquals(emptyList<Item>(), banners(state()))
        assertEquals(emptyList<Item>(), SetupFlow.pending(state(), emptySet()))
    }

    @Test
    fun notNeededOrUnknownRaisesNothing() {
        assertEquals(emptyList<Item>(), banners(state(other = Status.NOT_NEEDED)))
        assertEquals(emptyList<Item>(), banners(state(other = Status.UNKNOWN)))
    }

    @Test
    fun eachMissingItemGivesExactlyItsOwnBanner() {
        Item.entries.forEach { item -> assertEquals(listOf(item), banners(state(item), strict = true)) }
    }

    @Test
    fun everyItemHasItsOwnBannerText() {
        val texts = Item.entries.map { bannerSpec(it).text }
        assertEquals(texts.size, texts.toSet().size)
        assertEquals(R.string.banner_notifications, bannerSpec(Item.NOTIFICATIONS).text)
        assertEquals(R.string.banner_killed, bannerSpec(Item.NOT_KILLED).text)
    }

    @Test
    fun stepsInOrderOfImportanceAndOnlyStepItems() {
        val all = state(*Item.entries.toTypedArray())
        assertEquals(
            listOf(
                Item.NOTIFICATIONS, Item.FULL_SCREEN, Item.OVERLAY, Item.BATTERY, Item.EXACT, Item.MAKER_LOCK, Item.MAKER_POPUPS,
                Item.RECENTS_LOCK, Item.BRAND_GUIDE
            ),
            SetupFlow.pending(all, emptySet(), strict = true)
        )
    }

    @Test
    fun skippedStepsAreNotAskedButKeepTheirBanner() {
        val s = state(Item.OVERLAY, Item.BATTERY)
        assertEquals(listOf(Item.BATTERY), SetupFlow.pending(s, setOf(Item.OVERLAY), strict = true))
        assertEquals(listOf(Item.OVERLAY, Item.BATTERY), banners(s, strict = true))
    }

    @Test
    fun aSkipIsForgottenOnceAllowedSoARevokeAsksAgain() {
        val kept = SetupFlow.forgetAllowed(setOf(Item.OVERLAY, Item.BATTERY), state(Item.BATTERY))
        assertEquals(setOf(Item.BATTERY), kept)
        assertEquals(listOf(Item.OVERLAY), SetupFlow.pending(state(Item.OVERLAY, Item.BATTERY), kept, strict = true))
    }

    @Test
    fun skipsAreRemembered() {
        val c: Context = ApplicationProvider.getApplicationContext()
        SetupFlow.skip(c, listOf(Item.OVERLAY))
        SetupFlow.skip(c, listOf(Item.EXACT))
        assertEquals(setOf(Item.OVERLAY, Item.EXACT), SetupFlow.skipped(c))
        assertTrue(Item.OVERLAY !in SetupFlow.pending(state(Item.OVERLAY), SetupFlow.skipped(c)))
    }

    // LITE (2026-12-18): on phones that don't kill apps, overlay and battery are optional extras.
    @Test
    fun stockPhoneNeverAsksOrWarnsForTheExtras() {
        val s = state(Item.OVERLAY, Item.BATTERY)
        assertEquals(emptyList<Item>(), banners(s, strict = false))
        assertEquals(emptyList<Item>(), SetupFlow.pending(s, emptySet(), strict = false))
        assertEquals(listOf(Item.OVERLAY, Item.BATTERY), extras(s, strict = false))
        assertEquals(emptyList<Item>(), extras(s, strict = true))
    }

    @Test
    fun stockPhoneStillAsksAndWarnsForWhatAlarmsNeed() {
        val all = state(*Item.entries.toTypedArray())
        assertEquals(
            listOf(Item.NOTIFICATIONS, Item.FULL_SCREEN, Item.EXACT, Item.MAKER_LOCK, Item.MAKER_POPUPS, Item.RECENTS_LOCK, Item.BRAND_GUIDE),
            SetupFlow.pending(all, emptySet(), strict = false)
        )
        assertEquals(Item.entries - EXTRA_ON_STOCK, banners(all, strict = false))
    }

    @Test
    fun strictPhonesAreTheMakersThatKillApps() {
        listOf("vivo", "xiaomi", "redmi", "oppo", "realme", "oneplus", "tecno", "huawei", "honor").forEach { assertTrue(it, strictPhone(it)) }
        listOf("google", "samsung", "motorola", "nokia", "robolectric").forEach { assertTrue(it, !strictPhone(it)) }
    }

    @Test
    fun theTwoMakerSwitchesShareOnePage() {
        assertEquals(1, pages(listOf(Item.MAKER_LOCK, Item.MAKER_POPUPS)))
        assertEquals(2, pages(listOf(Item.OVERLAY, Item.MAKER_POPUPS)))
        assertEquals(3, pages(listOf(Item.NOTIFICATIONS, Item.MAKER_LOCK, Item.MAKER_POPUPS, Item.BRAND_GUIDE)))
    }

    @Test
    fun homeListsEveryBannerOnceMostUrgentFirst() {
        // Every item has a place, so no banner can drop off the home screen.
        assertEquals(Item.entries.toSet(), BANNER_ORDER.toSet())
        assertEquals(Item.entries.size, BANNER_ORDER.size)
        val all = banners(state(*Item.entries.toTypedArray()), strict = true)
        assertEquals(all.toSet(), byUrgency(all).toSet())
        assertEquals(Item.NOT_KILLED, byUrgency(all).first())
        assertEquals(listOf(Item.DND, Item.NOTIFICATIONS, Item.BATTERY), byUrgency(listOf(Item.BATTERY, Item.NOTIFICATIONS, Item.DND)))
    }
}
