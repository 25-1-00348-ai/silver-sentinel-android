package com.dasaka.sentri.data

/**
 * Sign-in and the account are real when Google OAuth is used. In debug demo mode without OAuth,
 * [DemoIdTokenSource.DEMO_ID_TOKEN] signs into a local in-memory demo rider so reporting,
 * privacy consent, responses and favorites can be tried without hitting the server.
 */
class DemoAccountRepository(
    private val real: AccountRepository,
    private val transit: DemoTransitRepository? = null
) : AccountRepository by real {
    private val demoFavorites = mutableListOf<Favorite>()
    private var demoProfile = Profile(
        displayName = "Demo Rider",
        role = "contributor",
        status = "active",
        suspensionReason = null,
        appealEmail = null,
        privacyNoticeVersion = null,
        deletionRequested = false
    )

    override suspend fun signIn(idToken: String): Session {
        if (idToken != DemoIdTokenSource.DEMO_ID_TOKEN) return real.signIn(idToken)
        return Session(DEMO_SESSION_TOKEN, newAccount = false, profile = demoProfile)
    }

    override suspend fun profile(token: String): Profile =
        if (token == DEMO_SESSION_TOKEN) demoProfile else real.profile(token)

    override suspend fun accept(token: String, noticeVersion: String) {
        if (token == DEMO_SESSION_TOKEN) {
            demoProfile = demoProfile.copy(privacyNoticeVersion = noticeVersion)
        } else {
            real.accept(token, noticeVersion)
        }
    }

    override suspend fun requestDeletion(token: String) {
        if (token == DEMO_SESSION_TOKEN) {
            demoProfile = demoProfile.copy(deletionRequested = true)
        } else {
            real.requestDeletion(token)
        }
    }

    override suspend fun updateLocale(token: String, locale: String) {
        if (token == DEMO_SESSION_TOKEN) {
            demoProfile = demoProfile.copy(locale = locale)
        } else {
            real.updateLocale(token, locale)
        }
    }

    override suspend fun respond(token: String, reportUuid: String, kind: ResponseKind) {
        if (token == DEMO_SESSION_TOKEN || reportUuid.startsWith(DEMO_REPORT_PREFIX)) return
        real.respond(token, reportUuid, kind)
    }

    override suspend fun submitReport(token: String, report: ReportDraft) {
        if (token == DEMO_SESSION_TOKEN || report.routeUuid.startsWith(DEMO_ROUTE_PREFIX)) {
            transit?.recordReport(report)
            return
        }
        real.submitReport(token, report)
    }

    override suspend fun favorites(token: String): List<Favorite> = demoFavorites.toList()

    override suspend fun addFavorite(
        token: String,
        uuid: String,
        targetType: FavoriteTarget,
        targetUuid: String
    ) {
        if (token == DEMO_SESSION_TOKEN ||
            (targetType == FavoriteTarget.ROUTE && targetUuid.startsWith(DEMO_ROUTE_PREFIX)) ||
            (targetType == FavoriteTarget.STOP && targetUuid in DEMO_STOP_IDS)
        ) {
            if (demoFavorites.none {
                    it.targetType == targetType &&
                        (it.routeUuid == targetUuid || it.stopUuid == targetUuid)
                }
            ) {
                demoFavorites += Favorite(
                    uuid = uuid,
                    targetType = targetType,
                    routeUuid = if (targetType == FavoriteTarget.ROUTE) targetUuid else null,
                    stopUuid = if (targetType == FavoriteTarget.STOP) targetUuid else null
                )
            }
        } else {
            real.addFavorite(token, uuid, targetType, targetUuid)
        }
    }

    override suspend fun removeFavorite(token: String, favoriteUuid: String) {
        if (!demoFavorites.removeAll { it.uuid == favoriteUuid } && token != DEMO_SESSION_TOKEN) {
            real.removeFavorite(token, favoriteUuid)
        }
    }

    companion object {
        const val DEMO_REPORT_PREFIX = "demo-report-"
        const val DEMO_ROUTE_PREFIX = "demo-"
        const val DEMO_SESSION_TOKEN = "demo-session-token"
        private val DEMO_STOP_IDS = setOf("ormoc", "albuera", "vsu", "baybay")
    }
}
