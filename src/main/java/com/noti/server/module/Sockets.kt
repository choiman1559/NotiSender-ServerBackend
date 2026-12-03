package com.noti.server.module

import com.noti.server.process.Service
import com.noti.server.process.auth.FirebaseHelper
import com.noti.server.process.packet.PacketConst
import com.noti.server.process.utils.Log
import com.noti.server.process.utils.WebSocketUtil

import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.time.DurationUnit
import kotlin.time.toDuration

private const val LOG_TAG = "WebSocket"

@Suppress("unused")
fun Application.configureSockets() {
    Log.print(LOG_TAG, "Websocket Enabled!!!")
    install(WebSockets) {
        pingPeriod = 20.toDuration(DurationUnit.SECONDS)
        timeout = 30.toDuration(DurationUnit.SECONDS)
        maxFrameSize = Long.MAX_VALUE
        masking = false
    }

    routing {
        webSocket(PacketConst.API_ROUTE_SCHEMA) {
            if (call.parameters["version"] == "v1") {
                val connectionType: String = call.parameters["service_type"].toString()
                val socketSession = this

                try {
                    Service.getInstance().checkConnectionTypeOrThrow(connectionType)
                    var token = socketSession.call.request.headers[PacketConst.KEY_AUTHENTICATION]
                    val uidHash = socketSession.call.request.headers[PacketConst.KEY_UID]

                    if(!Service.getInstance().argument.useAuthentication) {
                        WebSocketUtil.closeWebSocket(
                            this,
                            CloseReason.Codes.PROTOCOL_ERROR,
                            PacketConst.ERROR_INTERNAL_ERROR
                        )
                        return@webSocket
                    }

                    if(token.isNullOrEmpty() || !token.startsWith(PacketConst.BEARER_PREFIX) || uidHash.isNullOrEmpty()) {
                        WebSocketUtil.closeWebSocket(
                            this,
                            CloseReason.Codes.PROTOCOL_ERROR,
                            PacketConst.ERROR_ILLEGAL_ARGUMENT
                        )
                        return@webSocket
                    }

                    token = token.removePrefix(PacketConst.BEARER_PREFIX)
                    if(!FirebaseHelper.verifyToken(token, uidHash, true)) {
                        WebSocketUtil.closeWebSocket(
                            this,
                            CloseReason.Codes.PROTOCOL_ERROR,
                            PacketConst.ERROR_ILLEGAL_AUTHENTICATION
                        )
                        return@webSocket
                    }

                    val realUid = FirebaseHelper.cachedHashUid[uidHash]
                    CoroutineScope(Dispatchers.IO).launch {
                        Log.printDebug(LOG_TAG, "Connected: $socketSession")
                        Service.invokeProcessWebSocketPacket(call, connectionType,realUid, socketSession)
                    }

                    for (frame in incoming) {
                        //Log.printDebug(LOG_TAG, "Incoming: " + String(frame.readBytes())) // Remain this line for debugging purpose
                        val listener = WebSocketUtil.getSocketFrameIncomeListener(socketSession)
                        listener?.onIncoming(frame.readBytes())
                    }

                    CoroutineScope(Dispatchers.IO).launch {
                        Log.printDebug(LOG_TAG, "Disconnected: $socketSession")
                        WebSocketUtil.getSocketDisconnectListener(socketSession)?.onDisconnect()
                        WebSocketUtil.cleanUpSocket(socketSession)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    WebSocketUtil.closeWebSocket(
                        this,
                        CloseReason.Codes.PROTOCOL_ERROR,
                        PacketConst.ERROR_INTERNAL_ERROR
                    )
                }
            } else {
                WebSocketUtil.closeWebSocket(
                    this,
                    CloseReason.Codes.PROTOCOL_ERROR,
                    PacketConst.ERROR_ILLEGAL_ARGUMENT
                )
            }
        }
    }
}