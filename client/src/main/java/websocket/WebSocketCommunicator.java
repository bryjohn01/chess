package websocket;

import com.google.gson.Gson;
import jakarta.websocket.*;
import java.net.URI;
import websocket.messages.ServerMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ErrorMessage;
import websocket.commands.UserGameCommand;
import java.io.IOException;

public class WebSocketCommunicator extends Endpoint {
    private final Session session;
    private final ServerMessageObserver observer;
    private final Gson gson = new Gson();

    public WebSocketCommunicator(String serverUrl,
                                 ServerMessageObserver observer)
            throws DeploymentException, IOException {
        this.observer = observer;

        String wsUrl = serverUrl.replaceFirst("^http", "ws") + "/ws";

        WebSocketContainer container =
                ContainerProvider.getWebSocketContainer();

        session = container.connectToServer(this, URI.create(wsUrl));
    }

    @Override
    public void onOpen(Session session, EndpointConfig config) {
        session.addMessageHandler(String.class, this::handleMessage);
    }

    private void handleMessage(String message) {
        ServerMessage serverMessage =
                gson.fromJson(message, ServerMessage.class);

        switch (serverMessage.getServerMessageType()) {
            case LOAD_GAME -> observer.notify(
                    gson.fromJson(message, LoadGameMessage.class));
            case NOTIFICATION -> observer.notify(
                    gson.fromJson(message, NotificationMessage.class));
            case ERROR -> observer.notify(
                    gson.fromJson(message, ErrorMessage.class));
        }
    }

    public void send(UserGameCommand command) throws IOException {
        String message = gson.toJson(command);
        session.getBasicRemote().sendText(message);
    }

    public void close() throws IOException {
        if (session.isOpen()) {
            session.close();
        }
    }
}