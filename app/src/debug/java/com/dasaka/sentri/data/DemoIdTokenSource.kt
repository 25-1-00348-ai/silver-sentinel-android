package com.dasaka.sentri.data

/**
 * Debug-only token source for trying signed-in UI flows when no Google OAuth client ID is set.
 * Never included in release builds.
 */
class DemoIdTokenSource : IdTokenSource {
    override suspend fun get(silent: Boolean): IdTokenResult =
        if (silent) IdTokenResult.NoAccount else IdTokenResult.Token(DEMO_ID_TOKEN)

    override suspend fun clear() {}

    companion object {
        const val DEMO_ID_TOKEN = "demo-id-token"
    }
}
