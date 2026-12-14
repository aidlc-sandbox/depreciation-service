package com.northwindlending.depreciationservice.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A stand-in for the Fiscal Calendar, built from the integration specification of the Catalog entry (INT-017): its
 * operation "Get a fiscal year with its periods" with the payload of its example, and its {@code 404}. Fiscal years
 * 2024 (periods 3 closed, 4 in closing, the rest open) and 2025 to 2027 (all open) have twelve months; 2026 and 2027
 * also have period 13, whose start date the calendar sets to its end date. Legal entity LE03 has closed its periods 1
 * to 4 of 2024, so its earliest open period starts on 2024-05-01; so has LE12. The operation "Find the period containing a date, or
 * periods by status" answers the {@code status} queries over the four years.
 */
public final class FiscalCalendarStub {

    private static final Pattern PATH = Pattern.compile("/v1/legal-entities/(LE\\d\\d)/fiscal-years/(\\d{4})");
    private static final Map<Integer, Map<Integer, String>> STATUSES = Map.of(2024, Map.of(3, "CLOSED", 4, "CLOSING"));
    private static final List<Integer> WITH_PERIOD_13 = List.of(2026, 2027);
    private static final List<Integer> YEARS = List.of(2024, 2025, 2026, 2027);
    // LE01 to LE12 are the legal entities of the specification; LE13 to LE40 are those the tests of the profiles use,
    // one for each scenario, since the tests share one database.
    private static final List<String> LEGAL_ENTITIES = java.util.stream.IntStream.rangeClosed(1, 40)
            .mapToObj(number -> String.format("LE%02d", number))
            .toList();
    // Fiscal years the calendar generates while a test runs, as "LE22/2029": a notice for a date in a year the calendar
    // has not generated is held until the test makes the calendar generate it (DEP-BR-037).
    private static final java.util.Set<String> GENERATED_LATER = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final List<String> CLOSED_THROUGH_APRIL_2024 = List.of("LE03", "LE12");
    private static final Pattern PERIODS_BY_STATUS = Pattern.compile("/v1/legal-entities/(LE\\d\\d)/fiscal-periods");

    private final HttpServer server;

    private FiscalCalendarStub(HttpServer server) {
        this.server = server;
    }

    /** Starts the stub on a free local port. */
    public static FiscalCalendarStub start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", FiscalCalendarStub::answer);
        server.start();
        return new FiscalCalendarStub(server);
    }

    /** From now on the calendar has generated the fiscal year of the legal entity, open in every period. */
    public static void generate(String legalEntityId, int year) {
        GENERATED_LATER.add(legalEntityId + "/" + year);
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
        Matcher byStatus = PERIODS_BY_STATUS.matcher(exchange.getRequestURI().getPath());
        if (byStatus.matches()) {
            answerByStatus(exchange, byStatus.group(1));
            return;
        }
        Matcher path = PATH.matcher(exchange.getRequestURI().getPath());
        if (!path.matches()
                || !LEGAL_ENTITIES.contains(path.group(1))
                || !(YEARS.contains(Integer.valueOf(path.group(2)))
                        || GENERATED_LATER.contains(path.group(1) + "/" + path.group(2)))) {
            send(exchange, 404, "application/problem+json", "{\"status\":404,\"title\":\"Fiscal year not found\"}");
            return;
        }
        send(exchange, 200, "application/json", fiscalYear(path.group(1), Integer.parseInt(path.group(2))));
    }

    private static void answerByStatus(HttpExchange exchange, String legalEntityId) throws IOException {
        String query = exchange.getRequestURI().getRawQuery();
        List<String> wanted = new ArrayList<>();
        for (String parameter : query == null ? new String[0] : query.split("&")) {
            if (parameter.startsWith("status=")) {
                wanted.add(parameter.substring("status=".length()));
            }
        }
        if (!LEGAL_ENTITIES.contains(legalEntityId)) {
            send(exchange, 404, "application/problem+json", "{\"status\":404,\"title\":\"Legal entity not found\"}");
            return;
        }
        if (wanted.isEmpty()) {
            send(exchange, 400, "application/problem+json", "{\"status\":400,\"title\":\"Invalid query\"}");
            return;
        }
        List<String> items = new ArrayList<>();
        for (int year : YEARS) {
            for (int month = 1; month <= 12; month++) {
                String status = status(legalEntityId, year, month);
                if (wanted.contains(status)) {
                    LocalDate first = LocalDate.of(year, month, 1);
                    items.add(item(
                            legalEntityId, year, month, first, first.withDayOfMonth(first.lengthOfMonth()), status));
                }
            }
            if (WITH_PERIOD_13.contains(year) && wanted.contains("OPEN")) {
                LocalDate last = LocalDate.of(year, 12, 31);
                items.add(item(legalEntityId, year, 13, last, last, "OPEN"));
            }
        }
        send(exchange, 200, "application/json", "{\"items\":[" + String.join(",", items) + "]}");
    }

    private static String item(
            String legalEntityId, int year, int number, LocalDate start, LocalDate end, String status) {
        return "{\"legalEntityId\":\"" + legalEntityId + "\",\"fiscalYear\":" + year + ",\"periodNumber\":" + number
                + ",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\",\"status\":\"" + status + "\"}";
    }

    private static String status(String legalEntityId, int year, int month) {
        if (CLOSED_THROUGH_APRIL_2024.contains(legalEntityId) && year == 2024 && month <= 4) {
            return "CLOSED";
        }
        return STATUSES.getOrDefault(year, Map.of()).getOrDefault(month, "OPEN");
    }

    private static String fiscalYear(String legalEntityId, int year) {
        List<String> periods = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            LocalDate first = LocalDate.of(year, month, 1);
            periods.add(period(
                    month, first, first.withDayOfMonth(first.lengthOfMonth()), status(legalEntityId, year, month)));
        }
        if (WITH_PERIOD_13.contains(year)) {
            LocalDate last = LocalDate.of(year, 12, 31);
            periods.add(period(13, last, last, "OPEN"));
        }
        return "{\"legalEntityId\":\"" + legalEntityId + "\",\"fiscalYear\":" + year + ",\"startDate\":\"" + year
                + "-01-01\",\"endDate\":\"" + year + "-12-31\",\"hasPeriod13\":" + WITH_PERIOD_13.contains(year)
                + ",\"periods\":[" + String.join(",", periods) + "],\"statusAsOf\":\"" + year
                + "-04-02T07:30:00Z\"}";
    }

    private static String period(int number, LocalDate start, LocalDate end, String status) {
        return "{\"periodNumber\":" + number + ",\"startDate\":\"" + start + "\",\"endDate\":\"" + end
                + "\",\"status\":\"" + status + "\"}";
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
