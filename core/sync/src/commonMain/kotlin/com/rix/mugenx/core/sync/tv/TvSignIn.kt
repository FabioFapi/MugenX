package com.rix.mugenx.core.sync.tv

import com.rix.mugenx.core.sync.AccountResult
import com.rix.mugenx.core.sync.SupabaseException
import com.rix.mugenx.core.sync.SupabaseProject
import com.rix.mugenx.core.sync.SyncManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface TvSignInState {
    data object NoNetwork : TvSignInState

    data class Waiting(val code: TvSignInCode, val failure: TvSignInReply? = null) : TvSignInState

    data object SigningIn : TvSignInState
    data object Done : TvSignInState
}

/**
 * Signing in on the TV from the phone: the TV shows a QR code, the phone sends the credentials and
 * the TV signs in with them. A sign-in of its own, not the phone's session handed over: Supabase
 * changes the refresh token at every use, so two devices sharing one would sign each other out.
 */
class TvSignIn(
    private val sync: SyncManager,
    private val addresses: () -> List<String> = ::homeAddresses,
) {
    fun states(): Flow<TvSignInState> = channelFlow {
        var done = false
        while (!done) {
            val hosts = addresses()
            if (hosts.isEmpty()) {
                send(TvSignInState.NoNetwork)
                delay(NETWORK_RETRY_MS)
                continue
            }
            withTimeoutOrNull(CODE_LIFETIME_MS) {
                val key = newTvKey()
                var code = TvSignInCode(hosts, 0, key)
                receiveTvSignIn(
                    key = key,
                    onListening = { port ->
                        code = code.copy(port = port)
                        send(TvSignInState.Waiting(code))
                    },
                    handle = { request ->
                        withContext(NonCancellable) {
                            trySend(TvSignInState.SigningIn)
                            val reply = signIn(request)
                            done = reply.ok
                            trySend(if (reply.ok) TvSignInState.Done else TvSignInState.Waiting(code, reply))
                            reply
                        }
                    },
                )
            }
        }
    }

    private suspend fun signIn(request: TvSignInRequest): TvSignInReply {
        val url = SupabaseProject.normalizeUrl(request.url) ?: return TvSignInReply(false, SupabaseException.Kind.INVALID_PROJECT)
        return when (val result = sync.signIn(SupabaseProject(url, request.anonKey), request.email, request.password)) {
            is AccountResult.Success -> TvSignInReply(true)
            AccountResult.ConfirmationRequired -> TvSignInReply(false, SupabaseException.Kind.EMAIL_NOT_CONFIRMED)
            is AccountResult.Failure -> TvSignInReply(false, result.kind, result.message)
        }
    }

    private companion object {
        const val CODE_LIFETIME_MS = 10 * 60_000L
        const val NETWORK_RETRY_MS = 2_000L
    }
}
