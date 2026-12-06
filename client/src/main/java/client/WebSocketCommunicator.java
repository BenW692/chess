package client;

import com.google.gson.Gson;
import dataaccess.UnauthorizedException;
import io.javalin.websocket.WsMessageContext;
import jakarta.websocket.*;
import jakarta.websocket.Endpoint;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;

public class WebSocketCommunicator extends Endpoint {
    public Session session;

    public WebSocketCommunicator(String host, long port, Client client) {
        try {
            String urlString = String.format(Locale.getDefault(), "ws://%s:%d%s", host, port, "/ws");
            URI uri = new URI(urlString);
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, uri);

            this.session.addMessageHandler(new MessageHandler.Whole<String>() {
                public void onMessage(String message) {
                    ServerMessage serverMessage = new Gson().fromJson(message, ServerMessage.class);
                    if (serverMessage.getServerMessageType() != ServerMessage.ServerMessageType.ERROR) {
                        client.notify(serverMessage);
                    }
                    else {
                        ErrorMessage errorMessage = new Gson().fromJson(message, ErrorMessage.class);
                        client.notify(errorMessage);
                    }
                }
            });
        } catch (Exception e) {
            //TODO: make this throw an error that the client will catch
            System.out.print(e);
            e.printStackTrace();
        }
    }

    public void sendMessage(UserGameCommand cmd) {
        try {
            if (cmd instanceof MakeMoveCommand) {
                session.getBasicRemote().sendText(new Gson().toJson(cmd, MakeMoveCommand.class));
            }
            else {
                session.getBasicRemote().sendText(new Gson().toJson(cmd, UserGameCommand.class));
            }
        } catch (Exception e) {
            //TODO: make this throw an error that the client will catch
            System.out.print(e);
            e.printStackTrace();
        }
    }

    public void onOpen(Session session, EndpointConfig endpointConfig) {
    }

    public void closeSession() {
        try {
            if (session != null && session.isOpen()) {
                session.close();
            }
        } catch (IOException e) {
            //TODO: make this throw an error that the client will catch
            System.out.print(e);
            e.printStackTrace();
        }
    }

}
