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
import websocket.commands.MakeMoveCommand;
import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPosition;
import chess.InvalidMoveException;

public class WebSocketHandler {
    private final ConnectionManager connections = new ConnectionManager();
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final Gson gson = new Gson();

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    public synchronized void onMessage(WsMessageContext ctx) {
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
                case MAKE_MOVE -> {
                    MakeMoveCommand moveCommand = gson.fromJson(
                            ctx.message(), MakeMoveCommand.class);
                    makeMove(ctx, auth, game, moveCommand);
                }
                case LEAVE -> leave(ctx, auth, game);
                case RESIGN -> resign(ctx, auth, game);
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

    private void makeMove(WsMessageContext ctx, AuthData auth,
                          GameData game, MakeMoveCommand command)
            throws DataAccessException {

        if (game.game().isGameOver()) {
            sendError(ctx, "Game is over");
            return;
        }

        ChessGame.TeamColor playerColor = getPlayerColor(auth, game);

        if (playerColor == null) {
            sendError(ctx, "Observers cannot make moves");
            return;
        }

        if (playerColor != game.game().getTeamTurn()) {
            sendError(ctx, "It is not your turn");
            return;
        }

        ChessMove move = command.getMove();

        if (move == null
                || !isValidPosition(move.getStartPosition())
                || !isValidPosition(move.getEndPosition())) {
            sendError(ctx, "Invalid move");
            return;
        }

        try {
            game.game().makeMove(move);
        } catch (InvalidMoveException e) {
            sendError(ctx, "Illegal move");
            return;
        }

        String gameStatus = evaluateGameStatus(game.game());
        gameDAO.updateGame(game);

        LoadGameMessage loadGame = new LoadGameMessage(game.game());
        connections.broadcast(game.gameID(), loadGame, null);

        NotificationMessage notification = new NotificationMessage(
                auth.username() + " moved from "
                        + formatPosition(move.getStartPosition()) + " to "
                        + formatPosition(move.getEndPosition()));

        connections.broadcast(game.gameID(), notification, ctx);

        if (gameStatus != null) {
            NotificationMessage statusNotification = new NotificationMessage(gameStatus);
            connections.broadcast(game.gameID(), statusNotification, null);
        }
    }

    private ChessGame.TeamColor getPlayerColor(AuthData auth, GameData game) {
        if (auth.username().equals(game.whiteUsername())) {
            return ChessGame.TeamColor.WHITE;
        }

        if (auth.username().equals(game.blackUsername())) {
            return ChessGame.TeamColor.BLACK;
        }

        return null;
    }

    private boolean isValidPosition(ChessPosition position) {
        return position != null
                && position.getRow() >= 1
                && position.getRow() <= 8
                && position.getColumn() >= 1
                && position.getColumn() <= 8;
    }

    private String formatPosition(ChessPosition position) {
        char column = (char) ('a' + position.getColumn() - 1);
        return String.valueOf(column) + position.getRow();
    }

    private String evaluateGameStatus(ChessGame game) {
        ChessGame.TeamColor nextTurn = game.getTeamTurn();

        if (game.isInCheckmate(nextTurn)) {
            game.setGameOver(true);
            return nextTurn + " is in checkmate. Game over!";
        }

        if (game.isInStalemate(nextTurn)) {
            game.setGameOver(true);
            return "Stalemate. Game over!";
        }

        if (game.isInCheck(nextTurn)) {
            return nextTurn + " is in check";
        }

        return null;
    }

    private void leave(WsMessageContext ctx, AuthData auth, GameData game)
            throws DataAccessException {

        ChessGame.TeamColor playerColor = getPlayerColor(auth, game);

        if (playerColor == ChessGame.TeamColor.WHITE) {
            gameDAO.updateGame(new GameData(
                    game.gameID(), null, game.blackUsername(),
                    game.gameName(), game.game()));
        } else if (playerColor == ChessGame.TeamColor.BLACK) {
            gameDAO.updateGame(new GameData(
                    game.gameID(), game.whiteUsername(), null,
                    game.gameName(), game.game()));
        }

        connections.remove(game.gameID(), ctx);

        NotificationMessage notification = new NotificationMessage(
                auth.username() + " left the game");

        connections.broadcast(game.gameID(), notification, ctx);
    }

    private void resign(WsMessageContext ctx, AuthData auth, GameData game)
            throws DataAccessException {

        ChessGame.TeamColor playerColor = getPlayerColor(auth, game);

        if (playerColor == null) {
            sendError(ctx, "Observers cannot resign");
            return;
        }

        if (game.game().isGameOver()) {
            sendError(ctx, "Game is already over");
            return;
        }

        game.game().setGameOver(true);
        gameDAO.updateGame(game);

        NotificationMessage notification = new NotificationMessage(
                auth.username() + " resigned. Game over!");

        connections.broadcast(game.gameID(), notification, null);
    }
}