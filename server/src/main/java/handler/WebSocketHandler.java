package handler;

import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsCloseContext;
import websocket.ConnectionManager;

public class WebSocketHandler {
    private final ConnectionManager connections = new ConnectionManager();

    public void onMessage(WsMessageContext ctx) {
        System.out.println("WebSocket message received");
    }

    public void onClose(WsCloseContext ctx) {
        connections.removeAll(ctx);
    }
}