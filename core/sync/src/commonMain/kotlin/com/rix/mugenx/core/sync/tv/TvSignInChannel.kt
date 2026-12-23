package com.rix.mugenx.core.sync.tv

import okio.ByteString

/** The home-network addresses of this device, the likeliest first; empty when it is not on one. */
internal expect fun homeAddresses(): List<String>

internal expect fun newTvKey(): ByteString

internal expect suspend fun receiveTvSignIn(
    key: ByteString,
    onListening: suspend (port: Int) -> Unit,
    handle: suspend (TvSignInRequest) -> TvSignInReply,
)

expect suspend fun sendTvSignIn(code: TvSignInCode, request: TvSignInRequest): TvSignInReply

expect fun qrCode(text: String): List<BooleanArray>
