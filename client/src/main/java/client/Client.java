package client;

import chess.*;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import model.GameData;
import model.*;
import org.jetbrains.annotations.NotNull;
import websocket.messages.ErrorMessage;
import websocket.messages.ServerMessage;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

import static java.lang.Integer.parseInt;
import static ui.EscapeSequences.*;

public class Client implements ServerMessageObserver {
    private String host;
    private int port;
    enum ClientState {
        LOGGEDOUT,
        LOGGEDIN,
        DISPLAYGAME
    }
    String currUserAuthToken;
    Map<Integer, Integer> gameList = new HashMap<>();
    //server facade instance
    private ServerFacade serverFacade;
    private ChessGame chessGame;
    private ChessBoard gameBoard;
    private ClientState clientState = ClientState.LOGGEDOUT;
    private ChessGame.TeamColor userTeamColor;
    private int activeGameID = -1;
    //websocket facade instance
    WebSocketFacade webSocketFacade;
    private PrintStream outStream;
    private Scanner terminalScanner;
    private BoardDrawer boardDrawer;
    private static final Pattern posPattern = Pattern.compile("[a-h][1-8]");

    public Client(String host, int port) throws Exception {
        this.host = host;
        this.port = port;
        serverFacade = new ServerFacade(host, port);
        webSocketFacade = new WebSocketFacade(host, port, this);
        outStream = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        outStream.println("♕ Welcome to 240 Chess. Type help to see how gameplay works.");
        Scanner scanner = new Scanner(System.in);
        terminalScanner = scanner;
        stateMachineHandler(outStream, scanner);
        serverFacade.clearApp();
    }

    public Client() throws Exception {
        host = "localhost";
        port = 8080;
        serverFacade = new ServerFacade(host, port);
        outStream = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        outStream.println("♕ Welcome to 240 Chess. Type help to see how gameplay works.");
        Scanner scanner = new Scanner(System.in);
        stateMachineHandler(outStream, scanner);
    }

    @Override
    public void notify(ServerMessage serverMessage) {
        switch (serverMessage.getServerMessageType()) {
            case LOAD_GAME -> {
                chessGame = serverMessage.getGame().game();
                gameBoard = chessGame.getBoard();
                outStream.print("\n");
                boardDrawer.displayChessBoard(outStream, gameBoard, new ArrayList<>());
            }
            case NOTIFICATION -> printServerNotification(serverMessage.getMessage());
            case ERROR -> {
                if (serverMessage instanceof ErrorMessage err) {
                    printServerError(err.getErrorMessage());
                } else {
                    printServerError(serverMessage.getMessage());
                }
            }
        }
    }

    private void printServerError(String msg) {
        outStream.print(SET_TEXT_COLOR_RED);
        outStream.print("Error: " + msg + "\n");
    }

    private void printServerNotification(String msg) {
        outStream.print(SET_TEXT_COLOR_MAGENTA);
        outStream.print("Notification: " + msg + "\n");
    }

    private void stateMachineHandler(PrintStream out, Scanner scanner) {
        while (true) {
            switch (clientState) {
                case ClientState.LOGGEDOUT -> {
                    if (!loggedOutUI(out, scanner)) {
                        return;
                    }
                }
                case ClientState.LOGGEDIN -> {
                    if (!loggedInUI(out, scanner)) {
                        return;
                    }
                }
                case ClientState.DISPLAYGAME -> {
                    if (!gameplayUI(out, scanner)) {
                        return;
                    }
                }
            }
        }
    }

    private boolean loggedOutUI(PrintStream out, Scanner scanner) {
        out.print(RESET_TEXT_COLOR);
        out.print("[LOGGED_OUT]>>> ");

        String line = scanner.nextLine();
        out.print(SET_TEXT_COLOR_BLUE);
        String[] response = {};
        if (line.equalsIgnoreCase("quit")) {
            return false;
        } else if (line.equalsIgnoreCase("help")) {
            response = new String[]{"Please create an account and/or login using the following commands:",
                    "register <USERNAME> <PASSWORD> <EMAIL> - to create an account",
                    "login <USERNAME> <PASSWORD> - to play chess",
                    "quit - exit application",
                    "help - description possible commands"};
        } else if (line.startsWith("register")) {
            response = registerCommand(out, line);
        } else if (line.startsWith("login")) {
            response = loginCommand(out, line);
        } else {
            response = getErrorResponse("The command you entered is not a valid command. Please type help to see what the command options are.");
        }
        printWIndent(out, response);
        return true;
    }

    private boolean loggedInUI(PrintStream out, Scanner scanner) {
        out.print(RESET_TEXT_COLOR);
        out.print("[LOGGED_IN]>>> ");

        String line = scanner.nextLine();
        out.print(SET_TEXT_COLOR_BLUE);
        String[] response = new String[]{""};
        if (line.equalsIgnoreCase("quit")) {
            return false;
        } else if (line.equalsIgnoreCase("help")) {
            response = new String[]{"Now that you are logged in, these are the available commands:",
                    "create <NAME> - creates a new game",
                    "list - list all games",
                    "join <ID> [WHITE or BLACK] - join a game as the specified team color",
                    "observe <ID> - observe the specified game",
                    "logout - to finish game play",
                    "quit - exit application",
                    "help - description of possible commands"};
        } else if (line.startsWith("create")) {
            response = createGameCommand(out, line);
        } else if (line.startsWith("join")) {
            response = joinGameCommand(out, line);
        } else if (line.startsWith("list")) {
            response = listGamesCommand(out);
        } else if (line.startsWith("observe")) {
            response = observeCommand(out, line, response);
        } else if (line.equalsIgnoreCase("logout")) {
            response = logoutCommand(out);
        } else {
            response = getErrorResponse("The command you entered is not a valid command. Please type help to see what the command options are.");
        }
        printWIndent(out, response);
        return true;
    }

    private boolean gameplayUI(PrintStream out, Scanner scanner) {
        out.print(RESET_TEXT_COLOR);
        out.print(RESET_BG_COLOR);
        out.print("[GAMEPLAY]>>>\n ");
        out.print(SET_TEXT_COLOR_BLUE);

        String line = scanner.nextLine();
        String[] response;
        if (line.equalsIgnoreCase("quit")) {
            return false;
        } else if (line.equalsIgnoreCase("help")) {
            response = new String[]{
                    "redraw - redraws the chess board",
                    "leave - leave the game",
                    "move <INITIAL LOCATION> to <FINAL LOCATION> - input the move you want to make",
                    "resign - accept defeat at the hand of the mighty conquerer",
                    "highlight <PIECE LOCATION> - highlight legal moves for the selected piece",
                    "help - description possible commands"};
        } else if (line.equalsIgnoreCase("redraw")) {
            response = redrawCommand(out);
        } else if (line.equalsIgnoreCase("leave")) {
            response = leaveCommand(out);
        } else if (line.startsWith("move")) {
            response = moveCommand(out, line);
        } else if (line.equalsIgnoreCase("resign")) {
            response = resignCommand();
        } else if (line.startsWith("highlight")) {
            response = highlightCommand(out, line);
        } else if (line.equalsIgnoreCase("logout")) {
            response = logoutCommand(out);
        } else {
            response = getErrorResponse("The command you entered is not a valid command. Please type help to see what the command options are.");
        }
        printWIndent(out, response);
        return true;
    }

    @NotNull
    private String[] getErrorResponse(String msg) {
        String[] response;
        outStream.print(SET_TEXT_COLOR_RED);
        response = new String[]{"Error: " + msg};
        return response;
    }

    private String[] loginCommand(PrintStream out, String line) {
        String[] response;
        String[] params = line.split(" ");
        // send this list to server facade
        if (params.length != 3) {
            response = getErrorResponse("Login parameters were not entered correctly. Please follow this " +
                    "syntax: login <USERNAME> <PASSWORD> - to play chess");
        } else {
            HTTPRequestResponse reqResponse = serverFacade.login(new LoginRequest(params[1], params[2]));
            if (!reqResponse.success()) {
                out.print(SET_TEXT_COLOR_RED);
            } else {
                clientState = ClientState.LOGGEDIN;
                JsonObject httpBody = JsonParser.parseString(reqResponse.httpBody()).getAsJsonObject();
                currUserAuthToken = httpBody.get("authToken").getAsString();
            }
            response = new String[]{reqResponse.message()};
        }
        return response;
    }

    private String[] registerCommand(PrintStream out, String line) {
        String[] response;
        String[] params = line.split(" ");
        if (params.length != 4) {
            response = getErrorResponse("Register parameters were not entered correctly. Please follow this syntax:" +
                    "register <USERNAME> <PASSWORD> <EMAIL> - to create an account");
        }
        // send this list to server facade
        else {
            HTTPRequestResponse registerResponse = serverFacade.register(new RegisterRequest(params[1], params[2], params[3]));
            if (!registerResponse.success()) {
                response = getErrorResponse(registerResponse.message());
                return response;
            }
            HTTPRequestResponse loginResponse = serverFacade.login(new LoginRequest(params[1], params[2]));
            if (!loginResponse.success()) {
                out.print(SET_TEXT_COLOR_RED);
            } else {
                JsonObject httpBody = JsonParser.parseString(loginResponse.httpBody()).getAsJsonObject();
                currUserAuthToken = httpBody.get("authToken").getAsString();
                clientState = ClientState.LOGGEDIN;
            }
            response = new String[]{registerResponse.message(), loginResponse.message()};

        }
        return response;
    }

    private String[] logoutCommand(PrintStream out) {
        String[] response;
        HTTPRequestResponse reqResponse = serverFacade.logout();
        if (!reqResponse.success()) {
            out.print(SET_TEXT_COLOR_RED);
        } else {
            clientState = ClientState.LOGGEDOUT;
        }
        response = new String[]{reqResponse.message()};
        return response;
    }

    private String[] observeCommand(PrintStream out, String line, String[] response) {
        String[] params = line.split(" ");
        if (params.length != 2) {
            response = getErrorResponse("Observe parameters were not entered correctly. Please follow this syntax:" +
                    "observe <ID> - observe the specified game");
        } else {
            int listGameIndex = parseInt(params[1]);
            activeGameID = gameList.get(listGameIndex);
            webSocketFacade.observeGame(currUserAuthToken, activeGameID);
            userTeamColor = ChessGame.TeamColor.WHITE;
            clientState = ClientState.DISPLAYGAME;
            boardDrawer = new BoardDrawer(outStream, userTeamColor);
        }
        return response;
    }

    private String[] listGamesCommand(PrintStream out) {
        String[] response;
        HTTPRequestResponse reqResponse = serverFacade.listGames();
        if (!reqResponse.success()) {
            response = getErrorResponse(reqResponse.message());
        } else {
            // print out each of the games
            JsonObject httpBody = JsonParser.parseString(reqResponse.httpBody()).getAsJsonObject();
            Map<String, Collection<GameData>> games = new Gson().fromJson(httpBody, new TypeToken<Map<String, Collection<GameData>>>() {
            }.getType());
            List<String> gameDescriptions = new ArrayList<>();
            gameList.clear();
            for (GameData game : games.get("games")) {
                String wUsername;
                String bUsername;
                if (game.whiteUsername() == null) {
                    wUsername = "No white player";
                } else {
                    wUsername = game.whiteUsername();
                }
                if (game.blackUsername() == null) {
                    bUsername = "No black player";
                } else {
                    bUsername = game.blackUsername();
                }
                int gameListIndex = gameList.size() + 1;
                gameList.put(gameListIndex, game.gameID());
                String gameDescription = "Game #" + gameListIndex + "  -  [Name: " + game.gameName() + ", White Player Username: " + wUsername +
                        ", Black Player Username: " + bUsername + "]";
                gameDescriptions.add(gameDescription);
            }
            response = gameDescriptions.toArray(new String[gameDescriptions.size()]);
        }
        return response;
    }

    private String[] joinGameCommand(PrintStream out, String line) {
        String[] response;
        String[] params = line.split(" ");
        // send this list to server facade
        if (params.length != 3) {
            response = getErrorResponse("Join parameters were not entered correctly. Please follow this syntax:" +
                    "join <ID> [WHITE or BLACK] - join a game as the specified team color");
        }
        else {
            if (params[2].equalsIgnoreCase("white")) {
                userTeamColor = ChessGame.TeamColor.WHITE;
            } else {
                userTeamColor = ChessGame.TeamColor.BLACK;
            }
            boardDrawer = new BoardDrawer(outStream, userTeamColor);
            // send http request
            try {
                int listGameIndex = parseInt(params[1]);
                int gameID = gameList.get(listGameIndex);
                activeGameID = gameID;
                HTTPRequestResponse reqResponse = serverFacade.joinGame(params[2], gameID);
                if (!reqResponse.success()) {
                    response = getErrorResponse("The command failed for one of two reasons: " +
                            "The game you are trying to join does not exist. " +
                            reqResponse.message());
                    return response;
                } else {
                    clientState = ClientState.DISPLAYGAME;
                    response = new String[]{reqResponse.message()};
                }
            } catch (NumberFormatException e) {
                response = getErrorResponse("The game ID must be a number.");
            }
            // send web socket CONNECT command
            webSocketFacade.joinGame(currUserAuthToken, activeGameID);
        }
        return response;
    }

    private String[] createGameCommand(PrintStream out, String line) {
        String[] response;
        String[] params = line.split(" ");
        if (params.length != 2) {
            response = getErrorResponse("Create parameters were not entered correctly. Please follow this syntax:"+
                    "create <NAME> - creates a new game");
        } else {
            HTTPRequestResponse reqResponse = serverFacade.createGame(params[1]);
            if (!reqResponse.success()) {
                response = getErrorResponse(reqResponse.message());
            } else {
                JsonObject httpBody = JsonParser.parseString(reqResponse.httpBody()).getAsJsonObject();
                Map<String, Integer> game = new Gson().fromJson(httpBody, new TypeToken<Map<String, Integer>>() {
                }.getType());
                int gameListIndex = gameList.size() + 1;
                gameList.put(gameListIndex, game.get("gameID"));
                response = new String[]{reqResponse.message()};
            }
        }
        return response;
    }

    private String[] highlightCommand(PrintStream out, String line) {
        String[] response;
        String[] params = line.split(" ");
        if (params.length != 2) {
            response = getErrorResponse("Highlight moves command was not entered correctly. Please follow this syntax:"+
                    "highlight <PIECE LOCATION> - highlight legal moves for the selected piece");
        } else {
            if (activeGameID != -1) {
                boolean valid = posPattern.matcher(params[1]).matches();
                if (!valid) {
                    response = getErrorResponse("The syntax of your position command is incorrect. Please use <letter><number> (i.e. a2).");
                    return response;
                }
                boardDrawer.displayMoveOptions(params[1], chessGame);
                response = new String[]{};
            } else {
                response = new String[]{"You have not selected a game to join or observe. Please do that, " +
                        "so your highlight moves request can be completed."};
            }
        }
        return response;
    }

    private String[] resignCommand() {
        outStream.print("Do you yield (yes/no)? ");
        String line = terminalScanner.nextLine().toLowerCase();
        if (line.equals("yes")) {
            webSocketFacade.resignGame(currUserAuthToken, activeGameID);
        } else {
            outStream.println("May you fight with the strength of a thousand suns.");
        }
        String[] response = {};
        return response;
    }

    private String[] moveCommand(PrintStream out, String line) {
        // "move <INITIAL LOCATION> to <FINAL LOCATION> - input the move you want to make"
        String[] response = {};
        String[] params = line.split(" ");
        if (params.length != 4 && params.length != 5) {
            response = getErrorResponse("Make move command was not entered correctly. Please follow this syntax:"+
                    "move <INITIAL LOCATION> to <FINAL LOCATION> <PROMOTION PIECE>");
        } else if (activeGameID != -1) {
            boolean valid = posPattern.matcher(params[1]).matches() && posPattern.matcher(params[3]).matches();
            if (!valid) {
                response = getErrorResponse("The syntax of your position command is incorrect. Please use <letter><number> (i.e. a2).");
                return response;
            }
            ChessPosition startPos = boardDrawer.getPositionFromString(params[1]);
            ChessPosition endPos = boardDrawer.getPositionFromString(params[3]);
            ChessMove move = null;
            if (params.length == 4) {
                move = new ChessMove(startPos, endPos);
            }
            if (params.length == 5) {
                ChessPiece.PieceType promotionType = null;
                switch (params[4].toLowerCase()) {
                    case ("pawn") -> {
                        promotionType = ChessPiece.PieceType.PAWN;
                    }
                    case ("queen") -> {
                        promotionType = ChessPiece.PieceType.QUEEN;
                    }
                    case ("rook") -> {
                        promotionType = ChessPiece.PieceType.ROOK;
                    }
                    case ("knight") -> {
                        promotionType = ChessPiece.PieceType.KNIGHT;
                    }
                    case ("bishop") -> {
                        promotionType = ChessPiece.PieceType.BISHOP;
                    }
                    default -> {
                        response = getErrorResponse("That is not an allowed promotion piece.");
                        return response;
                    }
                }
                move = new ChessMove(startPos, endPos, promotionType);
            }
            webSocketFacade.makeMove(currUserAuthToken, activeGameID, move);
            response = new String[]{};
        } else {
            response = new String[]{"You have not selected a game to join or observe. " +
                    "Please do that, so your highlight moves request can be completed."};
        }
        return response;
    }

    private String[] leaveCommand(PrintStream out) {
        webSocketFacade.leaveGame(currUserAuthToken, activeGameID);
        clientState = ClientState.LOGGEDIN;
        String[] response = {};
        return response;
    }

    private String[] redrawCommand(PrintStream out) {
        boardDrawer.displayChessBoard(out, gameBoard, new ArrayList<>());
        String[] response = {};
        return response;
    }

    private void printWIndent(PrintStream out, String[] msg) {
        for (var line : msg) {
            out.print("   " + line + "\n");
        }
    }
}
