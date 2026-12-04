package websocket;

import io.javalin.websocket.WsContext;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import com.google.gson.Gson;
import websocket.messages.ServerMessage;

public class ConnectionManager {
    private final Map<Integer, Set<WsContext>> connections =
            new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    public void add(int gameID, WsContext context) {
        connections.computeIfAbsent(
                gameID, id -> ConcurrentHashMap.newKeySet()
        ).add(context);
    }

    public void remove(int gameID, WsContext context) {
        Set<WsContext> gameConnections = connections.get(gameID);

        if (gameConnections != null) {
            gameConnections.remove(context);
        }
    }

    public void removeAll(WsContext context) {
        for (Set<WsContext> gameConnections : connections.values()) {
            gameConnections.remove(context);
        }
    }

    public void broadcast(int gameID, ServerMessage message, WsContext exclude) {
        Set<WsContext> gameConnections = connections.get(gameID);

        if (gameConnections == null) {
            return;
        }

        String json = gson.toJson(message);

        for (WsContext context : gameConnections) {
            if (!context.session.isOpen()) {
                gameConnections.remove(context);
            } else if (exclude == null || !context.equals(exclude)) {
                context.send(json);
            }
        }
    }
}