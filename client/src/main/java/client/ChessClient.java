package client;

import java.util.Scanner;
import model.AuthData;
import chess.ChessBoard;
import chess.ChessGame;
import ui.ChessBoardRenderer;
import java.util.List;
import chess.ChessGame;
import websocket.ServerMessageObserver;
import websocket.messages.ServerMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ErrorMessage;
import chess.ChessPosition;
import chess.ChessMove;
import chess.ChessPiece;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

public class ChessClient implements ServerMessageObserver {

    private final Scanner scanner = new Scanner(System.in);
    private boolean running = true;

    private final ServerFacade facade = new ServerFacade(8080);
    private AuthData currentUser;

    private Integer currentGameID;
    private volatile ChessGame currentGame;
    private ChessGame.TeamColor playerColor;

    public void run() {
        System.out.println("♕ Welcome to CS 240 Chess!");
        System.out.println("Type 'help' to see available commands.");

        while (running) {

            printPrompt();
            String input = scanner.nextLine().trim().toLowerCase();

            if (isInGame()) {
                handleGameplayCommand(input);
                continue;
            }

            switch (input) {
                case "help" -> showHelp();

                case "quit" -> {
                    if (!isLoggedIn()) {
                        System.out.println("Goodbye!");
                        running = false;
                    } else {
                        System.out.println("Please log out before quitting.");
                    }
                }

                case "register" -> {
                    if (!isLoggedIn()) {
                        register();
                    } else {
                        System.out.println("You are already logged in.");
                    }
                }

                case "login" -> {
                    if (!isLoggedIn()) {
                        login();
                    } else {
                        System.out.println("You are already logged in.");
                    }
                }

                case "logout" -> {
                    if (isLoggedIn()) {
                        logout();
                    } else {
                        System.out.println("You must be logged in to use this command.");
                    }
                }

                case "create" -> {
                    if (isLoggedIn()) {
                        createGame();
                    } else {
                        System.out.println("You must be logged in to create a game.");
                    }
                }

                case "list" -> {
                    if (isLoggedIn()) {
                        listGames();
                    } else {
                        System.out.println("You must be logged in to list games.");
                    }
                }

                case "play" -> {
                    if (isLoggedIn()) {
                        playGame();
                    } else {
                        System.out.println("You must be logged in to play a game.");
                    }
                }

                case "observe" -> {
                    if (isLoggedIn()) {
                        observeGame();
                    } else {
                        System.out.println("You must be logged in to observe a game.");
                    }
                }

                default -> System.out.println(
                        "Unknown command. Type 'help' for available commands."
                );
            }

        }
    }

    private void showHelp() {
        if (isLoggedIn()) {
            System.out.println("""
                Available commands:
                  help    - Show available commands
                  logout  - Log out of your account
                  create  - Create a new chess game
                  list    - List available chess games
                  play    - Join a chess game as a player
                  observe - Observe a chess game
                """);
        } else {
            System.out.println("""
                Available commands:
                  help     - Show available commands
                  quit     - Exit the application
                  login    - Log in to your account
                  register - Create a new account
                """);
        }
    }

    private void showGameplayHelp() {
        System.out.println("""
            Available commands:
              help      - Display available commands
              redraw    - Redraw the chessboard
              move      - Move a chess piece
              leave     - Leave the current game
              resign    - Resign from the current game
              highlight - Highlight legal moves for a piece

            Enter board positions using coordinates such as e2 or h8.
            """);
    }

    private void register() {
        try {
            System.out.print("Username: ");
            String username = scanner.nextLine().trim();

            System.out.print("Password: ");
            String password = scanner.nextLine();

            System.out.print("Email: ");
            String email = scanner.nextLine().trim();

            currentUser = facade.register(username, password, email);

            System.out.println("Registration successful!");
            System.out.println("Welcome, " + currentUser.username() + "!");

        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void login() {
        try {
            System.out.print("Username: ");
            String username = scanner.nextLine().trim();

            System.out.print("Password: ");
            String password = scanner.nextLine();

            currentUser = facade.login(username, password);

            System.out.println("Login successful!");
            System.out.println("Welcome back, " + currentUser.username() + "!");

        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void logout() {
        try {
            facade.logout(currentUser.authToken());

            String username = currentUser.username();
            currentUser = null;

            System.out.println("Logout successful!");
            System.out.println("Goodbye, " + username + "!");

        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void createGame() {
        try {
            System.out.print("Game name: ");
            String gameName = scanner.nextLine().trim();

            if (gameName.isEmpty()) {
                System.out.println("Game name cannot be empty.");
                return;
            }

            facade.createGame(currentUser.authToken(), gameName);

            System.out.println("Game created successfully!");
            System.out.println("Game name: " + gameName);

        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void listGames() {
        try {
            var games = facade.listGames(currentUser.authToken());

            if (games.isEmpty()) {
                System.out.println("No chess games available.");
                return;
            }

            System.out.println("\nAvailable Chess Games:");

            for (int i = 0; i < games.size(); i++) {
                var game = games.get(i);

                String whitePlayer = game.whiteUsername() == null
                        ? "Available"
                        : game.whiteUsername();

                String blackPlayer = game.blackUsername() == null
                        ? "Available"
                        : game.blackUsername();

                System.out.println((i + 1) + ". " + game.gameName());
                System.out.println("   White: " + whitePlayer);
                System.out.println("   Black: " + blackPlayer);
            }

        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private ServerFacade.GameSummary selectGame(
            List<ServerFacade.GameSummary> games) {

        if (games.isEmpty()) {
            System.out.println("No chess games available.");
            return null;
        }

        for (int i = 0; i < games.size(); i++) {
            System.out.println(
                    (i + 1) + ". " + games.get(i).gameName()
            );
        }

        System.out.print("\nEnter game number: ");
        String selection = scanner.nextLine().trim();

        int gameNumber;

        try {
            gameNumber = Integer.parseInt(selection);
        } catch (NumberFormatException e) {
            System.out.println("Please enter a valid game number.");
            return null;
        }

        if (gameNumber < 1 || gameNumber > games.size()) {
            System.out.println("Game number is out of range.");
            return null;
        }

        return games.get(gameNumber - 1);
    }

    private void playGame() {
        try {
            var games = facade.listGames(currentUser.authToken());

            System.out.println("\nSelect a Chess Game:");
            var selectedGame = selectGame(games);

            if (selectedGame == null) {
                return;
            }

            System.out.println("Selected game: " + selectedGame.gameName());

            System.out.print("Choose your color (WHITE/BLACK): ");
            String selectedColor = scanner.nextLine().trim().toUpperCase();

            if (!selectedColor.equals("WHITE") && !selectedColor.equals("BLACK")) {
                System.out.println("Invalid color. Please choose WHITE or BLACK.");
                return;
            }

            facade.joinGame(
                    currentUser.authToken(),
                    selectedColor,
                    selectedGame.gameID()
            );

            System.out.println("Successfully joined the game!");
            System.out.println("Game: " + selectedGame.gameName());
            System.out.println("Playing as: " + selectedColor);

            currentGameID = selectedGame.gameID();
            playerColor = ChessGame.TeamColor.valueOf(selectedColor);

            facade.connectToGame(
                    currentUser.authToken(),
                    currentGameID,
                    this
            );

        } catch (Exception e) {
            currentGameID = null;
            currentGame = null;
            playerColor = null;
            System.out.println(e.getMessage());
        }
    }

    private void observeGame() {
        try {
            var games = facade.listGames(currentUser.authToken());

            System.out.println("\nSelect a Chess Game to Observe:");
            var selectedGame = selectGame(games);

            if (selectedGame == null) {
                return;
            }

            System.out.println("Observing game: " + selectedGame.gameName());

            currentGameID = selectedGame.gameID();
            playerColor = null;

            facade.connectToGame(
                    currentUser.authToken(),
                    currentGameID,
                    this
            );

        } catch (Exception e) {
            currentGameID = null;
            currentGame = null;
            playerColor = null;
            System.out.println(e.getMessage());
        }
    }

    private void leaveGame() {
        try {
            facade.leaveGame(
                    currentUser.authToken(),
                    currentGameID
            );

            currentGameID = null;
            currentGame = null;
            playerColor = null;

            System.out.println("Successfully left the game.");

        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void makeMove() {
        if (playerColor == null) {
            System.out.println("Observers cannot make moves.");
            return;
        }

        if (currentGame == null) {
            System.out.println("Game state is not available yet.");
            return;
        }

        System.out.print("Enter starting position (e.g., e2): ");
        ChessPosition start = parsePosition(scanner.nextLine());

        if (start == null) {
            System.out.println("Invalid starting position.");
            return;
        }

        System.out.print("Enter ending position (e.g., e4): ");
        ChessPosition end = parsePosition(scanner.nextLine());

        if (end == null) {
            System.out.println("Invalid ending position.");
            return;
        }

        ChessPiece piece = currentGame.getBoard().getPiece(start);
        ChessPiece.PieceType promotion = null;

        if (piece != null && piece.getPieceType() == ChessPiece.PieceType.PAWN) {
            int promotionRow = piece.getTeamColor() == ChessGame.TeamColor.WHITE
                    ? 8 : 1;

            if (end.getRow() == promotionRow) {
                promotion = choosePromotion();

                if (promotion == null) {
                    System.out.println("Invalid promotion piece.");
                    return;
                }
            }
        }

        ChessMove move = new ChessMove(start, end, promotion);

        try {
            facade.makeMove(
                    currentUser.authToken(),
                    currentGameID,
                    move
            );
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void resignGame() {
        if (playerColor == null) {
            System.out.println("Observers cannot resign.");
            return;
        }

        System.out.print("Are you sure you want to resign? (yes/no): ");
        String confirmation = scanner.nextLine().trim();

        if (!confirmation.equalsIgnoreCase("yes")) {
            System.out.println("Resignation cancelled.");
            return;
        }

        try {
            facade.resignGame(currentUser.authToken(), currentGameID);
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    private void highlightLegalMoves() {
        ChessGame game = currentGame;

        if (game == null) {
            System.out.println("Game state is not available yet.");
            return;
        }

        System.out.print("Enter piece position (e.g., e2): ");
        ChessPosition position = parsePosition(scanner.nextLine());

        if (position == null) {
            System.out.println("Invalid position.");
            return;
        }

        if (game.getBoard().getPiece(position) == null) {
            System.out.println("No piece at the selected position.");
            return;
        }

        Set<ChessPosition> destinations = getLegalDestinations(game, position);

        ChessGame.TeamColor perspective = playerColor == null
                ? ChessGame.TeamColor.WHITE : playerColor;

        new ChessBoardRenderer().drawBoard(
                game.getBoard(), perspective, position, destinations);
    }

    private boolean isLoggedIn() {
        return currentUser != null;
    }

    private boolean isInGame() {
        return currentGameID != null;
    }

    private void printPrompt() {
        String state;

        if (isInGame()) {
            state = "GAMEPLAY";
        } else if (isLoggedIn()) {
            state = "POSTLOGIN";
        } else {
            state = "PRELOGIN";
        }

        System.out.print("\n[" + state + "] >>> ");
    }

    @Override
    public void notify(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                LoadGameMessage loadGame = (LoadGameMessage) message;
                currentGame = loadGame.getGame();
                System.out.println();
                redrawBoard();
            }
            case NOTIFICATION -> {
                NotificationMessage notification = (NotificationMessage) message;
                System.out.println("\n" + notification.getMessage());
            }
            case ERROR -> {
                ErrorMessage error = (ErrorMessage) message;
                System.out.println("\n" + error.getErrorMessage());
            }
        }

        if (isInGame()) {
            printPrompt();
        }
    }

    private void handleGameplayCommand(String input) {
        switch (input) {
            case "help" -> showGameplayHelp();
            case "redraw" -> redrawBoard();
            case "leave" -> leaveGame();
            case "move" -> makeMove();
            case "resign" -> resignGame();
            case "highlight" -> highlightLegalMoves();

            default -> System.out.println(
                    "Unknown gameplay command. Type 'help' for available commands."
            );
        }
    }

    private void redrawBoard() {
        ChessGame game = currentGame;

        if (game == null) {
            System.out.println("Game state is not available yet.");
            return;
        }

        ChessGame.TeamColor perspective = playerColor == null
                ? ChessGame.TeamColor.WHITE
                : playerColor;

        ChessBoardRenderer renderer = new ChessBoardRenderer();
        renderer.drawBoard(game.getBoard(), perspective);
    }

    private ChessPosition parsePosition(String input) {
        input = input.trim().toLowerCase();

        if (!input.matches("[a-h][1-8]")) {
            return null;
        }

        int col = input.charAt(0) - 'a' + 1;
        int row = input.charAt(1) - '0';

        return new ChessPosition(row, col);
    }

    private Set<ChessPosition> getLegalDestinations(
            ChessGame game, ChessPosition position) {
        Set<ChessPosition> destinations = new HashSet<>();
        Collection<ChessMove> moves = game.validMoves(position);

        if (moves != null) {
            for (ChessMove move : moves) {
                destinations.add(move.getEndPosition());
            }
        }

        return destinations;
    }

    private ChessPiece.PieceType choosePromotion() {
        System.out.print("Promote to (QUEEN/ROOK/BISHOP/KNIGHT): ");
        String choice = scanner.nextLine().trim().toUpperCase();

        return switch (choice) {
            case "QUEEN" -> ChessPiece.PieceType.QUEEN;
            case "ROOK" -> ChessPiece.PieceType.ROOK;
            case "BISHOP" -> ChessPiece.PieceType.BISHOP;
            case "KNIGHT" -> ChessPiece.PieceType.KNIGHT;
            default -> null;
        };
    }
}