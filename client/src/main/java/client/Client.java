package client;

import chess.*;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import model.GameData;
import model.*;
import websocket.messages.ErrorMessage;
import websocket.messages.ServerMessage;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static java.lang.Integer.parseInt;
import static ui.EscapeSequences.*;

public class Client implements ServerMessageObserver{
    private  String host;
    private  int port;

    enum ClientState {
        LOGGEDOUT,
        LOGGEDIN,
        DISPLAYGAME
    }

    String currUserAuthToken;
    Map<Integer, Integer> gameList = new HashMap<>();

    //server facade instance
    private  ServerFacade serverFacade;
    private ChessGame chessGame;
    private  ChessBoard gameBoard;
    private  ClientState clientState = ClientState.LOGGEDOUT;;
    private  ChessGame.TeamColor userTeamColor;
    private  int activeGameID = -1;

    //websocket facade instance
    WebSocketFacade webSocketFacade;

    // Board dimensions.
    private  final int BOARD_SIZE_IN_SQUARES = 8;
    private  final int SQUARE_SIZE_IN_PADDED_CHARS = 3;
    private  final int LINE_WIDTH_IN_PADDED_CHARS = 0;

    // Padded characters.
    private  final String THREESPACES = "   ";

    private PrintStream outStream;
    private Scanner terminalScanner;

    public Client(String host, int port) throws Exception {
        this.host = host;
        this.port = port;
        serverFacade = new ServerFacade(host, port);
        webSocketFacade = new WebSocketFacade(host, port, this);
        outStream = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        outStream.println("♕ Welcome to 240 Chess. Type help to see how gameplay works.");
        // TODO: I can get rid of putting scanner as function parameters and point scanner to the class attribute
        Scanner scanner = new Scanner(System.in);
        terminalScanner = scanner;
        stateMachineHandler(outStream, scanner);
        serverFacade.clearApp();
    }
    public Client () throws Exception {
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
        // TODO: print messages that server sends to the client
        switch (serverMessage.getServerMessageType()) {
            case LOAD_GAME -> {
                chessGame = serverMessage.getGame().game();
                gameBoard = chessGame.getBoard();
                outStream.print("\n");
                displayChessBoard(outStream, new ArrayList<>());
            }
            case NOTIFICATION -> printServerNotification(serverMessage.getMessage());
            case ERROR -> {
                if (serverMessage instanceof ErrorMessage err) {
                    printServerError(err.getErrorMessage());
                }
                else {printServerError(serverMessage.getMessage());}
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

    private  void stateMachineHandler(PrintStream out, Scanner scanner) {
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

    private void displayChessBoard(PrintStream out, Collection<ChessPosition> positions) {
        out.print(ERASE_SCREEN);
        drawColDescr(out);
        drawChessBoard(out, positions);
        drawColDescr(out);
        out.print(SET_BG_COLOR_BLACK);
        out.print(SET_TEXT_COLOR_WHITE);
        outStream.print(RESET_TEXT_COLOR);
        outStream.print(RESET_BG_COLOR);
    }

    private  boolean loggedOutUI(PrintStream out, Scanner scanner) {
        out.print(RESET_TEXT_COLOR);
        out.print("[LOGGED_OUT]>>> ");

        String line = scanner.nextLine();
        out.print(SET_TEXT_COLOR_BLUE);
        String[] response = {};
        if (line.equalsIgnoreCase("quit")) {
            return false;
        }
        else if (line.equalsIgnoreCase("help")) {
            response = new String[]{"Please create an account and/or login using the following commands:",
                    "register <USERNAME> <PASSWORD> <EMAIL> - to create an account",
                    "login <USERNAME> <PASSWORD> - to play chess",
                    "quit - exit application",
                    "help - description possible commands"};
        }
        else if (line.startsWith("register")) {
            response = registerCommand(out, line);
        }
        else if (line.startsWith("login")) {
            response = loginCommand(out, line);
        }
        else {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"The command you entered is not a valid command. Please type help to see what the command options are."};
        }
        printWIndent(out, response);
        return true;
    }

    private  boolean loggedInUI(PrintStream out, Scanner scanner) {
        out.print(RESET_TEXT_COLOR);
        out.print("[LOGGED_IN]>>> ");

        String line = scanner.nextLine();
        out.print(SET_TEXT_COLOR_BLUE);
        String[] response = new String[]{""};
        if (line.equalsIgnoreCase("quit")) {
            return false;
        }
        else if (line.equalsIgnoreCase("help")) {
            response = new String[]{"Now that you are logged in, these are the available commands:",
                    "create <NAME> - creates a new game",
                    "list - list all games",
                    "join <ID> [WHITE or BLACK] - join a game as the specified team color",
                    "observe <ID> - observe the specified game",
                    "logout - to finish game play",
                    "quit - exit application",
                    "help - description of possible commands"};
        }
        else if (line.startsWith("create")) {
            response = createGameCommand(out, line);
        }
        else if (line.startsWith("join")) {
            response = joinGameCommand(out, line);
        }
        else if (line.startsWith("list")){
            response = listGamesCommand(out);
        }
        else if (line.startsWith("observe")){
            response = observeCommand(out, line, response);
        }
        else if (line.equalsIgnoreCase("logout")){
            response = logoutCommand(out);
        }
        else {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"The command you entered is not a valid command. Please type help to see what the command options are."};
        }
        printWIndent(out, response);
        return true;
    }

    private boolean gameplayUI(PrintStream out, Scanner scanner) {
        out.print(RESET_TEXT_COLOR);
        out.print(RESET_BG_COLOR);
        out.print("[GAMEPLAY]>>>\n ");

        String line = scanner.nextLine();
        out.print(SET_TEXT_COLOR_BLUE);
        String[] response;
        if (line.equalsIgnoreCase("quit")) {
            return false;
        }
        else if (line.equalsIgnoreCase("help")) {
            response = new String[]{
                    "redraw - redraws the chess board",
                    "leave - leave the game",
                    "move <INITIAL LOCATION> to <FINAL LOCATION> - input the move you want to make",
                    "resign - accept defeat at the hand of the mighty conquerer",
                    "highlight <PIECE LOCATION> - highlight legal moves for the selected piece",
                    "help - description possible commands"};
        }
        else if (line.equalsIgnoreCase("redraw")){
            response = redrawCommand(out);
        }
        else if (line.equalsIgnoreCase("leave")){
            response = leaveCommand(out);
        }
        else if (line.startsWith("move")){
            response = moveCommand(out, line);
        }
        else if (line.equalsIgnoreCase("resign")){
            response = resignCommand();
        }
        else if (line.startsWith("highlight")){
            response = highlightCommand(out, line);
        }
        else if (line.equalsIgnoreCase("logout")){
            response = logoutCommand(out);
        }
        else {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"The command you entered is not a valid command. Please type help to see what the command options are."};
        }
        printWIndent(out, response);
        return true;
    }

    private  String[] loginCommand(PrintStream out, String line) {
        String[] response;
        String[] params =  line.split(" ");
        // send this list to server facade
        if (params.length != 3)
        {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Login parameters were not entered correctly. Please follow this syntax:",
                    "login <USERNAME> <PASSWORD> - to play chess"};
        }
        else {
            HTTPRequestResponse reqResponse = serverFacade.login(new LoginRequest(params[1], params[2]));
            if (!reqResponse.success()) {
                out.print(SET_TEXT_COLOR_RED);
            }
            else {
                clientState = ClientState.LOGGEDIN;
                JsonObject httpBody = JsonParser.parseString(reqResponse.httpBody()).getAsJsonObject();
                currUserAuthToken = httpBody.get("authToken").getAsString();
            }
            response = new String[]{reqResponse.message()};
        }
        return response;
    }

    private  String[] registerCommand(PrintStream out, String line) {
        String[] response;
        String[] params =  line.split(" ");
        if (params.length != 4)
        {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Register parameters were not entered correctly. Please follow this syntax:",
                    "register <USERNAME> <PASSWORD> <EMAIL> - to create an account"};
        }
        // send this list to server facade
        else {
            HTTPRequestResponse registerResponse = serverFacade.register(new RegisterRequest(params[1], params[2], params[3]));
            if (!registerResponse.success()) {
                out.print(SET_TEXT_COLOR_RED);
                response = new String[]{registerResponse.message()};
                return response;
            }
            HTTPRequestResponse loginResponse = serverFacade.login(new LoginRequest(params[1], params[2]));
            if (!loginResponse.success()) {
                out.print(SET_TEXT_COLOR_RED);
            }
            else {
                JsonObject httpBody = JsonParser.parseString(loginResponse.httpBody()).getAsJsonObject();
                currUserAuthToken = httpBody.get("authToken").getAsString();
                clientState = ClientState.LOGGEDIN;
            }
            response = new String[]{registerResponse.message(), loginResponse.message()};

        }
        return response;
    }

    private  String[] logoutCommand(PrintStream out) {
        String[] response;
        HTTPRequestResponse reqResponse = serverFacade.logout();
        if (!reqResponse.success()) {
            out.print(SET_TEXT_COLOR_RED);
        }
        else {clientState = ClientState.LOGGEDOUT;}
        response = new String[]{reqResponse.message()};
        return response;
    }

    private  String[] observeCommand(PrintStream out, String line, String[] response) {
        String[] params =  line.split(" ");
        if (params.length != 2)
        {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Observe parameters were not entered correctly. Please follow this syntax:",
                    "observe <ID> - observe the specified game"};
        }
        else {
            int listGameIndex = parseInt(params[1]);
            activeGameID = gameList.get(listGameIndex);
            webSocketFacade.observeGame(currUserAuthToken, activeGameID);
            userTeamColor = ChessGame.TeamColor.WHITE;
            clientState = ClientState.DISPLAYGAME;
        }
        return response;
    }

    private  String[] listGamesCommand(PrintStream out) {
        String[] response;
        HTTPRequestResponse reqResponse = serverFacade.listGames();
        if (!reqResponse.success()) {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{reqResponse.message()};
        }
        else {
            // print out each of the games
            JsonObject httpBody = JsonParser.parseString(reqResponse.httpBody()).getAsJsonObject();
            Map<String, Collection<GameData>> games = new Gson().fromJson(httpBody, new TypeToken<Map<String,Collection<GameData>>>(){}.getType());
            List<String> gameDescriptions = new ArrayList<>();
            gameList.clear();
            for (GameData game : games.get("games")) {
                String wUsername;
                String bUsername;
                if (game.whiteUsername() == null) {wUsername = "No white player";}
                else {wUsername = game.whiteUsername();}
                if (game.blackUsername() == null) {bUsername = "No black player";}
                else {bUsername = game.blackUsername();}
                int gameListIndex = gameList.size() + 1;
                gameList.put(gameListIndex, game.gameID());
                String gameDescription = "Game #"+ gameListIndex + "  -  [Name: " + game.gameName() + ", White Player Username: " + wUsername +
                        ", Black Player Username: " + bUsername + "]";
                gameDescriptions.add(gameDescription);
            }
            response = gameDescriptions.toArray(new String[gameDescriptions.size()]);
        }
        return response;
    }

    private  String[] joinGameCommand(PrintStream out, String line) {
        String[] response;
        String[] params =  line.split(" ");
        // send this list to server facade
        if (params.length != 3)
        {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Join parameters were not entered correctly. Please follow this syntax:",
                    "join <ID> [WHITE or BLACK] - join a game as the specified team color"};
        }
        else {
            if (params[2].equalsIgnoreCase("white")) {
                userTeamColor = ChessGame.TeamColor.WHITE;
            } else {
                userTeamColor = ChessGame.TeamColor.BLACK;
            }
            // send http request
            try {
                int listGameIndex = parseInt(params[1]);
                // todo: I have to create a game or list a game for the game list to be created. I can't blindly join the first game when I know another client made a game. At the very least I need a catch block for gameList being nul
                int gameID = gameList.get(listGameIndex);
                activeGameID = gameID;
                HTTPRequestResponse reqResponse = serverFacade.joinGame(params[2], gameID);
                if (!reqResponse.success()) {
                    out.print(SET_TEXT_COLOR_RED);
                    response = new String[]{"The command failed for one of two reasons: ", "The game you are trying to join does not exist.",
                            reqResponse.message()};
                    return response;
                }
                else {
                    clientState = ClientState.DISPLAYGAME;
                    response = new String[]{reqResponse.message()};
                }
            }
            catch (NumberFormatException e) {
                out.print(SET_TEXT_COLOR_RED);
                response = new String[]{"The game ID must be a number."};
            }
            // send web socket CONNECT command
            webSocketFacade.joinGame(currUserAuthToken, activeGameID);
        }
        return response;
    }

    private  String[] createGameCommand(PrintStream out, String line) {
        String[] response;
        String[] params =  line.split(" ");
        if (params.length != 2)
        {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Create parameters were not entered correctly. Please follow this syntax:",
                    "create <NAME> - creates a new game"};
        }
        else {
            HTTPRequestResponse reqResponse = serverFacade.createGame(params[1]);
            if (!reqResponse.success()) {
                out.print(SET_TEXT_COLOR_RED);
                response = new String[]{reqResponse.message()};
            }
            else {
                JsonObject httpBody = JsonParser.parseString(reqResponse.httpBody()).getAsJsonObject();
                Map<String, Integer> game = new Gson().fromJson(httpBody, new TypeToken<Map<String,Integer>>(){}.getType());
                int gameListIndex = gameList.size() + 1;
                gameList.put(gameListIndex, game.get("gameID"));
                response = new String[]{reqResponse.message()};
            }
        }
        return response;
    }

    private  String[] highlightCommand(PrintStream out, String line) {
        String[] response;
        String[] params =  line.split(" ");
        if (params.length != 2)
        {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Highlight moves command was not entered correctly. Please follow this syntax:",
                    "highlight <PIECE LOCATION> - highlight legal moves for the selected piece"};
        }
        else {
            if (activeGameID != -1) {
                displayMoveOptions(params[1]);
                response = new String[]{};
            }
            else {
                response = new String[]{"You have not selected a game to join or observe. Please do that, so your highlight moves request can be completed."};
            }
        }
        return response;
    }
    
    private void displayMoveOptions(String pos) {
        ChessPosition startPos = getPositionFromString(pos);
        Collection <ChessMove> validMoves = chessGame.validMoves(startPos);
        Collection<ChessPosition> validEndPositions = new ArrayList<>();
        for (var move : validMoves)
        {
            validEndPositions.add(move.getEndPosition());
        }
        displayChessBoard(outStream, validEndPositions);
    }

    private  String[] resignCommand() {
        outStream.print("Do you yield (yes/no)? ");
        String line = terminalScanner.nextLine().toLowerCase();
        if (line.equals("yes")) {
            webSocketFacade.resignGame(currUserAuthToken, activeGameID);
        }
        else {
            outStream.println("May you fight with the strength of a thousand suns.");
        }
        String[] response = {};
        return response;
    }

    private  String[] moveCommand(PrintStream out, String line) {
        // "move <INITIAL LOCATION> to <FINAL LOCATION> - input the move you want to make"
        String[] response = {};
        String[] params =  line.split(" ");
        if (params.length != 4) {
            out.print(SET_TEXT_COLOR_RED);
            response = new String[]{"Make move command was not entered correctly. Please follow this syntax:",
                    "move <INITIAL LOCATION> to <FINAL LOCATION>"};
        } else if (activeGameID != -1) {
            ChessPosition startPos = getPositionFromString(params[1]);
            ChessPosition endPos = getPositionFromString(params[3]);
            ChessMove move = new ChessMove(startPos, endPos);
            //todo: have an option to put in a promotion piece
            webSocketFacade.makeMove(currUserAuthToken, activeGameID, move);
            response = new String[]{};
        } else {
            response = new String[]{"You have not selected a game to join or observe. Please do that, so your highlight moves request can be completed."};
        }
        return response;
    }

    private ChessPosition getPositionFromString(String pos) {
        ChessPosition chessPosition;
        List<String> cols = List.of("a", "b", "c", "d", "e", "f", "g", "h");
        if (pos.length() != 2) {chessPosition = null;}
        else {
            int row = (int) parseInt(pos.substring(1, 2));
            // we have to add one to the column because it is on list notation
            int col = cols.indexOf(pos.substring(0, 1)) + 1;
            chessPosition = new ChessPosition(row, col);
        }
        return chessPosition;
    }

    private  String[] leaveCommand(PrintStream out) {
        webSocketFacade.leaveGame(currUserAuthToken, activeGameID);
        clientState = ClientState.LOGGEDIN;
        String[] response = {};
        return response;
    }

    private  String[] redrawCommand(PrintStream out) {
        displayChessBoard(out, new ArrayList<>());
        String[] response = {};
        return response;
    }

    private  void drawColDescr(PrintStream out) {
        setDarkGreen(out);
        out.print(THREESPACES);
        String[] headers = {" a ", " b ", " c ", " d ", " e ", " f ", " g ", " h "};
        for (int boardCol = 0; boardCol < BOARD_SIZE_IN_SQUARES; ++boardCol) {
            if (userTeamColor == ChessGame.TeamColor.WHITE){
                drawHeader(out, headers[boardCol]);
            }
            else {drawHeader(out, headers[BOARD_SIZE_IN_SQUARES - 1 - boardCol]);}
            if (boardCol < BOARD_SIZE_IN_SQUARES - 1) {
                out.print(THREESPACES.repeat(LINE_WIDTH_IN_PADDED_CHARS));
            }
        }
        out.print(THREESPACES);
        setBlack(out);
        out.println();
    }

    private  void drawHeader(PrintStream out, String headerText) {
        int prefixLength = SQUARE_SIZE_IN_PADDED_CHARS / 2;
        int suffixLength = SQUARE_SIZE_IN_PADDED_CHARS / 2;

        out.print(THREESPACES.repeat(prefixLength));
        out.print(headerText);
        out.print(THREESPACES.repeat(suffixLength));
    }

    private  void drawChessBoard(PrintStream out, Collection<ChessPosition> positions) {

        for (int boardRow = 0; boardRow < BOARD_SIZE_IN_SQUARES; ++boardRow) {
            drawRowOfSquares(out, boardRow, positions);
        }
    }

    private  void drawRowOfSquares(PrintStream out, int boardRow, Collection<ChessPosition> positions) {
        List<String> rowInd = List.of(" 8 ", " 7 ", " 6 ", " 5 ", " 4 ", " 3 ", " 2 ", " 1 ");
        for (int squareRow = 0; squareRow < SQUARE_SIZE_IN_PADDED_CHARS; ++squareRow) {
            for (int boardCol = 0; boardCol < BOARD_SIZE_IN_SQUARES + 2; ++boardCol) {
                if (boardCol == 0 || boardCol == BOARD_SIZE_IN_SQUARES + 1) {
                    printBoardBorderColumn(out, boardRow, squareRow, rowInd);
                } else {
                    printBoardSquares(out, boardRow, boardCol, squareRow, positions);
                }
                setBlack(out);
            }
            out.print("\n");
        }
    }

    private  void printBoardSquares(PrintStream out, int boardRow, int boardCol, int squareRow, Collection<ChessPosition> positions) {
        int boardRowType = boardRow % 2;
        ChessPosition pos = null;
        if (userTeamColor == ChessGame.TeamColor.WHITE) {
            pos = new ChessPosition(8 - boardRow, boardCol);
        }
        else {
            pos = new ChessPosition(boardRow + 1, 9 - boardCol);
        }
        if (boardRowType != 0) {
            if (boardCol % 2 == 0) {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setLightGray(out);
                }
            } else {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setDarkGray(out);
                }
            }
        } 
        else {
            if (boardCol % 2 == 0) {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setDarkGray(out);
                }
            } else {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setLightGray(out);
                }
            }
        }

        if (squareRow == SQUARE_SIZE_IN_PADDED_CHARS / 2) {
            int prefixLength = SQUARE_SIZE_IN_PADDED_CHARS / 2;
            int suffixLength = SQUARE_SIZE_IN_PADDED_CHARS / 2;
            out.print(THREESPACES.repeat(prefixLength));
            // we have to subtract 1 off the column for the first col that is the number label
            placePiece(out, boardRow, boardCol -1);
            out.print(THREESPACES.repeat(suffixLength));
        } else {
            out.print(THREESPACES.repeat(SQUARE_SIZE_IN_PADDED_CHARS));

        }
    }

    private  void printBoardBorderColumn(PrintStream out, int boardRow, int squareRow, List<String> rowInd) {
        setDarkGreen(out);
        if (squareRow == SQUARE_SIZE_IN_PADDED_CHARS / 2) {
            if (userTeamColor == ChessGame.TeamColor.WHITE) {
                out.print(rowInd.get(boardRow));
            }
            else {
                out.print(rowInd.get(BOARD_SIZE_IN_SQUARES - 1 - boardRow));}
        }
        else {
            out.print(THREESPACES);}
    }

    private void placePiece(PrintStream out, int boardRow, int boardCol) {
        ChessPiece chessPiece = null;
        if (userTeamColor == ChessGame.TeamColor.BLACK) {
            chessPiece = gameBoard.getPiece(new ChessPosition(boardRow+1, 8 - boardCol));
        }
        else {
            chessPiece = gameBoard.getPiece(new ChessPosition(8 - boardRow, boardCol+1));
        }
        if (chessPiece == null){
            out.print("   ");
        }
        else {
            if (chessPiece.getTeamColor() == ChessGame.TeamColor.WHITE) {
                out.print(SET_TEXT_COLOR_WHITE);
            }
            else {out.print(SET_TEXT_COLOR_BLACK);}
            out.print(" " + chessPiece.toString().toUpperCase().charAt(1) + " ");
        }
    }

    private  void setLightGray(PrintStream out) {
        out.print(SET_BG_COLOR_LIGHT_GREY);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private  void setDarkGray(PrintStream out) {
        out.print(SET_BG_COLOR_DARK_GREY);
        out.print(SET_TEXT_COLOR_WHITE);
    }

    private void setDarkGreen(PrintStream out) {
        out.print(SET_BG_COLOR_DARK_GREEN);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private void setLightGreen(PrintStream out) {
        out.print(SET_BG_COLOR_GREEN);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private void setBlue(PrintStream out) {
        out.print(SET_BG_COLOR_BLUE);
        out.print(SET_TEXT_COLOR_BLUE);
    }

    private  void setBlack(PrintStream out) {
        out.print(SET_BG_COLOR_BLACK);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private  void printWIndent(PrintStream out, String[] msg) {
        for (var line : msg){
            out.print("   " + line + "\n");
        }
    }

}
