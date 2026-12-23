package org.linphone.middleware

import java.util.UUID
import java8.util.concurrent.CompletableFuture
import net.openid.appauth.AuthorizationService
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import org.linphone.authentication.AuthStateManager
import org.linphone.utils.Log

// The AuthorizationService is looked up on every call rather than held, because LoginActivity
// disposes the shared instance whenever it starts, and these OkHttp clients outlive that.
class AuthAuthenticator(
    private val authServiceProvider: () -> AuthorizationService?,
    private val authManager: AuthStateManager
) :
    Authenticator {

    companion object {
        var isRefreshingToken = false
    }

    override fun authenticate(route: Route?, response: Response): Request? {
        val requestUid = UUID.randomUUID()

        val future = CompletableFuture<Request?>()

        val authState = authManager.current

        if (authState.needsTokenRefresh) {
            Log.i("authenticate($requestUid) - AUTH needs refresh")
            isRefreshingToken = true
        }

        Log.i("authenticate($requestUid) - REQUEST: " + response.request.url)
        // Never the tokens themselves: the log is sent to support (ADO 38254)
        Log.i(
            "authenticate($requestUid) - AUTH has refresh token: ${authState.refreshToken != null}, " +
                "has access token: ${authState.accessToken != null}, exp:${authState.accessTokenExpirationTime}"
        )

        val authService = authServiceProvider()
        if (authService == null) {
            Log.e("authenticate($requestUid) - No authorization service available, giving up")
            return null
        }

        try {
            authState.performActionWithFreshTokens(authService) { accessToken, _, ex ->
                if (ex != null) {
                    Log.e("authenticate($requestUid) - Failed to authorize: $ex")
                }

                Log.i(
                    "authenticate($requestUid) - AUTH performActionWithFreshTokens has access token: ${accessToken != null}, isRefreshingToken= $isRefreshingToken"
                )

                if (isRefreshingToken) {
                    isRefreshingToken = false
                    authManager.replace(authState, "performActionWithFreshTokens")
                }

                if (response.request.header("Authorization") != null) {
                    future.complete(null) // Give up, we've already failed to authenticate.
                }

                Log.d(
                    "performActionWithFreshTokens::Url(${response.request.url})"
                )
                val responseWithAuth = response.request.newBuilder()
                    .header("Authorization", "Bearer $accessToken")
                    .build()

                future.complete(responseWithAuth)
            }
        } catch (ise: IllegalStateException) {
            // The service can still be disposed between being looked up and being used
            Log.e("authenticate($requestUid) - Authorization service unusable, giving up: $ise")
            isRefreshingToken = false
            return null
        }

        return future.get()
    }
}
