package com.noti.server.module

import com.noti.server.process.utils.Log
import com.noti.server.process.PacketProcess
import com.noti.server.process.Service
import com.noti.server.process.packet.Packet
import com.noti.server.process.packet.PacketConst

import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.future.await
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlin.collections.set

val pendingRequests = ConcurrentHashMap<ApplicationCall, CompletableFuture<Unit>>()

suspend fun doProcessPacket(call: ApplicationCall) {
    val future = CompletableFuture<Unit>()
    pendingRequests[call] = future

    doProcessFuture(call)
    future.await()
}

suspend fun doProcessFuture(call: ApplicationCall) {
    if (call.parameters["version"] == "v1") {
        val serviceType: String = call.parameters["service_type"].toString()
        val authentication: String = call.request.header(PacketConst.KEY_AUTHENTICATION).toString()

        PacketProcess.processRequest(call, serviceType, authentication, call.receiveText())
    } else {
        Service.replyPacket(call, Packet.makeErrorPacket(PacketConst.ERROR_ILLEGAL_ARGUMENT))
    }
}

fun Application.configureRouting() {
    val service: Service = Service.getInstance()
    service.mOnPacketProcessReplyReceiver = Service.onPacketProcessReplyReceiver { call, code, data ->
        runBlocking {
            try {
                call.respond(code, data)
                Log.printDebug("routingProcess", String.format("RESPONSE %s", data))
            } finally {
                pendingRequests[call]?.complete(Unit)
                pendingRequests.remove(call)
            }
        }
    }

    routing {
        post(PacketConst.API_ROUTE_SCHEMA) {
            doProcessPacket(call)
        }

        get(PacketConst.API_ROUTE_SCHEMA) {
            doProcessPacket(call)
        }

        delete(PacketConst.API_ROUTE_SCHEMA) {
            doProcessPacket(call)
        }

        put(PacketConst.API_ROUTE_SCHEMA) {
            doProcessPacket(call)
        }
    }
}
