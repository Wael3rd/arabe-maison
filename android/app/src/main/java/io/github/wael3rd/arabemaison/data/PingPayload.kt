package io.github.wael3rd.arabemaison.data

import kotlinx.serialization.Serializable

@Serializable
data class PingPayload(val id: String, val value: String)
