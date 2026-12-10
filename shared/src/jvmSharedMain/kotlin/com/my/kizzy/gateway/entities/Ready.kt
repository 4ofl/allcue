/*
 *
 *  ******************************************************************
 *  *  * Copyright (C) 2022
 *  *  * Ready.kt is part of Kizzy
 *  *  *  and can not be copied and/or distributed without the express
 *  *  * permission of yzziK(Vaibhav)
 *  *  *****************************************************************
 *
 *
 */

package com.my.kizzy.gateway.entities

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GatewaySession(
    @SerialName("session_id")
    val sessionId: String = "",
    @SerialName("status")
    val status: String = "online",
    @SerialName("active")
    val active: Boolean = false,
    @SerialName("client_info")
    val clientInfo: ClientInfo? = null,
)

@Serializable
data class ClientInfo(
    @SerialName("client")
    val client: String? = null,
    @SerialName("os")
    val os: String? = null,
    @SerialName("version")
    val version: Int? = null,
)

@Serializable
data class Ready(
    @SerialName("resume_gateway_url")
    val resumeGatewayUrl: String? = null,
    @SerialName("session_id")
    val sessionId: String? = null,
    @SerialName("sessions")
    val sessions: List<GatewaySession> = emptyList(),
)
