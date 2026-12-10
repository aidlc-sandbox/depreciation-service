package com.northwindlending.depreciationservice.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A stand-in for Ledger Postings, built from its integration specification (INT-017): the operation "Validate an
 * account code" (3.2) with the shape of its payload example, answered {@code 200} also when the code is not valid. An
 * account is valid and postable, except {@code 999999} (unknown), {@code 129000} (not postable) and {@code 129001}
 * (valid, but not postable). Legal entities LE01 to LE12 exist; any other answers the {@code 404} problem of 3.3. The
 * stub keeps the requests it received, so that a test can see on which day each account was asked about.
 */
public final class LedgerPostingsStub {

    /** What the service asked: the legal entity, the account, the posting date and the correlation identifier. */
    public record Request(String legalEntityId, String accountCode, String postingDate, String correlationId) {}

    private static final Pattern FIELD = Pattern.compile("\"%s\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern LEGAL_ENTITY = Pattern.compile("^LE(0[1-9]|1[0-2])$");
    private static final List<Request> REQUESTS = new CopyOnWriteArrayList<>();

    private final HttpServer server;

    private LedgerPostingsStub(HttpServer server) {
        this.server = server;
    }

    /** Starts the stub on a free local port. */
    public static LedgerPostingsStub start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", LedgerPostingsStub::answer);
        server.start();
        return new LedgerPostingsStub(server);
    }

    /** The requests received so far, oldest first. */
    public static List<Request> requests() {
        return List.copyOf(REQUESTS);
    }

    /** The requests received about the account of the legal entity. */
    public static List<Request> requestsAbout(String legalEntityId, String accountCode) {
        return REQUESTS.stream()
                .filter(request -> request.legalEntityId().equals(legalEntityId)
                        && request.accountCode().equals(accountCode))
                .toList();
    }

    /** The base URL of the stub. */
    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** Stops the stub. */
    public void stop() {
        server.stop(0);
    }

    private static void answer(HttpExchange exchange) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())
                || !"/v1/account-validations".equals(exchange.getRequestURI().getPath())) {
            send(exchange, 404, "application/problem+json", "{\"status\":404,\"title\":\"Not found\"}");
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String legalEntityId = field(body, "legalEntityId");
        String account = field(body, "accountCode");
        REQUESTS.add(new Request(
                legalEntityId,
                account,
                field(body, "postingDate"),
                exchange.getRequestHeaders().getFirst("X-Correlation-Id")));
        if (!LEGAL_ENTITY.matcher(legalEntityId).matches()) {
            send(
                    exchange,
                    404,
                    "application/problem+json",
                    "{\"type\":\"https://api.internal/problems/ledger-postings/legal-entity-not-found\","
                            + "\"title\":\"Legal entity not found\",\"status\":404}");
            return;
        }
        send(exchange, 200, "application/json", validation(legalEntityId, account));
    }

    private static String validation(String legalEntityId, String account) {
        boolean valid = !List.of("999999", "129000").contains(account);
        boolean postable = valid && !"129001".equals(account);
        String reasons = switch (account) {
            case "999999" -> "\"ACCOUNT_UNKNOWN\"";
            case "129000", "129001" -> "\"ACCOUNT_NOT_POSTABLE\"";
            default -> "";
        };
        return "{\"legalEntityId\":\"" + legalEntityId + "\",\"accountCode\":\"" + account + "\",\"valid\":"
                + valid + ",\"accountName\":\"Account " + account + "\",\"postable\":" + postable
                + ",\"costCentreRequired\":false,\"reasons\":[" + reasons + "]}";
    }

    private static String field(String json, String name) {
        Matcher matcher = Pattern.compile(FIELD.pattern().formatted(name)).matcher(json);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
