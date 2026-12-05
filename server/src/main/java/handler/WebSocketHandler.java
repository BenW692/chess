package handler;

import com.google.gson.Gson;
import dataaccess.SessionDAO;
import dataaccess.UnauthorizedException;
import io.javalin.websocket.*;
import model.GameData;
import org.eclipse.jetty.websocket.api.Session;
import org.jetbrains.annotations.NotNull;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {
    private SessionDAO sessionDAO;
    private Map<Integer, Set<Session>> sessionMap;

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
            String username = sessionDAO.getUserWAuth(command.getAuthToken()).username();
            saveSession(gameId, session);

            switch (command.getCommandType()) {
                case CONNECT -> connect(session, username, command);
                case MAKE_MOVE -> makeMove(session, username, (MakeMoveCommand) command);
                case LEAVE -> leaveGame(session, username, command);
                case RESIGN -> resign(session, username, command);
            }
        }
        catch (UnauthorizedException e) {
            sendMessage(session, gameId, new ServerMessage(ServerMessage.ServerMessageType.ERROR, "Error: unauthorized"));
        }
        catch (Exception e) {
            e.printStackTrace();
            sendMessage(session, gameId, new ServerMessage(ServerMessage.ServerMessageType.ERROR,"Error: " + e.getMessage()));
        }
    }

    public void sendMessage(Session session, int gameID, ServerMessage msg) throws IOException {
        session.getRemote().sendString(new Gson().toJson(msg));
    }

    private void connect(Session session, String username, UserGameCommand command) {
        // send game board back to connecting client
        int gameID = -1;
        GameData game = null;
        try {
            gameID = command.getGameID();
            game = sessionDAO.getGame(gameID);
            sendMessage(session, gameID, new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, game));
        }
//        catch (IllegalArgumentException e) {
////            sendMessage(session, gameID, new ServerMessage(ServerMessage.ServerMessageType.ERROR, ""));
//        }
//        catch (IOException e) {
//
//        }
//        catch (DataAccessException e) {
//
//        }
        catch (Exception e) {
            // TODO: make better error handling
            System.out.print(e);
            e.printStackTrace();
        }
        // notify all observers and other player in game that someone has joined
        String msg = "";
        try {
            if (gameID != -1 && game != null) {
                // TODO: sometimes I have already joined a game and then I close the client. If I open a new client with the same database and try to observe a game as the same user, this will print that I joined as the team color I had joined with initially. I need to have a finally whenever the client closes that cleans things up.
                if (game.whiteUsername() != null && game.whiteUsername().equals(username)) {
                    msg = username + " joined the game as the white player.";
                } else if (game.blackUsername() != null && game.blackUsername().equals(username)){
                    msg = username + " joined the game as the black player.";
                } else {
                    msg = username + " joined the game as an observer.";
                }
            }
            notifyAllGamePlayers(session, gameID, msg);
        }
        catch (NullPointerException e) {
            System.out.print(e);
            e.printStackTrace();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void notifyAllGamePlayers(Session session, int gameID, String msg) throws IOException {
        for (Session sess : sessionMap.get(gameID)) {
            if (sess.equals(session) || !sess.isOpen()) {continue;}
            sendMessage(sess, gameID, new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, msg));
        }
    }

    private void resign(Session session, String username, UserGameCommand command) {

    }

    private void leaveGame(Session session, String username, UserGameCommand command) {
        try {
            int gameID = command.getGameID();
            Set<Session> gameSessions = sessionMap.get(gameID);
            gameSessions.remove(session);
            String msg = username + " left the game.";
            notifyAllGamePlayers(session, gameID, msg);
        }
        catch (NullPointerException e) {
            System.out.print(e);
e.printStackTrace();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void makeMove(Session session, String username, MakeMoveCommand command) {
    }

    private String getUsername(String authToken) {
        return "";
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