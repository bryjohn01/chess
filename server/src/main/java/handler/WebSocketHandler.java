package handler;

import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsCloseContext;
import websocket.ConnectionManager;
import dataaccess.AuthDAO;
import dataaccess.GameDAO;
import com.google.gson.Gson;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import dataaccess.DataAccessException;
import model.AuthData;
import model.GameData;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

public class WebSocketHandler {
    private final ConnectionManager connections = new ConnectionManager();
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final Gson gson = new Gson();

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    public void onMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command = gson.fromJson(
                    ctx.message(), UserGameCommand.class);

            if (command == null || command.getCommandType() == null) {
                sendError(ctx, "Invalid command");
                return;
            }

            AuthData auth = authDAO.getAuth(command.getAuthToken());

            if (auth == null) {
                sendError(ctx, "Unauthorized");
                return;
            }

            if (command.getGameID() == null) {
                sendError(ctx, "Invalid game ID");
                return;
            }

            GameData game = gameDAO.getGame(command.getGameID());

            if (game == null) {
                sendError(ctx, "Game not found");
                return;
            }

            switch (command.getCommandType()) {
                case CONNECT -> connect(ctx, auth, game);
                case MAKE_MOVE -> System.out.println("MAKE_MOVE received");
                case LEAVE -> System.out.println("LEAVE received");
                case RESIGN -> System.out.println("RESIGN received");
            }
        } catch (com.google.gson.JsonParseException e) {
            sendError(ctx, "Invalid command format");
        } catch (DataAccessException e) {
            sendError(ctx, "Database operation failed");
        }
    }

    public void onClose(WsCloseContext ctx) {
        connections.removeAll(ctx);
    }

    private void sendError(WsMessageContext ctx, String message) {
        ctx.send(gson.toJson(new ErrorMessage("Error: " + message)));
    }

    private void connect(WsMessageContext ctx, AuthData auth, GameData game) {
        String username = auth.username();
        String role;

        if (username.equals(game.whiteUsername())) {
            role = "WHITE";
        } else if (username.equals(game.blackUsername())) {
            role = "BLACK";
        } else {
            role = "observer";
        }

        connections.add(game.gameID(), ctx);

        ctx.send(gson.toJson(new LoadGameMessage(game.game())));

        NotificationMessage notification = new NotificationMessage(
                username + " connected to the game as " + role);

        connections.broadcast(game.gameID(), notification, ctx);
    }
}