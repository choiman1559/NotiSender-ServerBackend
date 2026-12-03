package com.noti.server.process.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.noti.server.process.Service;
import com.noti.server.process.auth.FirebaseHelper;
import com.noti.server.process.packet.Packet;
import com.noti.server.process.packet.PacketConst;
import com.noti.server.process.service.model.ProcessModel;
import com.noti.server.process.service.model.TransferModel;
import com.noti.server.process.utils.WebSocketUtil;
import io.ktor.server.application.ApplicationCall;
import io.ktor.server.websocket.DefaultWebSocketServerSession;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class PushRelayService implements TransferModel {

    private static final ConcurrentHashMap<String, PushSession> pushSessions = new ConcurrentHashMap<>();

    private PushSession getSessionByUid(String uid) {
        if(!pushSessions.containsKey(uid)) {
            pushSessions.put(uid, new PushSession(uid));
        }
        return pushSessions.get(uid);
    }

    private static class PushSession {
        private final String userId;
        private final CopyOnWriteArrayList<DefaultWebSocketServerSession> webSocketServerSessions;

        public PushSession(String uid) {
            this.userId = uid;
            webSocketServerSessions = new CopyOnWriteArrayList<>();
        }

        public void registerSession(DefaultWebSocketServerSession session) {
            WebSocketUtil.replyWebSocket(session, PacketConst.STATUS_PUSH_CONNECTED + userId);
            webSocketServerSessions.add(session);
        }

        public void disconnectSession(DefaultWebSocketServerSession session) {
            webSocketServerSessions.remove(session);
        }

        public void sendMessage(Map<String, String> message) throws IOException {
            String strMessage = new ObjectMapper().writeValueAsString(message);
            for (DefaultWebSocketServerSession session : webSocketServerSessions) {
                if(WebSocketUtil.isSocketActive(session)) {
                    WebSocketUtil.replyWebSocket(session, strMessage);
                } else {
                    webSocketServerSessions.remove(session);
                }
            }
        }
    }

    @Override
    public String getActionTypeName() {
        return PacketConst.SERVICE_TYPE_PUSH_TRANSFER;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void onDataProcess(ApplicationCall call, Map<String, Object> argument) {
        try {
            Map<String, String> data = (Map<String, String>) ((Map<String, Object>) argument.get("message")).get("data");
            String uid = (String) argument.get(PacketConst.KEY_UID);

            FirebaseHelper.sendFCM(uid, data);
            getSessionByUid(uid).sendMessage(data);
        } catch (FirebaseMessagingException | IOException e) {
            Service.replyPacket(call, Packet.makeErrorPacket(e.getMessage()));
            return;
        }
        Service.replyPacket(call, Packet.makeNormalPacket());
    }

    @Override
    public void onWebSocketSessionConnected(ApplicationCall applicationCall, String userId, DefaultWebSocketServerSession socketServerSession) {
        getSessionByUid(userId).registerSession(socketServerSession);
        WebSocketUtil.registerOnDisconnectSocket(socketServerSession, () -> getSessionByUid(userId).disconnectSession(socketServerSession));
    }

    @Override
    public ProcessModel getProcess() {
        return null;
    }

    @Override
    public Object getConfigArgument() {
        return null;
    }
}
