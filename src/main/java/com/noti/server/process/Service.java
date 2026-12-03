package com.noti.server.process;

import com.noti.server.process.auth.FirebaseHelper;
import com.noti.server.process.packet.Packet;
import com.noti.server.process.packet.PacketConst;
import com.noti.server.process.service.*;
import com.noti.server.process.service.model.TransferModel;

import io.ktor.http.HttpStatusCode;
import io.ktor.server.application.ApplicationCall;
import io.ktor.server.websocket.DefaultWebSocketServerSession;

import java.util.HashMap;

public class Service {
    private static Service instance;
    private final Argument argument;
    private final HashMap<String, TransferModel> dataTransferServiceList;

    public interface onPacketProcessReplyReceiver {
        void onPacketReply(ApplicationCall call, HttpStatusCode code, String data);
    }

    public onPacketProcessReplyReceiver mOnPacketProcessReplyReceiver;

    private Service(Argument argument) {
        this.argument = argument;
        this.dataTransferServiceList = new HashMap<>();
    }

    private void addDataTransferService(Class<?> cls) throws Exception {
        TransferModel dataTransferService = (TransferModel) cls.getDeclaredConstructor().newInstance();
        this.dataTransferServiceList.put(dataTransferService.getActionTypeName(), dataTransferService);
    }

    public static void replyPacket(ApplicationCall call, Packet data) {
        Service mInstance = Service.getInstance();
        if (mInstance != null && mInstance.mOnPacketProcessReplyReceiver != null) {
            mInstance.mOnPacketProcessReplyReceiver.onPacketReply(call, data.getResponseCode(), data.toString());
        }
    }

    public static synchronized void configureServiceInstance(Argument argument) throws Exception {
        instance = new Service(argument);

        FirebaseHelper.init(argument.authCredentialPath);
        instance.addDataTransferService(ImgCacheService.class);
        instance.addDataTransferService(LiveNotificationService.class);
        instance.addDataTransferService(PacketProxyService.class);
        instance.addDataTransferService(FileListService.class);
        instance.addDataTransferService(PushRelayService.class);
    }

    public static void onServiceAlive() {
        Service service = Service.getInstance();
        for (String key : service.dataTransferServiceList.keySet()) {
            TransferModel transferService = service.dataTransferServiceList.get(key);
            if(transferService.getProcess() != null) {
                transferService.getProcess().startTimeoutWatchThread();
            }
        }
    }

    public static void onServiceDead() {
        Service service = Service.getInstance();
        for (String key : service.dataTransferServiceList.keySet()) {
            TransferModel transferService = service.dataTransferServiceList.get(key);
            if(transferService.getProcess() != null) {
                transferService.getProcess().stopTimeoutWatchThread();
            }
        }
    }

    public static Service getInstance() {
        if (instance == null) {
            throw new NullPointerException("Service Instance is not initialized!");
        } else return instance;
    }

    public Argument getArgument() {
        return argument;
    }

    public HashMap<String, TransferModel> getDataTransferServiceList() {
        return dataTransferServiceList;
    }

    public static void invokeProcessWebSocketPacket(ApplicationCall applicationCall, String connectionType, String userId, DefaultWebSocketServerSession socketServerSession) throws Exception {
        instance.checkConnectionTypeOrThrow(connectionType);
        TransferModel packetProcessModel = instance.dataTransferServiceList.get(connectionType);
        if (packetProcessModel != null) {
            packetProcessModel.onWebSocketSessionConnected(applicationCall, userId, socketServerSession);
        }
    }

    public void checkConnectionTypeOrThrow(String connectionType) throws IllegalAccessException {
        if (!dataTransferServiceList.containsKey(connectionType)) {
            throw new IllegalAccessException(PacketConst.ERROR_CONN_TYPE_NOT_FOUND);
        }
    }
}
