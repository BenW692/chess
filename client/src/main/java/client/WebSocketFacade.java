package client;

import chess.ChessMove;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;

import java.util.ArrayList;
import java.util.Collection;

public class WebSocketFacade {
    WebSocketCommunicator webSocketCommunicator;
    String host;
    long port;
    Client client;

    public WebSocketFacade(String host, long port, Client client) {
        this.host = host;
        this.port = port;
        this.client = client;
    }

    private void initiateWebSocket() {
        webSocketCommunicator = new WebSocketCommunicator(host, port, client);
    }

    private void sendConnectCmd(String currUserAuthToken, int gameID) {
        initiateWebSocket();
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.CONNECT, currUserAuthToken, gameID);
        webSocketCommunicator.sendMessage(cmd);
    }

    public void joinGame(String currUserAuthToken, int gameID) {
        sendConnectCmd(currUserAuthToken, gameID);
    }

    public void observeGame(String currUserAuthToken, int gameID) {
        sendConnectCmd(currUserAuthToken, gameID);
    }

    public void leaveGame(String currUserAuthToken, int gameID) {
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.LEAVE, currUserAuthToken, gameID);
        webSocketCommunicator.sendMessage(cmd);
    }

    public void resignGame(String currUserAuthToken, int gameID) {
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.RESIGN, currUserAuthToken, gameID);
        webSocketCommunicator.sendMessage(cmd);
    }

    public void makeMove(String currUserAuthToken, int gameID, ChessMove move) {
        MakeMoveCommand cmd = new MakeMoveCommand(currUserAuthToken, gameID, move);
        webSocketCommunicator.sendMessage(cmd);
    }

    public Collection<ChessMove> highlightMoves(int gameID) {
        Collection<ChessMove> validMoves = new ArrayList<>();
        return validMoves;
    }
}
