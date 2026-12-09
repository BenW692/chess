package handler;

import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;
import com.google.gson.Gson;
import dataaccess.DataAccessException;
import dataaccess.SessionDAO;
import dataaccess.UnauthorizedException;
import io.javalin.websocket.*;
import model.GameData;
import model.UserData;
import org.eclipse.jetty.websocket.api.Session;
import org.jetbrains.annotations.NotNull;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {
    private SessionDAO sessionDAO;
    private Map<Integer, Set<Session>> sessionMap;
    private Set<Session> resignedSessions = new HashSet<>();

    public WebSocketHandler(SessionDAO sessionDAO, Map<Integer, Set<Session>> sessionMap)
    {
        this.sessionDAO = sessionDAO;
        this.sessionMap = sessionMap;
    }

    @Override
    public void handleClose(@NotNull WsCloseContext wsCloseContext) throws Exception {
        // remove closed sessions from sessionMap
        for (Set<Session> sessions : sessionMap.values()) {
            sessions.remove(wsCloseContext.session);
        }
    }

    @Override
    public void handleConnect(@NotNull WsConnectContext wsConnectContext) throws Exception {
        wsConnectContext.session.setIdleTimeout(Duration.ofMinutes(10));
    }

    @Override
    public void handleMessage(WsMessageContext wsMessageContext) throws Exception {
        int gameId = -1;
        Session session = wsMessageContext.session;

        try {
            UserGameCommand command = new Gson().fromJson(
                    wsMessageContext.message(), UserGameCommand.class);
            gameId = command.getGameID();
            UserData userData = sessionDAO.getUserWAuth(command.getAuthToken());
            if (userData == null) {
                throw new UnauthorizedException("Error: unauthorized");
            }
            String username = userData.username();
            switch (command.getCommandType()) {
                case CONNECT -> connect(session, username, command);
                case MAKE_MOVE -> makeMove(session, username, new Gson().fromJson(wsMessageContext.message(), MakeMoveCommand.class));
                case LEAVE -> leaveGame(session, username, command);
                case RESIGN -> resign(session, username, command);
            }
        }
        catch (UnauthorizedException e) {
            safeSendErrorMsg(session, gameId, "You are not authorized to do that action");
        }
    }

    public void sendMessage(Session session, int gameID, ServerMessage msg) throws IOException {
        session.getRemote().sendString(new Gson().toJson(msg));
    }

    private void connect(Session session, String username, UserGameCommand command) {
        saveSession(command.getGameID(), session);
        // send game board back to connecting client
        int gameID = -1;
        GameData game = null;
        String msg = "";
        try {
            gameID = command.getGameID();
            game = sessionDAO.getGame(gameID);
            sendMessage(session, gameID, new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, game));
        }
        catch (IOException e) {
            msg = "There is an error sending messages from the server.";
            safeSendErrorMsg(session, gameID, msg);
            return;
        }
        catch (DataAccessException e) {
            msg = "The game you are trying to connect to does not exist.";
            safeSendErrorMsg(session, gameID, msg);
            return;
        }
        // notify all observers and other player in game that someone has joined
        String obsMsg = "";
        try {
            if (gameID != -1 && game != null) {
                if (game.whiteUsername() != null && game.whiteUsername().equals(username)) {
                    obsMsg = username + " joined the game as the white player.";
                } else if (game.blackUsername() != null && game.blackUsername().equals(username)){
                    obsMsg = username + " joined the game as the black player.";
                } else {
                    obsMsg = username + " joined the game as an observer.";
                }
            }
            notifyAllGamePlayersButCurrSession(session, gameID, obsMsg);
        }
        catch (IOException e) {
            msg = "There is an error sending messages from the server.";
            safeSendErrorMsg(session, gameID, msg);
        }
    }

    private void notifyAllGamePlayersButCurrSession(Session session, int gameID, String msg) throws IOException {
        for (Session sess : sessionMap.get(gameID)) {
            if (sess.equals(session) || !sess.isOpen()) {continue;}
            sendMessage(sess, gameID, new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, msg));
        }
    }

    private void notifyAllGamePlayers(int gameID, String msg) throws IOException {
        for (Session sess : sessionMap.get(gameID)) {
            if (!sess.isOpen()) {continue;}
            sendMessage(sess, gameID, new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, msg));
        }
    }

    private void resign(Session session, String username, UserGameCommand command) {
        String msg = null;
        int gameID = -1;
        try {
            gameID = command.getGameID();
            GameData gameData = sessionDAO.getGame(gameID);
            if (!username.equals(gameData.whiteUsername()) && !username.equals(gameData.blackUsername())){
                safeSendErrorMsg(session, gameID, "You are not the white or black player in this game, so you cannot resign.");
                return;
            }
            if (checkGameOver(gameID)) {
                safeSendErrorMsg(session, gameID, "The game is already over, so you cannot resign.");
                return;
            }
            msg = username + " admitted defeat.";
            gameID = command.getGameID();
            for (Session sess : sessionMap.get(gameID)) {
                if (!sess.isOpen()) {continue;}
                sendMessage(sess, gameID, new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, msg));
            }
            resignedSessions.add(session);
        }
        catch (IOException e) {
            msg = "There is an issue sending a message from the server. Please ensure server is running.";
            safeSendErrorMsg(session, gameID, msg);
        } catch (DataAccessException e) {
            msg = "The game you tried to resign from could not be found.";
            safeSendErrorMsg(session, gameID, msg);
        }
    }

    private void leaveGame(Session session, String username, UserGameCommand command) {
        int gameID = -1;
        String msg = "";
        try {
            gameID = command.getGameID();
            GameData gameData = sessionDAO.getGame(gameID);
            Set<Session> gameSessions = sessionMap.get(gameID);
            gameSessions.remove(session);
            // remove the player that is leaving from the game in the database
            if (username.equals(gameData.whiteUsername())) {
                sessionDAO.updateGame(new GameData(gameID, null, gameData.blackUsername(), gameData.gameName(), gameData.game()),
                        gameID);
                msg = username + " the white player left the game.";
            }
            else if (username.equals(gameData.blackUsername())){
                sessionDAO.updateGame(new GameData(gameID, gameData.whiteUsername(), null, gameData.gameName(), gameData.game()),
                        gameID);
                msg = username + " the black player left the game.";
            }
            else {
                msg = username + " an observer left the game.";
            }
            notifyAllGamePlayersButCurrSession(session, gameID, msg);
        }
        catch (IOException e) {
            msg = "There is an issue sending a message from the server. Please ensure server is running.";
            safeSendErrorMsg(session, gameID, msg);
        } catch (DataAccessException e) {
            msg = "The game you are trying to leave was not found in the database.";
            safeSendErrorMsg(session, gameID, msg);
        }
    }

    private void makeMove(Session session, String username, MakeMoveCommand command) {
        ChessMove move = null;
        String msg = null;
        int gameID = -1;
        try {
            gameID = command.getGameID();
            GameData gameData = sessionDAO.getGame(gameID);
            if (!username.equals(gameData.whiteUsername()) && !username.equals(gameData.blackUsername())){
                safeSendErrorMsg(session, gameID, "You are not the white or black player in this game, so you cannot make a move.");
            }
            else if (checkGameOver(gameID)) {
                if (resignedSessions.contains(session)) {
                    safeSendErrorMsg(session, gameID, "When struck a deafening blow, sometimes it is best to stay down. " +
                            "You cannot make a move after admitting defeat.");
                }
                else {
                    safeSendErrorMsg(session, gameID, "The blow has been dealt. There is no need to kick them while they are done. " +
                            "You cannot make a move now that the game is over.");
                }
            }
            else if (correctTurnCheck(gameData, username)){
                ChessGame.TeamColor currColor = gameData.game().getTeamTurn();
                ChessGame game = gameData.game();
                if (game.isInCheckmate(currColor)) {
                    safeSendErrorMsg(session, gameID, "You are in checkmate and the game is over, so you cannot make a move.");
                    return;
                }
                move = command.getMove();
                game.makeMove(move);
                sessionDAO.updateGame(new GameData(gameID, gameData.whiteUsername(), gameData.blackUsername(), gameData.gameName(), game), gameID);
                // send updated game and notification to sessions
                msg = username + " did the following move:" + move.toString();
                sendMessage(session, gameID, new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, gameData));
                for (Session sess : sessionMap.get(gameID)) {
                    if (sess.equals(session) || !sess.isOpen()) {
                        continue;
                    }
                    sendMessage(sess, gameID, new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, msg));
                    sendMessage(sess, gameID, new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, gameData));
                }
                // check for checkmate and check for the other player after a move is made and notify if needed
                checkAndCheckmateNotify(gameID, gameData);
            }
            else {
                safeSendErrorMsg(session, gameID, "It is not your turn, so you cannot make a move.");
            }
        }
        catch (InvalidMoveException e) {
            if (move == null) {msg = "There was an issue parsing the desired move. Please check command syntax.";}
//            else {msg = move.toString() + " is not a valid move because " + e + ". Please make a different move.";}
            else {msg = move + " is not a valid move. Please make a different move.";}
            safeSendErrorMsg(session, gameID, msg);
        }
        catch (IOException e) {
            msg = "There is an issue sending a message from the server. Please ensure server is running.";
            safeSendErrorMsg(session, gameID, msg);
        }
        catch (DataAccessException e) {
            msg = "The game you are trying to make a move in could not be found in the database.";
            safeSendErrorMsg(session, gameID, msg);
        }
    }

    private boolean checkGameOver(int gameID) {
        for (var sess : sessionMap.get(gameID)) {
            if (resignedSessions.contains(sess)) {
                return true;
            }
        }
        return false;
    }

    private void checkAndCheckmateNotify(int gameID, GameData gameData) throws IOException {
        // curr color will have switched to the other team when this function is called. So we are checking if the
        // move that just happened put the other team (the games current turn team) in check
        ChessGame.TeamColor currColor = gameData.game().getTeamTurn();
        String username;
        if (currColor == ChessGame.TeamColor.WHITE) {username = gameData.whiteUsername();}
        else {username = gameData.blackUsername();}
        ChessGame game = gameData.game();
        String msg;
        boolean inCheck = game.isInCheck(currColor);
        boolean inCheckmate = game.isInCheckmate(currColor);
        if (inCheckmate) {
            msg = username + " is in checkmate and the game is over.";
        }
        else if (inCheck) {
            msg = username + " is in check.";
        }
        else {return;}
        notifyAllGamePlayers(gameID, msg);
    }

    private boolean correctTurnCheck(GameData gameData, String username) {
        ChessGame.TeamColor currColorTurn = gameData.game().getTeamTurn();
        if (currColorTurn == ChessGame.TeamColor.WHITE) {return username.equals(gameData.whiteUsername());}
        else {return username.equals(gameData.blackUsername());}
    }

    private void safeSendErrorMsg(Session session, int gameID, String msg) {
        try {
            sendMessage(session, gameID, new ErrorMessage(ServerMessage.ServerMessageType.ERROR, null, msg));
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException(e);
        }
    }

    private void saveSession(int gameID, Session session) {
        if (sessionMap.containsKey(gameID))
        {
            sessionMap.get(gameID).add(session);
        }
        else {
            Set<Session> sessionSet = new HashSet<>();
            sessionSet.add(session);
            sessionMap.put(gameID, sessionSet);
        }
    }
}