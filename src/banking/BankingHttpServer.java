package banking;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BankingHttpServer {
    private final int port;
    private final QueueManager queueManager;
    private final File webDir;
    private HttpServer server;

    // ===== SECURE USER CREDENTIALS =====
    // Map of username -> password (plain-text for demo; use hashing in production)
    private static final Map<String, String[]> USERS = new java.util.LinkedHashMap<>();
    static {
        // username -> { password, role, displayName }
        USERS.put("admin",    new String[]{"Admin@123",   "Administrator", "Admin Desk"});
        USERS.put("manager",  new String[]{"Manager@456", "Manager",       "Branch Manager"});
        USERS.put("teller1",  new String[]{"Teller@001",  "Teller",        "Counter 1 Staff"});
        USERS.put("teller2",  new String[]{"Teller@002",  "Teller",        "Counter 2 Staff"});
        USERS.put("guest",    new String[]{"Guest@2024",  "Guest",         "Guest User"});
    }

    // Track failed attempts per IP (simple in-memory)
    private final Map<String, Integer> failedAttempts = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, Long>    lockoutUntil   = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAX_ATTEMPTS   = 5;
    private static final long LOCKOUT_MS    = 5 * 60 * 1000L; // 5 minutes

    public BankingHttpServer(int port, QueueManager queueManager) {
        this.port = port;
        this.queueManager = queueManager;
        // Resolve web directory relative to working directory
        this.webDir = new File(System.getProperty("user.dir"), "web");
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        
        // Serve static web content
        server.createContext("/", new StaticFileHandler());
        
        // API routes
        server.createContext("/api/login", new LoginHandler());
        server.createContext("/api/status", new StatusHandler());
        server.createContext("/api/add", new AddCustomerHandler());
        server.createContext("/api/serve", new ServeCustomerHandler());
        server.createContext("/api/complete", new CompleteServiceHandler());
        server.createContext("/api/remove", new RemoveCustomerHandler());
        server.createContext("/api/search", new SearchHandler());

        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("Banking Queue Simulator Server started on http://localhost:" + port);
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    // --- Helper Methods for Response Handling ---

    private void sendJsonResponse(HttpExchange exchange, int statusCode, String jsonResponse) throws IOException {
        byte[] bytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        // Enable CORS for testing if needed
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void sendOptionsResponse(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        exchange.sendResponseHeaders(204, -1);
    }

    private Map<String, String> parseRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody();
             Scanner scanner = new Scanner(is, StandardCharsets.UTF_8.name())) {
            String body = scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
            return parseJson(body);
        }
    }

    private Map<String, String> parseJson(String json) {
        Map<String, String> map = new HashMap<>();
        if (json == null || json.trim().isEmpty()) return map;
        json = json.trim();
        if (json.startsWith("{") && json.endsWith("}")) {
            json = json.substring(1, json.length() - 1);
        }
        
        // Match "key": "value" or "key": value
        Pattern pattern = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(?:\"([^\"]*)\"|([^,{}]+))");
        Matcher matcher = pattern.matcher(json);
        while (matcher.find()) {
            String key = matcher.group(1);
            String val = matcher.group(2) != null ? matcher.group(2) : matcher.group(3).trim();
            map.put(key, val);
        }
        return map;
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private String customerToJson(Customer c) {
        if (c == null) return "null";
        return String.format(
            "{\"token\":\"%s\",\"name\":\"%s\",\"type\":\"%s\",\"serviceType\":\"%s\",\"priority\":%d,\"arrivalTime\":%d}",
            escapeJson(c.getToken()),
            escapeJson(c.getName()),
            c.getType().name(),
            c.getServiceType().name(),
            c.getPriority(),
            c.getArrivalTime()
        );
    }

    private String tellerToJson(Teller t) {
        return String.format(
            "{\"id\":%d,\"name\":\"%s\",\"specialty\":\"%s\",\"currentCustomer\":%s,\"servedCount\":%d}",
            t.getId(),
            escapeJson(t.getName()),
            t.getSpecialty().name(),
            customerToJson(t.getCurrentCustomer()),
            t.getServedCount()
        );
    }

    private String customersListToJson(List<Customer> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            sb.append(customerToJson(list.get(i)));
            if (i < list.size() - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }

    private String tellersListToJson(List<Teller> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            sb.append(tellerToJson(list.get(i)));
            if (i < list.size() - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }

    // --- Request Handlers ---

    private class StaticFileHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }
            
            // Protect against path traversal attacks
            path = path.replace("..", "");
            File targetFile = new File(webDir, path.substring(1));
            
            if (!targetFile.exists() || targetFile.isDirectory()) {
                // If not found in webDir, check fallback or return 404
                String notFound = "<h1>404 Not Found</h1><p>File not found: " + path + "</p>";
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                exchange.sendResponseHeaders(404, notFound.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(notFound.getBytes(StandardCharsets.UTF_8));
                }
                return;
            }

            // Determine content type
            String contentType = "text/plain; charset=utf-8";
            if (path.endsWith(".html")) {
                contentType = "text/html; charset=utf-8";
            } else if (path.endsWith(".css")) {
                contentType = "text/css; charset=utf-8";
            } else if (path.endsWith(".js")) {
                contentType = "application/javascript; charset=utf-8";
            } else if (path.endsWith(".png")) {
                contentType = "image/png";
            } else if (path.endsWith(".jpg") || path.endsWith(".jpeg")) {
                contentType = "image/jpeg";
            } else if (path.endsWith(".svg")) {
                contentType = "image/svg+xml";
            }

            byte[] fileBytes = Files.readAllBytes(targetFile.toPath());
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, fileBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(fileBytes);
            }
        }
    }

    private class LoginHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            // --- Get client IP for lockout tracking ---
            String clientIp = exchange.getRemoteAddress().getAddress().getHostAddress();

            // --- Check if currently locked out ---
            Long lockedUntil = lockoutUntil.get(clientIp);
            if (lockedUntil != null && System.currentTimeMillis() < lockedUntil) {
                long remainSec = (lockedUntil - System.currentTimeMillis()) / 1000;
                sendJsonResponse(exchange, 429,
                    "{\"success\":false,\"message\":\"Account locked. Try again in " + remainSec + " seconds.\",\"locked\":true}");
                return;
            }

            Map<String, String> body = parseRequestBody(exchange);
            String username = body.get("username");
            String password = body.get("password");

            if (username == null || username.trim().isEmpty() || password == null || password.trim().isEmpty()) {
                sendJsonResponse(exchange, 400,
                    "{\"success\":false,\"message\":\"Username and password are required.\",\"locked\":false}");
                return;
            }

            String[] creds = USERS.get(username.trim().toLowerCase());

            if (creds != null && creds[0].equals(password.trim())) {
                // SUCCESS — reset failed attempts
                failedAttempts.remove(clientIp);
                lockoutUntil.remove(clientIp);
                String role        = escapeJson(creds[1]);
                String displayName = escapeJson(creds[2]);
                String token = "apex-" + username + "-" + System.currentTimeMillis();
                sendJsonResponse(exchange, 200,
                    "{\"success\":true,\"token\":\"" + token + "\",\"username\":\"" + escapeJson(username) + "\",\"role\":\"" + role + "\",\"displayName\":\"" + displayName + "\"}");
            } else {
                // FAILURE — increment counter
                int attempts = failedAttempts.merge(clientIp, 1, Integer::sum);
                int remaining = MAX_ATTEMPTS - attempts;
                if (remaining <= 0) {
                    lockoutUntil.put(clientIp, System.currentTimeMillis() + LOCKOUT_MS);
                    failedAttempts.remove(clientIp);
                    sendJsonResponse(exchange, 429,
                        "{\"success\":false,\"message\":\"Too many failed attempts. Locked for 5 minutes.\",\"locked\":true}");
                } else {
                    sendJsonResponse(exchange, 401,
                        "{\"success\":false,\"message\":\"Invalid username or password. " + remaining + " attempt(s) left.\",\"locked\":false}");
                }
            }
        }
    }

    private class StatusHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            String json;
            synchronized (queueManager) {
                json = String.format(
                    "{\"totalWaiting\":%d,\"vipWaiting\":%d,\"normalWaiting\":%d,\"tellers\":%s,\"history\":%s,\"vipList\":%s,\"normalList\":%s}",
                    queueManager.getWaitingCount(),
                    queueManager.getVipCount(),
                    queueManager.getNormalCount(),
                    tellersListToJson(queueManager.getTellers()),
                    customersListToJson(queueManager.getServedHistory()),
                    customersListToJson(queueManager.getSortedVipList()),
                    customersListToJson(queueManager.getNormalList())
                );
            }
            sendJsonResponse(exchange, 200, json);
        }
    }

    private class AddCustomerHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            Map<String, String> body = parseRequestBody(exchange);
            String name = body.get("name");
            String typeStr = body.get("type");
            String serviceTypeStr = body.get("serviceType");
            String priorityStr = body.get("priority");

            if (name == null || name.trim().isEmpty() || typeStr == null || serviceTypeStr == null) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Missing required fields\"}");
                return;
            }

            try {
                CustomerType type = CustomerType.valueOf(typeStr.toUpperCase());
                ServiceType serviceType = ServiceType.valueOf(serviceTypeStr.toUpperCase());
                int priority = 0;
                if (type == CustomerType.VIP) {
                    priority = priorityStr != null ? Integer.parseInt(priorityStr) : 1;
                    if (priority < 1 || priority > 3) priority = 1;
                }

                Customer customer = queueManager.addCustomer(name, type, serviceType, priority);
                sendJsonResponse(exchange, 200, String.format("{\"success\":true,\"customer\":%s}", customerToJson(customer)));
            } catch (IllegalArgumentException e) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Invalid values provided\"}");
            }
        }
    }

    private class ServeCustomerHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            Map<String, String> body = parseRequestBody(exchange);
            String tellerIdStr = body.get("tellerId");

            if (tellerIdStr == null) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Missing tellerId\"}");
                return;
            }

            try {
                int tellerId = Integer.parseInt(tellerIdStr);
                Customer customer = queueManager.serveCustomerAtTeller(tellerId);
                String customerJson = (customer == null) ? "null" : customerToJson(customer);
                sendJsonResponse(exchange, 200, String.format("{\"success\":true,\"customer\":%s}", customerJson));
            } catch (QueueEmptyException e) {
                sendJsonResponse(exchange, 200, "{\"success\":true,\"customer\":null,\"message\":\"Queue is empty, no customers to serve.\"}");
            } catch (NumberFormatException e) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Invalid tellerId\"}");
            }
        }
    }

    private class CompleteServiceHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            Map<String, String> body = parseRequestBody(exchange);
            String tellerIdStr = body.get("tellerId");

            if (tellerIdStr == null) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Missing tellerId\"}");
                return;
            }

            try {
                int tellerId = Integer.parseInt(tellerIdStr);
                boolean success = queueManager.completeTellerService(tellerId);
                sendJsonResponse(exchange, 200, String.format("{\"success\":%b}", success));
            } catch (NumberFormatException e) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Invalid tellerId\"}");
            }
        }
    }

    private class RemoveCustomerHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            Map<String, String> body = parseRequestBody(exchange);
            String token = body.get("token");

            if (token == null || token.trim().isEmpty()) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Missing customer token\"}");
                return;
            }

            try {
                queueManager.removeCustomer(token);
                sendJsonResponse(exchange, 200, "{\"success\":true}");
            } catch (CustomerNotFoundException e) {
                sendJsonResponse(exchange, 404, "{\"success\":false,\"message\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }

    private class SearchHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendOptionsResponse(exchange);
                return;
            }
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
                return;
            }

            // Simple query parameter parsing
            String query = exchange.getRequestURI().getQuery();
            String token = null;
            if (query != null) {
                String[] params = query.split("&");
                for (String param : params) {
                    String[] pair = param.split("=");
                    if (pair.length == 2 && "token".equalsIgnoreCase(pair[0])) {
                        token = pair[1];
                        break;
                    }
                }
            }

            if (token == null || token.trim().isEmpty()) {
                sendJsonResponse(exchange, 400, "{\"success\":false,\"message\":\"Missing token query parameter\"}");
                return;
            }

            try {
                QueueManager.SearchResult result = queueManager.getCustomerStatus(token);
                String json = String.format(
                    "{\"found\":true,\"status\":\"%s\",\"position\":%d,\"estimatedWaitTime\":%d,\"customer\":%s}",
                    escapeJson(result.status),
                    result.position,
                    result.estimatedWaitTimeMin,
                    customerToJson(result.customer)
                );
                sendJsonResponse(exchange, 200, json);
            } catch (CustomerNotFoundException e) {
                sendJsonResponse(exchange, 200, "{\"found\":false,\"message\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        }
    }
}
