package server;

import com.google.gson.Gson;
import dataaccess.*;
import dataaccess.sql.SqlSessionDAO;
import handler.*;
import io.javalin.*;
import io.javalin.http.Context;
import io.javalin.websocket.WsMessageContext;
import org.eclipse.jetty.websocket.api.Session;
import websocket.commands.UserGameCommand;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class Server {
    public SessionDAO sessionDAO;
    private Map<Integer, Set<Session>> sessionMap = new HashMap<>();
    private final Javalin javalin;

    public Server ()
    {
        javalin = Javalin.create(config -> config.staticFiles.add("web"));
        try {
            this.sessionDAO = new SqlSessionDAO();
        }
        catch (DataAccessException e) {
            System.out.println(e.getMessage());
            return;
        }
        final RegisterHandler regHandler = new RegisterHandler(sessionDAO);
        final ClearAppHandler clearAppHandler = new ClearAppHandler(sessionDAO);
        final LoginHandler loginHandler = new LoginHandler(sessionDAO);
        final LogoutHandler logoutHandler = new LogoutHandler(sessionDAO);
        final ListGamesHandler listGamesHandler = new ListGamesHandler(sessionDAO);
        final CreateGameHandler createGameHandler = new CreateGameHandler(sessionDAO);
        final JoinGameHandler joinGameHandler = new JoinGameHandler(sessionDAO);
        final WebSocketHandler webSocketHandler = new WebSocketHandler(sessionDAO, sessionMap);
        // Register your endpoints and exception handlers here.
        javalin.post("/user", regHandler);
        javalin.delete("/db", clearAppHandler);
        javalin.post("/session", loginHandler);
        javalin.delete("/session", logoutHandler);
        javalin.get("/game", listGamesHandler);
        javalin.post("/game", createGameHandler);
        javalin.put("/game", joinGameHandler);
        setupWs(webSocketHandler);
        javalin.exception(Exception.class, this::exceptionHandler);
    }

    private void exceptionHandler(Exception e, Context context) {
        var body = new Gson().toJson(Map.of("message", String.format("Error: %s", e.getMessage())));
        if (e instanceof UnauthorizedException)
        {
            context.status(401);
        }
        else if (e instanceof AlreadyTakenException)
        {
            context.status(403);
        }
        else {
            context.status(500);
        }
        context.json(body);
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }

    private void setupWs(WebSocketHandler wsHandler) {
        javalin.ws("/ws", ws -> {
            ws.onConnect(wsHandler);
            ws.onMessage(wsHandler);
            ws.onClose(wsHandler);
        });
    }
}
