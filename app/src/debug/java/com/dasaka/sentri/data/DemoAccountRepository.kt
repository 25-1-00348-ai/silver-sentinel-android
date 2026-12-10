package com.dasaka.sentri.data

/**
 * Sign-in and the account are real. Only answers to the made-up reports stay in the app: the
 * server has never heard of them, so "Still true" and "Wrong" succeed without sending anything.
 */
class DemoAccountRepository(private val real: AccountRepository) : AccountRepository by real {
    override suspend fun respond(token: String, reportUuid: String, kind: ResponseKind) {
        if (!reportUuid.startsWith(DEMO_REPORT_PREFIX)) real.respond(token, reportUuid, kind)
    }

    companion object {
        const val DEMO_REPORT_PREFIX = "demo-report-"
    }
}
