package com.dasaka.sentri

import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiAccountRepository
import com.dasaka.sentri.data.Call
import com.dasaka.sentri.data.FareClass
import com.dasaka.sentri.data.Favorite
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.LiveValue
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ReportLocation
import com.dasaka.sentri.data.ReportType
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.data.Session
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.AccountViewModel
import com.dasaka.sentri.ui.browse.Loadable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesAndLocaleTest {
    private val calls = mutableListOf<Call>()

    private fun api(reply: (Call) -> String): AccountRepository =
        ApiAccountRepository("https://example.test", { calls += it; reply(it) }, Dispatchers.Unconfined)

    private fun ok(data: String, op: String = "OK") =
        """{"data":$data,"feedback":{"opCode":"$op","message":"m"}}"""

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun flagResponseAndLocalePatchSendExpectedBodies() = runBlocking {
        val repo = api { ok("null", "SAVED") }

        repo.respond("tok", "rep-1", ResponseKind.FLAG)
        repo.updateLocale("tok", "ceb")

        assertEquals("POST", calls[0].method)
        assertEquals("https://example.test/api/reports/rep-1/responses", calls[0].url)
        assertEquals("flag", JSONObject(calls[0].body!!).getString("kind"))

        assertEquals("PATCH", calls[1].method)
        assertEquals("https://example.test/api/me", calls[1].url)
        assertEquals("ceb", JSONObject(calls[1].body!!).getString("locale"))
    }

    @Test
    fun favoritesApiReadsPagesAndAddsOrRemovesItems() = runBlocking {
        var page = 0
        val repo = api { call ->
            when {
                call.method == "GET" && page++ == 0 -> ok(
                    """{"items":[{"uuid":"f1","target_type":"route","route_uuid":"r1","stop_uuid":null}],"next_cursor":"c2"}"""
                )
                call.method == "GET" -> ok(
                    """{"items":[{"uuid":"f2","target_type":"stop","route_uuid":null,"stop_uuid":"s1"}],"next_cursor":null}"""
                )
                else -> ok("null", "SAVED")
            }
        }

        val items = repo.favorites("tok")
        assertEquals(2, items.size)
        assertEquals(Favorite("f1", FavoriteTarget.ROUTE, "r1", null), items[0])
        assertEquals(Favorite("f2", FavoriteTarget.STOP, null, "s1"), items[1])

        repo.addFavorite("tok", "f3", FavoriteTarget.ROUTE, "r2")
        val addBody = JSONObject(calls[2].body!!)
        assertEquals("POST", calls[2].method)
        assertEquals("f3", addBody.getString("uuid"))
        assertEquals("route", addBody.getString("target_type"))
        assertEquals("r2", addBody.getString("target_uuid"))

        repo.removeFavorite("tok", "f3")
        assertEquals("DELETE", calls[3].method)
        assertEquals("https://example.test/api/me/favorites/f3", calls[3].url)
    }

    @Test
    fun submitReportSendsOnlyTypeSpecificFieldsAndOptionalLocation() = runBlocking {
        val repo = api { ok("null", "SAVED") }

        repo.submitReport(
            "tok",
            ReportDraft(
                uuid = "rep-a",
                type = ReportType.ARRIVAL,
                routeUuid = "r1",
                busTypeUuid = "bt1",
                stopUuid = "s1",
                arrivalStatus = LiveValue.DELAYED,
                location = ReportLocation(11.0, 124.6, 12.5),
                queuedSeconds = 15
            )
        )
        repo.submitReport(
            "tok",
            ReportDraft(
                uuid = "rep-f",
                type = ReportType.FARE,
                routeUuid = "r1",
                busTypeUuid = "bt1",
                fareOriginStopUuid = "s1",
                fareDestinationStopUuid = "s2",
                fareAmount = "35.00",
                fareClass = FareClass.REGULAR
            )
        )

        val arrivalJson = JSONObject(calls[0].body!!)
        assertEquals("arrival", arrivalJson.getString("type"))
        assertEquals("delayed", arrivalJson.getString("arrival_status"))
        assertFalse(arrivalJson.has("occupancy_level"))
        assertEquals(15, arrivalJson.getInt("queued_seconds"))
        assertEquals(12.5, arrivalJson.getJSONObject("location").getDouble("accuracy_m"), 0.01)

        val fareJson = JSONObject(calls[1].body!!)
        assertEquals("fare", fareJson.getString("type"))
        assertEquals("35.00", fareJson.getString("fare_amount"))
        assertEquals("regular", fareJson.getString("fare_class"))
        assertFalse(fareJson.has("location"))
    }

    @Test
    fun accountViewModelLoadsTogglesFavoritesAndSyncsLocale() {
        val saved = mutableListOf<Favorite>()
        var updatedLocale: String? = null
        val profile = Profile("Rider", "contributor", "active", null, null, "2026-11-30", false)
        val repo = object : AccountRepository {
            override suspend fun signIn(idToken: String) = Session("tok", false, profile)
            override suspend fun profile(token: String) = profile
            override suspend fun accept(token: String, noticeVersion: String) {}
            override suspend fun requestDeletion(token: String) {}
            override suspend fun respond(token: String, reportUuid: String, kind: ResponseKind) {}
            override suspend fun updateLocale(token: String, locale: String) {
                updatedLocale = locale
            }
            override suspend fun favorites(token: String) = saved.toList()
            override suspend fun addFavorite(
                token: String,
                uuid: String,
                targetType: FavoriteTarget,
                targetUuid: String
            ) {
                saved += Favorite(
                    uuid,
                    targetType,
                    if (targetType == FavoriteTarget.ROUTE) targetUuid else null,
                    if (targetType == FavoriteTarget.STOP) targetUuid else null
                )
            }
            override suspend fun removeFavorite(token: String, favoriteUuid: String) {
                saved.removeAll { it.uuid == favoriteUuid }
            }
        }
        val source = object : IdTokenSource {
            override suspend fun get(silent: Boolean) = IdTokenResult.Token("g1")
            override suspend fun clear() {}
        }

        val vm = AccountViewModel(repo, mintUuid = { "fav-1" })
        vm.start(source)
        assertTrue(vm.state.value is Account.SignedIn)

        vm.toggleFavorite(source, FavoriteTarget.ROUTE, "r1")
        assertEquals(
            Loadable.Loaded(listOf(Favorite("fav-1", FavoriteTarget.ROUTE, "r1", null))),
            vm.favorites.value
        )

        vm.toggleFavorite(source, FavoriteTarget.ROUTE, "r1")
        assertEquals(Loadable.Loaded(emptyList<Favorite>()), vm.favorites.value)

        vm.updateLocale(source, "fil")
        assertEquals("fil", updatedLocale)
        assertEquals("fil", (vm.state.value as Account.SignedIn).profile.locale)

        vm.signOut(source)
        assertEquals(Loadable.Loaded(emptyList<Favorite>()), vm.favorites.value)
    }
}
