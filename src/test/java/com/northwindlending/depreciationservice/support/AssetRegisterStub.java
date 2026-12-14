package com.northwindlending.depreciationservice.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A stand-in for the Asset Register, built from its integration specification (INT-017): the operation "List asset
 * categories" (3.3) with the shape of its payload example. The list holds the nine categories of the parameters of
 * legal entity LE01 in DEP-7.2, since the example of the specification lists six of them only.
 */
public final class AssetRegisterStub {

    private static final String CATEGORIES = "{\"items\":["
            + "{\"categoryCode\":\"LAND\",\"name\":\"Land\"},"
            + "{\"categoryCode\":\"BLDG\",\"name\":\"Buildings\"},"
            + "{\"categoryCode\":\"MACH\",\"name\":\"Machinery and equipment\"},"
            + "{\"categoryCode\":\"VEHI\",\"name\":\"Vehicles\"},"
            + "{\"categoryCode\":\"ITHW\",\"name\":\"IT hardware\"},"
            + "{\"categoryCode\":\"FURN\",\"name\":\"Furniture and fittings\"},"
            + "{\"categoryCode\":\"OFFC\",\"name\":\"Office equipment\"},"
            + "{\"categoryCode\":\"TOOL\",\"name\":\"Tools and workshop equipment\"},"
            + "{\"categoryCode\":\"SOFT\",\"name\":\"Purchased software\"}]}";

    private static final List<String> CHANGING_REQUESTS = new CopyOnWriteArrayList<>();

    private final HttpServer server;

    private AssetRegisterStub(HttpServer server) {
        this.server = server;
    }

    /** Starts the stub on a free local port. */
    public static AssetRegisterStub start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", AssetRegisterStub::answer);
        server.start();
        return new AssetRegisterStub(server);
    }

    /** The base URL of the stub. */
    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** Stops the stub. */
    public void stop() {
        server.stop(0);
    }

    /** The requests that would change data of the register (anything but a read), since the stub started (DEP-BR-113). */
    public static List<String> changingRequests() {
        return List.copyOf(CHANGING_REQUESTS);
    }

    private static void answer(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            CHANGING_REQUESTS.add(method + " " + exchange.getRequestURI().getPath());
        }
        if ("/v1/asset-categories".equals(exchange.getRequestURI().getPath())) {
            send(exchange, 200, "application/json", CATEGORIES);
        } else {
            send(exchange, 404, "application/problem+json", "{\"status\":404,\"title\":\"Not found\"}");
        }
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
