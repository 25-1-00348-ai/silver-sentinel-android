package com.dasaka.sentri.ui.account

import com.dasaka.sentri.data.ResponseKind

/** What the rider can do about a live report right now. */
enum class ReportAccess {
    /** Show nothing: still checking, or the account may not respond. */
    NONE,
    SIGN_IN,
    NOTICE,
    ALLOWED
}

enum class ResponseProblem {
    OWN_REPORT,
    STALE,
    OPPOSITE,
    NOT_FOUND,
    CONSENT,
    SUSPENDED,
    DELETION_PENDING,
    UNAVAILABLE,
    OFFLINE,
    OTHER
}

sealed interface ResponseStatus {
    data object Sending : ResponseStatus
    data class Done(val kind: ResponseKind) : ResponseStatus

    /** [message] is the server's own text, for [ResponseProblem.OTHER]. */
    data class Problem(val problem: ResponseProblem, val message: String? = null) : ResponseStatus
}

/** Everything the live cards need to offer "Still true" and "Wrong". */
data class Reporting(
    val access: ReportAccess,
    val responses: Map<String, ResponseStatus>,
    val onRespond: (reportUuid: String, kind: ResponseKind) -> Unit
)

fun Account.reportAccess(): ReportAccess = when (this) {
    Account.Checking, Account.SigningIn, Account.SigningOut -> ReportAccess.NONE
    is Account.SignedOut -> ReportAccess.SIGN_IN
    is Account.SignedIn -> when {
        profile.suspended || profile.deletionRequested -> ReportAccess.NONE
        profile.needsNotice() -> ReportAccess.NOTICE
        else -> ReportAccess.ALLOWED
    }
}
