package com.flowpilot.service;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowpilot.model.TaskType;
import com.flowpilot.model.WorkflowTask;

@Component
public class HttpRequestTaskExecutor implements TaskExecutor {

    private static final int MAX_RESPONSE_BYTES = 64 * 1024;

    private static final Set<String> ALLOWED_METHODS =
            Set.of("GET", "POST", "PUT", "PATCH", "DELETE");

    private static final Set<String> BLOCKED_HEADERS =
            Set.of(
                    "host",
                    "content-length",
                    "connection",
                    "transfer-encoding",
                    "proxy-authorization",
                    "proxy-connection",
                    "te",
                    "trailer",
                    "upgrade"
            );

    private final ObjectMapper objectMapper;

    private final HttpClient httpClient;

    public HttpRequestTaskExecutor(ObjectMapper objectMapper) {

        this.objectMapper = objectMapper;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public boolean supports(TaskType type) {
        return type == TaskType.HTTP_REQUEST;
    }

    @Override
    public String execute(WorkflowTask task) throws Exception {

        if (task.getConfig() == null || task.getConfig().isBlank()) {
            throw new IllegalArgumentException(
                    "HTTP task configuration is missing."
            );
        }

        JsonNode config = objectMapper.readTree(task.getConfig());

        String url = requiredText(config, "url");

        String method = config.hasNonNull("method")
                ? config.get("method").asText().toUpperCase(Locale.ROOT)
                : "GET";

        if (!ALLOWED_METHODS.contains(method)) {
            throw new IllegalArgumentException(
                    "Unsupported HTTP method."
            );
        }

        URI uri = validateUrl(url);

        int timeoutMs = config.hasNonNull("timeoutMs")
                ? config.get("timeoutMs").asInt()
                : 5000;

        if (timeoutMs < 100 || timeoutMs > 10000) {
            throw new IllegalArgumentException(
                    "HTTP timeout must be between 100 and 10000 ms."
            );
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Accept", "application/json");

        JsonNode headers = config.get("headers");

        if (headers != null && headers.isObject()) {

            var fields = headers.fields();

            while (fields.hasNext()) {

                Map.Entry<String, JsonNode> entry = fields.next();

                String headerName = entry.getKey();
                String headerValue = entry.getValue().asText();

                if (BLOCKED_HEADERS.contains(
                        headerName.toLowerCase(Locale.ROOT))) {

                    throw new IllegalArgumentException(
                            "Restricted HTTP header: " + headerName
                    );
                }

                if (headerName.equalsIgnoreCase("Authorization")) {
                    // Authorization is supported, but never log it.
                }

                builder.header(headerName, headerValue);
            }
        }

        String body = config.hasNonNull("body")
                ? config.get("body").asText()
                : "";

        if (body.length() > 32 * 1024) {
            throw new IllegalArgumentException(
                    "HTTP request body exceeds 32 KB."
            );
        }

        HttpRequest.BodyPublisher publisher =
                body.isEmpty() || method.equals("GET") || method.equals("DELETE")
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body);

        builder.method(method, publisher);

        HttpResponse<InputStream> response = httpClient.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofInputStream()
        );

        try (InputStream input = response.body()) {

            byte[] responseBytes =
                    input.readNBytes(MAX_RESPONSE_BYTES + 1);

            if (responseBytes.length > MAX_RESPONSE_BYTES) {
                throw new IllegalStateException(
                        "HTTP response exceeds 64 KB."
                );
            }

            String responseBody =
                    new String(responseBytes, java.nio.charset.StandardCharsets.UTF_8);

            int status = response.statusCode();

            if (status >= 300 && status < 400) {
                throw new IllegalStateException(
                        "HTTP redirects are not permitted."
                );
            }

            if (status < 200 || status >= 300) {
                throw new IllegalStateException(
                        "HTTP request failed with status " + status
                );
            }

            return objectMapper.writeValueAsString(
                    Map.of(
                            "status", status,
                            "successful", true,
                            "body", responseBody
                    )
            );
        }
    }

    private String requiredText(JsonNode node, String field) {

        JsonNode value = node.get(field);

        if (value == null || !value.isTextual()
                || value.asText().isBlank()) {

            throw new IllegalArgumentException(
                    "Missing required HTTP configuration: " + field
            );
        }

        return value.asText();
    }

    private URI validateUrl(String value) throws Exception {

        URI uri = URI.create(value).normalize();

        String scheme = uri.getScheme();

        if (scheme == null ||
                !(scheme.equalsIgnoreCase("http")
                        || scheme.equalsIgnoreCase("https"))) {

            throw new IllegalArgumentException(
                    "Only HTTP and HTTPS URLs are permitted."
            );
        }

        if (uri.getUserInfo() != null ||
                uri.getHost() == null ||
                uri.getFragment() != null) {

            throw new IllegalArgumentException(
                    "Invalid HTTP destination."
            );
        }

        int port = uri.getPort();

        if (port != -1 &&
                port != 80 &&
                port != 443) {

            throw new IllegalArgumentException(
                    "Only standard HTTP and HTTPS ports are permitted."
            );
        }

        String host = uri.getHost();

        String lowerHost = host.toLowerCase(Locale.ROOT);

        if (lowerHost.equals("localhost")
                || lowerHost.endsWith(".localhost")
                || lowerHost.endsWith(".local")
                || lowerHost.endsWith(".internal")
                || lowerHost.equals("metadata.google.internal")) {

            throw new IllegalArgumentException(
                    "Internal destinations are blocked."
            );
        }

        InetAddress[] addresses = InetAddress.getAllByName(host);

        if (addresses.length == 0) {
            throw new IllegalArgumentException(
                    "Destination could not be resolved."
            );
        }

        for (InetAddress address : addresses) {

            if (isPrivateOrReserved(address)) {
                throw new IllegalArgumentException(
                        "Private or reserved destination IPs are blocked."
                );
            }
        }

        return uri;
    }

    private boolean isPrivateOrReserved(InetAddress address) {

        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {

            return true;
        }

        byte[] bytes = address.getAddress();

        if (bytes.length == 4) {

            int a = bytes[0] & 0xFF;
            int b = bytes[1] & 0xFF;

            return a == 0
                    || a == 10
                    || a == 127
                    || a >= 224
                    || (a == 100 && b >= 64 && b <= 127)
                    || (a == 169 && b == 254)
                    || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168)
                    || (a == 192 && b == 0)
                    || (a == 198 && (b == 18 || b == 19));
        }

        if (bytes.length == 16) {

            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;

            return (first & 0xFE) == 0xFC
                    || (first == 0xFE && (second & 0xC0) == 0x80)
                    || (first == 0x20 && second == 0x01
                        && (bytes[2] & 0xFF) == 0x0D
                        && (bytes[3] & 0xFF) == 0xB8);
        }

        return true;
    }
}