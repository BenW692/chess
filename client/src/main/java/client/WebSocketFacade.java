package client;

import chess.ChessMove;
import websocket.commands.UserGameCommand;

import java.util.ArrayList;
import java.util.Collection;

public class WebSocketFacade {
    WebSocketCommunicator webSocketCommunicator;
    String host;
    long port;

    public WebSocketFacade(String host, long port) {
        this.host = host;
        this.port = port;
    }

    private void initiateWebSocket() {
        webSocketCommunicator = new WebSocketCommunicator(host, port);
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

    public Collection<ChessMove> highlightMoves(int gameID) {
        Collection<ChessMove> validMoves = new ArrayList<>();
        return validMoves;
    }
}
