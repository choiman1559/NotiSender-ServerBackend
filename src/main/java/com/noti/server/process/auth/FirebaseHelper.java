package com.noti.server.process.auth;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import com.google.firebase.auth.UserRecord;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class FirebaseHelper {

    public static ConcurrentHashMap<String, OauthToken> cachedTokenHashmap = new ConcurrentHashMap<>();
    public static ConcurrentHashMap<String, String> cachedHashUid = new ConcurrentHashMap<>();

    public static void init(String credentialPath) throws IOException {
        FileInputStream serviceAccount = new FileInputStream(credentialPath);
        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                .setDatabaseUrl("https://notisender-41c1b.firebaseio.com")
                .build();
        FirebaseApp.initializeApp(options);
    }

    public static boolean verifyToken(String idToken, String uid, boolean isGivenSha) {
        try {
            if(!isGivenSha && cachedTokenHashmap.containsKey(uid)) {
                OauthToken cachedToken = cachedTokenHashmap.get(uid);
                if(cachedToken.compareToken(idToken) && cachedToken.isStillValid()) {
                    return true;
                }
            } else if (isGivenSha && cachedHashUid.contains(uid)) {
                OauthToken cachedToken = cachedTokenHashmap.get(cachedHashUid.get(uid));
                if(cachedToken != null && cachedToken.compareToken(idToken) && cachedToken.isStillValid()) {
                    return true;
                }
            }

            FirebaseAuth firebaseAuth = FirebaseAuth.getInstance();
            FirebaseToken decodedToken = firebaseAuth.verifyIdToken(idToken);
            UserRecord userRecord = firebaseAuth.getUser(decodedToken.getUid());
            OauthToken oauthToken = new OauthToken(idToken);

            boolean isValid = uid.equals(isGivenSha ? getShaHash(userRecord.getUid()) : userRecord.getUid());
            if(isValid) {
                if(isGivenSha) {
                    cachedHashUid.put(uid, userRecord.getUid());
                    cachedTokenHashmap.put(userRecord.getUid(), oauthToken);
                } else {
                    cachedTokenHashmap.put(uid, oauthToken);
                }
            }
            return isValid;
        } catch (Exception e) {
            return false;
        }
    }

    public static void sendFCM(String topic, Map<String, String> data) throws FirebaseMessagingException {
        Message.Builder message = Message.builder();
        message.putAllData(data);
        message.setTopic(topic);
        message.setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build());
        FirebaseMessaging.getInstance().send(message.build());
    }

    public static String getShaHash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-512");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-512 algorithm not available", e);
        }
    }
}
