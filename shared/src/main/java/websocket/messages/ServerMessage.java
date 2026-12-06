package websocket.messages;

import model.GameData;

import java.util.Objects;

/**
 * Represents a Message the server can send through a WebSocket
 * <p>
 * Note: You can add to this class, but you should not alter the existing
 * methods.
 */
public class ServerMessage {
    ServerMessageType serverMessageType;
    GameData game = null;
    String message = null;

    public enum ServerMessageType {
        LOAD_GAME,
        ERROR,
        NOTIFICATION
    }

    // error and notification constructor
    public ServerMessage(ServerMessageType type, String msg) {
        this.serverMessageType = type;
        this.message = msg;
    }

    // load game constructor
    public ServerMessage(ServerMessageType type, GameData game) {
        if (type != ServerMessageType.LOAD_GAME) {throw new IllegalArgumentException();}
        this.serverMessageType = type;
        this.game = game;
    }

    public ServerMessageType getServerMessageType() {
        return this.serverMessageType;
    }
    public GameData getGame() {return game;}
    public String getMessage() {return message;}
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServerMessage that)) {
            return false;
        }
        return getServerMessageType() == that.getServerMessageType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getServerMessageType());
    }
}
