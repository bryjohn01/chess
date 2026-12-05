package client;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import ui.ChessBoardRenderer;
import java.util.Collection;
import java.util.HashSet;
import java.util.Scanner;
import java.util.Set;

public class GameplayClient {
    private final Scanner scanner;
    private final ServerFacade facade;

    public GameplayClient(Scanner scanner, ServerFacade facade) {
        this.scanner = scanner;
        this.facade = facade;
    }

    public void showGameplayHelp() {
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

    public void redrawBoard(ChessGame game, ChessGame.TeamColor playerColor) {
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

    public void makeMove(String authToken, int gameID,
                         ChessGame currentGame,
                         ChessGame.TeamColor playerColor) {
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
            facade.makeMove(authToken, gameID, move);
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    public void resignGame(String authToken, int gameID,
                           ChessGame.TeamColor playerColor) {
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
            facade.resignGame(authToken, gameID);
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    public void highlightLegalMoves(ChessGame game,
                                    ChessGame.TeamColor playerColor) {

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
}