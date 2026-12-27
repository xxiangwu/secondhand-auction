package com.auction.websocket;


import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONUtil;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@ServerEndpoint("/ws/auctions/{itemId}")
public class AuctionWebSocket {

    private static final Map<Long, Set<Session>> ROOMS = new ConcurrentHashMap<>();

    @OnOpen
    public void onOpen(Session session, @PathParam("itemId") Long itemId){
        ROOMS.computeIfAbsent(itemId, k -> ConcurrentHashMap.newKeySet()).add(session);
        log.info("加入竞拍房间: itemId={}, 当前围观人数={}", itemId, ROOMS.get(itemId).size());
    }

    @OnClose
    public void onClose(Session session, @PathParam("itemId") Long itemId) {
        removeSession(itemId, session);
    }

    @OnError
    public void onError(Session session, @PathParam("itemId") Long itemId, Throwable error) {
        log.warn("WebSocket 异常: itemId={}, msg={}", itemId, error.getMessage());
        removeSession(itemId, session);
    }

    /** 广播最新出价动态给该商品房间里的所有围观者 */
    public static void broadcast(Long itemId, Object payload) {
        Set<Session> sessions = ROOMS.get(itemId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        String json = JSONUtil.toJsonStr(payload, JSONConfig.create().setDateFormat("yyyy-MM-dd HH:mm:ss"));
        for (Session session : sessions) {
            if (!session.isOpen()) {
                removeSession(itemId, session);
                continue;
            }
            try {
                // 对同一个 session 加锁，防止高频并发出价时同时给一个连接发消息报错
                synchronized (session) {
                    session.getBasicRemote().sendText(json);
                }
            } catch (IOException e) {
                log.warn("推送消息失败，移除失效连接: itemId={}", itemId, e);
                removeSession(itemId, session);
            }
        }
    }
    private static void removeSession(Long itemId, Session session) {
        Set<Session> sessions = ROOMS.get(itemId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                ROOMS.remove(itemId); // 没人围观了就把空房间清掉，防内存泄漏
            }
        }
    }
}
