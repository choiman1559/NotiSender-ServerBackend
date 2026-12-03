package com.noti.server.process.service.model;

import io.ktor.server.application.ApplicationCall;
import io.ktor.server.websocket.DefaultWebSocketServerSession;

import java.util.Map;

public interface TransferModel {
    String getActionTypeName();
    void onDataProcess(ApplicationCall call, Map<String, Object> argument);
    void onWebSocketSessionConnected(ApplicationCall applicationCall, String userId, DefaultWebSocketServerSession socketServerSession) throws Exception;
    ProcessModel getProcess();
    Object getConfigArgument();
}
