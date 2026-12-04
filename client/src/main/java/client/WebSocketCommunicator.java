package client;

import com.google.gson.Gson;
import dataaccess.UnauthorizedException;
import io.javalin.websocket.WsMessageContext;
import jakarta.websocket.*;
import jakarta.websocket.Endpoint;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.net.URI;
import java.util.Locale;

public class WebSocketCommunicator extends Endpoint {
    public Session session;

    public WebSocketCommunicator(String host, long port, Client client){
        try {
            String urlString = String.format(Locale.getDefault(), "ws://%s:%d%s", host, port, "/ws");
            URI uri = new URI(urlString);
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, uri);

            this.session.addMessageHandler(new MessageHandler.Whole<String>() {
                public void onMessage(String message) {
                    ServerMessage serverMessage = new Gson().fromJson(message, ServerMessage.class);
                    client.notify(serverMessage);
                }
            });
        }
        catch (Exception e){
            //TODO: make this throw an error that the client will catch
            System.out.print(e);
        }
    }

    public void sendMessage(UserGameCommand cmd){
        try {
            session.getBasicRemote().sendText(new Gson().toJson(cmd, UserGameCommand.class));
        }
        catch (Exception e){
            //TODO: make this throw an error that the client will catch
            System.out.print(e);
        }
    }

    public void onOpen(Session session, EndpointConfig endpointConfig) { }
}
