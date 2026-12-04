package handler;

import io.javalin.websocket.WsMessageContext;

public class WebSocketHandler {

    public void onMessage(WsMessageContext ctx) {
        System.out.println("WebSocket message received");
    }
}