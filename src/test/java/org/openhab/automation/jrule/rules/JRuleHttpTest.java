/**
 * Copyright (c) 2010-2023 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.automation.jrule.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingConsumer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.automation.jrule.internal.handler.JRuleActionHandler;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;

/**
 * The {@link JRuleHttpTest} for testing the available http methods
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleHttpTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final int MAX_BODY_SIZE = 2 * 1024 * 1024;
    private static final char[] KEYSTORE_PASSWORD = "changeit".toCharArray();

    private final JRule jRule = new JRule();
    private final LinkedBlockingQueue<ReceivedRequest> requests = new LinkedBlockingQueue<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private HttpServer server;
    private String url;

    private record ReceivedRequest(String method, Headers headers, String body) {
    }

    @FunctionalInterface
    private interface HttpCall {
        String send(JRule jRule, String url);
    }

    @BeforeEach
    void startServer() throws Exception {
        // Creates a new HTTP client, so that no test sees the cookies of another one
        JRuleActionHandler.get().setTrustManager(createTrustManager(null));

        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(executor);
        server.start();
        url = "http://localhost:" + server.getAddress().getPort();
        respond("/service", 200, "foo".getBytes(StandardCharsets.UTF_8), Map.of());
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        executor.shutdownNow();
    }

    static Stream<Arguments> sendHttpRequest() {
        Map<String, String> headers = Map.of("X-Test", "bar");
        byte[] bytes = "binary-content".getBytes(StandardCharsets.UTF_8);
        return Stream
                .of(httpCase("GET", (r, url) -> r.sendHttpGetRequest(url, TIMEOUT), "GET", null, "", null),
                        httpCase("GET with headers", (r, url) -> r.sendHttpGetRequest(url, headers, TIMEOUT), "GET",
                                null, "", "bar"),
                        httpCase("PUT", (r, url) -> r.sendHttpPutRequest(url, TIMEOUT), "PUT", null, "", null),
                        httpCase("PUT with string",
                                (r, url) -> r.sendHttpPutRequest(url, "application/json", "contentø", headers, TIMEOUT),
                                "PUT", "application/json", "contentø", "bar"),
                        httpCase("PUT with bytes",
                                (r, url) -> r.sendHttpPutRequest(url, "application/octet-stream", bytes, headers,
                                        TIMEOUT),
                                "PUT", "application/octet-stream", "binary-content", "bar"),
                        httpCase("POST", (r, url) -> r.sendHttpPostRequest(url, TIMEOUT), "POST", null, "", null),
                        httpCase("POST with string",
                                (r, url) -> r.sendHttpPostRequest(url, "application/json", "contentø", headers,
                                        TIMEOUT),
                                "POST", "application/json", "contentø", "bar"),
                        httpCase("POST with bytes",
                                (r, url) -> r.sendHttpPostRequest(url, "application/octet-stream", bytes, headers,
                                        TIMEOUT),
                                "POST", "application/octet-stream", "binary-content", "bar"),
                        httpCase("DELETE", (r, url) -> r.sendHttpDeleteRequest(url, TIMEOUT), "DELETE", null, "", null),
                        httpCase("DELETE with headers", (r, url) -> r.sendHttpDeleteRequest(url, headers, TIMEOUT),
                                "DELETE", null, "", "bar"));
    }

    private static Arguments httpCase(String name, HttpCall call, String method, @Nullable String contentType,
            String body, @Nullable String testHeader) {
        return Arguments.of(name, call, method, contentType, body, testHeader);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sendHttpRequest")
    void testSendHttpRequest(String name, HttpCall call, String method, String contentType, String body,
            String testHeader) throws Exception {
        assertEquals("foo", call.send(jRule, url + "/service"));

        ReceivedRequest request = assertRequest(method, contentType, body);
        assertEquals(testHeader, request.headers().getFirst("X-Test"));
    }

    @Test
    void testRequestIsPlainHttp11() throws Exception {
        jRule.sendHttpPostRequest(url + "/service", "text/plain", "content", null, TIMEOUT);

        Headers headers = takeRequest().headers();
        assertNull(headers.getFirst("Upgrade"));
        assertNull(headers.getFirst("HTTP2-Settings"));
        assertNull(headers.getFirst("Transfer-Encoding"));
        assertEquals("7", headers.getFirst("Content-Length"));
    }

    static Stream<Arguments> contentLengthWithoutContent() {
        return Stream.of(contentLengthCase("GET", (r, url) -> r.sendHttpGetRequest(url, TIMEOUT), null),
                contentLengthCase("DELETE", (r, url) -> r.sendHttpDeleteRequest(url, TIMEOUT), null),
                contentLengthCase("POST", (r, url) -> r.sendHttpPostRequest(url, TIMEOUT), "0"),
                contentLengthCase("PUT", (r, url) -> r.sendHttpPutRequest(url, TIMEOUT), "0"));
    }

    private static Arguments contentLengthCase(String method, HttpCall call, @Nullable String contentLength) {
        return Arguments.of(method, call, contentLength);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contentLengthWithoutContent")
    void testContentLengthWithoutContent(String method, HttpCall call, String contentLength) throws Exception {
        call.send(jRule, url + "/service");
        assertEquals(contentLength, takeRequest().headers().getFirst("Content-Length"));
    }

    @Test
    void testContentTypeHeaderWinsOverParameter() throws Exception {
        jRule.sendHttpPostRequest(url + "/service", "text/plain", "{}", Map.of("content-type", "application/json"),
                TIMEOUT);
        assertRequest("POST", "application/json", "{}");
    }

    @Test
    void testContentWithoutContentType() throws Exception {
        jRule.sendHttpPostRequest(url + "/service", null, "content", null, TIMEOUT);
        assertRequest("POST", "application/octet-stream", "content");
    }

    @Test
    void testHeadersManagedByTheClientAreIgnored() throws Exception {
        assertEquals("foo", jRule.sendHttpPostRequest(url + "/service", "text/plain", "content",
                Map.of("content-length", "3", "Connection", "close"), TIMEOUT));
        assertRequest("POST", "text/plain", "content");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Host", "Expect", "Upgrade" })
    void testRestrictedHeaderFails(String header) {
        String message = assertFails(url + "/service", Map.of(header, "other")).getMessage();
        assertTrue(message.contains("-Djdk.httpclient.allowRestrictedHeaders=" + header.toLowerCase()), message);
        assertTrue(requests.isEmpty());
    }

    static Stream<Arguments> invalidHeaders() {
        return Stream.of(Arguments.of("Authorization", "Bearer secret\n"), Arguments.of("X-Test", "secret\u0000"),
                Arguments.of("X Test", "secret"));
    }

    @ParameterizedTest
    @MethodSource("invalidHeaders")
    void testInvalidHeaderFails(String header, String value) {
        Throwable cause = assertFails(url + "/service", Map.of(header, value));
        assertEquals("Header '" + header + "' has an invalid name or value", cause.getMessage());
        // The exception is logged, so it must not contain the value
        assertNull(cause.getCause());
        assertTrue(requests.isEmpty());
    }

    @Test
    void testHeaderWithNonAsciiCharacters() throws Exception {
        jRule.sendHttpGetRequest(url + "/service", Map.of("X-Test", "Døra \uD83D\uDE00 5€"), TIMEOUT);
        assertEquals("D?ra ? 5?", takeRequest().headers().getFirst("X-Test"));
    }

    @Test
    void testCredentialsInUrl() throws Exception {
        jRule.sendHttpGetRequest(url.replace("http://", "http://user:pa:ss%20word@") + "/service", TIMEOUT);
        assertEquals(basicAuthorization("user:pa:ss word"), takeRequest().headers().getFirst("Authorization"));
    }

    @Test
    void testAuthorizationHeaderWinsOverCredentialsInUrl() throws Exception {
        jRule.sendHttpGetRequest(url.replace("http://", "http://user:secret@") + "/service",
                Map.of("Authorization", "Bearer x"), TIMEOUT);
        assertEquals(List.of("Bearer x"), takeRequest().headers().get("Authorization"));
    }

    @ParameterizedTest
    @ValueSource(ints = { 401, 404, 500 })
    void testBodyOfErrorResponseIsReturned(int status) {
        respond("/error", status, "broken".getBytes(StandardCharsets.UTF_8),
                Map.of("WWW-Authenticate", "Basic realm=\"x\""));
        assertEquals("broken", jRule.sendHttpGetRequest(url + "/error", TIMEOUT));
    }

    @Test
    void testEmptyResponse() {
        respond("/empty", 204, new byte[0], Map.of("Content-Encoding", "gzip"));
        assertEquals("", jRule.sendHttpGetRequest(url + "/empty", TIMEOUT));
    }

    @Test
    void testNoContentResponseWithBodyHeaders() throws Exception {
        try (ServerSocket socket = createServerSocket()) {
            Future<List<String>> request = executor.submit(
                    () -> answerRaw(socket, "HTTP/1.1 204 No Content\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n"));
            assertEquals("", jRule.sendHttpPutRequest("http://localhost:" + socket.getLocalPort() + "/", TIMEOUT));
            assertEquals("PUT / HTTP/1.1", get(request).get(0));
        }
    }

    @Test
    void testRedirectIsFollowed() {
        respond("/redirect", 302, new byte[0], Map.of("Location", "/service"));
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/redirect", TIMEOUT));
    }

    @ParameterizedTest
    @CsvSource({ "301, POST, GET", "302, POST, GET", "303, POST, GET", "307, POST, POST", "308, POST, POST",
            "301, PUT, PUT", "302, PUT, PUT", "303, PUT, GET", "307, PUT, PUT", "308, PUT, PUT" })
    void testMethodAfterRedirect(int status, String method, String expectedMethod) throws Exception {
        respond("/redirect", status, new byte[0], Map.of("Location", "/service"));

        if ("POST".equals(method)) {
            jRule.sendHttpPostRequest(url + "/redirect", "text/plain", "content", null, TIMEOUT);
        } else {
            jRule.sendHttpPutRequest(url + "/redirect", "text/plain", "content", null, TIMEOUT);
        }

        assertRequest(method, "text/plain", "content");
        if ("GET".equals(expectedMethod)) {
            assertRequest("GET", null, "");
        } else {
            assertRequest(expectedMethod, "text/plain", "content");
        }
    }

    @Test
    void testRedirectToOtherServerDropsCredentials() throws Exception {
        // Same server, but another host name
        respond("/redirect", 302, new byte[0], Map.of("Location", url.replace("localhost", "127.0.0.1") + "/service"));

        jRule.sendHttpGetRequest(url.replace("http://", "http://user:secret@") + "/redirect",
                Map.of("Cookie", "a=b", "X-Test", "bar"), TIMEOUT);

        Headers first = takeRequest().headers();
        assertEquals(basicAuthorization("user:secret"), first.getFirst("Authorization"));
        assertEquals("a=b", first.getFirst("Cookie"));
        Headers redirected = takeRequest().headers();
        assertNull(redirected.getFirst("Authorization"));
        assertNull(redirected.getFirst("Cookie"));
        assertEquals("bar", redirected.getFirst("X-Test"));
    }

    @Test
    void testRedirectToSameServerKeepsCredentials() throws Exception {
        respond("/redirect", 302, new byte[0], Map.of("Location", url + "/service"));

        jRule.sendHttpGetRequest(url.replace("http://", "http://user:secret@") + "/redirect", Map.of("Cookie", "a=b"),
                TIMEOUT);

        takeRequest();
        Headers redirected = takeRequest().headers();
        assertEquals(basicAuthorization("user:secret"), redirected.getFirst("Authorization"));
        assertEquals("a=b", redirected.getFirst("Cookie"));
    }

    @Test
    void testRedirectToUrlWithIllegalCharacters() {
        respond("/my file", 200, "file".getBytes(StandardCharsets.UTF_8), Map.of());
        respond("/redirect", 302, new byte[0], Map.of("Location", url + "/my file?a=b c"));
        assertEquals("file", jRule.sendHttpGetRequest(url + "/redirect", TIMEOUT));
    }

    @Test
    void testRedirectLoopFails() {
        respond("/loop", 302, new byte[0], Map.of("Location", "/loop"));
        assertFails(url + "/loop", null);
        assertEquals(9, requests.size());
    }

    @Test
    void testResponseOfMaximumSize() {
        respond("/large", 200, new byte[MAX_BODY_SIZE], Map.of());
        assertEquals(MAX_BODY_SIZE, jRule.sendHttpGetRequest(url + "/large", TIMEOUT).length());
    }

    @Test
    void testTooLargeResponseFails() {
        respond("/large", 200, new byte[MAX_BODY_SIZE + 1], Map.of());
        String message = assertFails(url + "/large", null).getMessage();
        assertTrue(message.contains("larger than"), message);
    }

    @Test
    void testTooLargeGzipResponseFails() throws IOException {
        respond("/large", 200, gzip(new byte[MAX_BODY_SIZE + 1]), Map.of("Content-Encoding", "gzip"));
        String message = assertFails(url + "/large", null).getMessage();
        assertTrue(message.contains("larger than"), message);
    }

    @Test
    void testGzipResponse() throws IOException {
        respond("/gzip", 200, gzip("foo".getBytes(StandardCharsets.UTF_8)), Map.of("Content-Encoding", "gzip"));
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/gzip", Map.of("Accept-Encoding", "gzip"), TIMEOUT));
    }

    @ParameterizedTest
    @CsvSource({ "text/plain, UTF-8", "text/plain; charset=\"ISO-8859-1\", ISO-8859-1",
            "text/plain;Charset=utf-16le; format=flowed, UTF-16LE", "text/plain; charset=no-such-charset, UTF-8" })
    void testCharsetOfResponse(String contentType, String charset) {
        respond("/text", 200, "blåbær".getBytes(Charset.forName(charset)), Map.of("Content-Type", contentType));
        assertEquals("blåbær", jRule.sendHttpGetRequest(url + "/text", TIMEOUT));
    }

    @Test
    void testCookiesAreSentBack() throws Exception {
        respond("/login", 200, new byte[0], Map.of("Set-Cookie", "session=abc; Path=/"));
        jRule.sendHttpGetRequest(url + "/login", TIMEOUT);
        takeRequest();

        jRule.sendHttpGetRequest(url + "/service", TIMEOUT);
        assertEquals("session=abc", takeRequest().headers().getFirst("Cookie"));
    }

    @Test
    void testAtMostTwoRequestsPerServerAtTheSameTime() throws Exception {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxRunning = new AtomicInteger();
        server.createContext("/slow", exchange -> {
            maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            running.decrementAndGet();
            send(exchange, 200, new byte[] { 'x' });
        });

        List<Future<String>> results = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            results.add(executor.submit(() -> jRule.sendHttpGetRequest(url + "/slow", TIMEOUT)));
        }
        for (Future<String> result : results) {
            assertEquals("x", get(result));
        }
        assertEquals(2, maxRunning.get());
    }

    @Test
    void testHttpUsesProxyWithCredentials() throws Exception {
        withProxy(proxy -> {
            Future<List<String>> request = executor
                    .submit(() -> answerRaw(proxy, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok"));
            assertEquals("ok", jRule.sendHttpGetRequest("http://example.invalid/x", TIMEOUT));

            List<String> lines = get(request);
            assertEquals("GET http://example.invalid/x HTTP/1.1", lines.get(0));
            assertTrue(lines.contains("Proxy-Authorization: " + basicAuthorization("user:secret")), lines.toString());
        });
    }

    @Test
    void testHttpsUsesHttpProxy() throws Exception {
        withProxy(proxy -> {
            Future<List<String>> request = executor
                    .submit(() -> answerRaw(proxy, "HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n"));
            assertFails("https://example.invalid/x", null);
            assertEquals("CONNECT example.invalid:443 HTTP/1.1", get(request).get(0));
        });
    }

    @Test
    void testProxyCredentialsAreNotSentToOtherServers() throws Exception {
        // localhost doesn't use the proxy by default
        withProxy(proxy -> {
            jRule.sendHttpGetRequest(url + "/service", TIMEOUT);
            assertNull(takeRequest().headers().getFirst("Proxy-Authorization"));
        });
    }

    @ParameterizedTest(name = "response so far: \"{0}\"")
    @ValueSource(strings = { "", "HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\nx" })
    void testTimeoutCancelsRequest(String partialResponse) throws Exception {
        try (ServerSocket socket = createServerSocket()) {
            Future<Boolean> closedByClient = executor
                    .submit(() -> isClosedByClient(socket, partialResponse, new CountDownLatch(1)));

            JRuleRuntimeException e = assertThrows(JRuleRuntimeException.class, () -> jRule
                    .sendHttpGetRequest("http://localhost:" + socket.getLocalPort() + "/", Duration.ofMillis(300)));

            assertInstanceOf(HttpTimeoutException.class, e.getCause());
            assertTrue(get(closedByClient), "The connection is still open");
        }
    }

    @Test
    void testInterruptCancelsRequest() throws Exception {
        try (ServerSocket socket = createServerSocket()) {
            CountDownLatch received = new CountDownLatch(1);
            Future<Boolean> closedByClient = executor.submit(() -> isClosedByClient(socket, "", received));
            AtomicReference<Thread> ruleThread = new AtomicReference<>();
            Future<Boolean> interruptedFlag = executor.submit(() -> {
                ruleThread.set(Thread.currentThread());
                assertFails("http://localhost:" + socket.getLocalPort() + "/", null);
                return Thread.interrupted();
            });

            assertTrue(received.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            assertFalse(interruptedFlag.isDone());
            ruleThread.get().interrupt();

            assertTrue(get(interruptedFlag), "The interrupted flag is not set");
            assertTrue(get(closedByClient), "The connection is still open");
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "PT0S")
    void testNoTimeout(Duration timeout) {
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/service", timeout));
    }

    @ParameterizedTest
    @ValueSource(strings = { "not a url", "/relative", "ftp://localhost/file" })
    void testInvalidUrlFails(String invalidUrl) {
        assertInstanceOf(IllegalArgumentException.class, assertFails(invalidUrl, null));
    }

    @Test
    void testConnectionFailure() {
        server.stop(0);
        assertInstanceOf(IOException.class, assertFails(url + "/service", null));
    }

    @Test
    void testHttpsRejectsUnknownCertificate() throws Exception {
        HttpServer httpsServer = startHttpsServer(loadKeyStore());
        try {
            Throwable cause = assertFails("https://localhost:" + httpsServer.getAddress().getPort() + "/service", null);
            assertInstanceOf(SSLException.class, cause.getCause());
        } finally {
            httpsServer.stop(0);
        }
    }

    @Test
    void testHttpsUsesTheGivenTrustManager() throws Exception {
        KeyStore keyStore = loadKeyStore();
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        trustStore.load(null, null);
        trustStore.setCertificateEntry("test", keyStore.getCertificate("test"));
        JRuleActionHandler.get().setTrustManager(createTrustManager(trustStore));

        HttpServer httpsServer = startHttpsServer(keyStore);
        try {
            assertEquals("ok", jRule.sendHttpGetRequest(
                    "https://localhost:" + httpsServer.getAddress().getPort() + "/service", TIMEOUT));
        } finally {
            httpsServer.stop(0);
        }
    }

    /**
     * @return The cause of the exception that the rule gets
     */
    private Throwable assertFails(String url, @Nullable Map<String, String> headers) {
        JRuleRuntimeException e = assertThrows(JRuleRuntimeException.class,
                () -> jRule.sendHttpGetRequest(url, headers, TIMEOUT));
        return e.getCause();
    }

    private ReceivedRequest assertRequest(String method, String contentType, String body) throws InterruptedException {
        ReceivedRequest request = takeRequest();
        assertEquals(method, request.method());
        assertEquals(contentType, request.headers().getFirst("Content-Type"));
        assertEquals(body, request.body());
        return request;
    }

    private ReceivedRequest takeRequest() throws InterruptedException {
        ReceivedRequest request = requests.poll(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        assertNotNull(request, "No request received");
        return request;
    }

    private static <T> T get(Future<T> future) throws Exception {
        // Longer than the timeouts of the requests and sockets, so that their errors are reported
        return future.get(2 * TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }

    private void respond(String path, int status, byte[] body, Map<String, String> headers) {
        server.createContext(path, exchange -> {
            headers.forEach(exchange.getResponseHeaders()::set);
            requests.add(new ReceivedRequest(exchange.getRequestMethod(), exchange.getRequestHeaders(),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            send(exchange, status, body);
        });
    }

    private static void send(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private static ServerSocket createServerSocket() throws IOException {
        ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        socket.setSoTimeout((int) TIMEOUT.toMillis());
        return socket;
    }

    /**
     * @return The request line and the headers
     */
    private static List<String> answerRaw(ServerSocket serverSocket, String response) throws IOException {
        try (Socket socket = accept(serverSocket)) {
            List<String> lines = readHead(createReader(socket));
            socket.getOutputStream().write(response.getBytes(StandardCharsets.US_ASCII));
            return lines;
        }
    }

    /**
     * Receives a request, sends an incomplete response and waits for the client to close the connection.
     */
    private static boolean isClosedByClient(ServerSocket serverSocket, String partialResponse, CountDownLatch received)
            throws IOException {
        try (Socket socket = accept(serverSocket)) {
            BufferedReader reader = createReader(socket);
            readHead(reader);
            socket.getOutputStream().write(partialResponse.getBytes(StandardCharsets.US_ASCII));
            received.countDown();
            return reader.read() == -1;
        } catch (SocketTimeoutException e) {
            return false;
        } catch (SocketException e) {
            // Connection reset
            return true;
        }
    }

    private static Socket accept(ServerSocket serverSocket) throws IOException {
        Socket socket = serverSocket.accept();
        socket.setSoTimeout((int) TIMEOUT.toMillis());
        return socket;
    }

    private static BufferedReader createReader(Socket socket) throws IOException {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
    }

    private static List<String> readHead(BufferedReader reader) throws IOException {
        List<String> lines = new ArrayList<>();
        for (String line = reader.readLine(); line != null && !line.isEmpty(); line = reader.readLine()) {
            lines.add(line);
        }
        return lines;
    }

    private static void withProxy(ThrowingConsumer<ServerSocket> test) throws Exception {
        try (ServerSocket proxy = createServerSocket()) {
            System.setProperty("http.proxyHost", "127.0.0.1");
            System.setProperty("http.proxyPort", String.valueOf(proxy.getLocalPort()));
            System.setProperty("http.proxyUser", "user");
            System.setProperty("http.proxyPassword", "secret");
            test.accept(proxy);
        } catch (Exception | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new AssertionError(e);
        } finally {
            List.of("http.proxyHost", "http.proxyPort", "http.proxyUser", "http.proxyPassword")
                    .forEach(System::clearProperty);
        }
    }

    private static String basicAuthorization(String credentials) {
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] gzip(byte[] content) throws IOException {
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write(content);
        }
        return compressed.toByteArray();
    }

    private KeyStore loadKeyStore() throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = getClass().getResourceAsStream("/http/localhost.p12")) {
            keyStore.load(in, KEYSTORE_PASSWORD);
        }
        return keyStore;
    }

    /**
     * @param trustStore The trusted certificates, or null for the defaults of the JDK
     */
    private static TrustManager createTrustManager(@Nullable KeyStore trustStore) throws GeneralSecurityException {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(trustStore);
        return factory.getTrustManagers()[0];
    }

    private static HttpServer startHttpsServer(KeyStore keyStore) throws GeneralSecurityException, IOException {
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keyStore, KEYSTORE_PASSWORD);
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(keyManagers.getKeyManagers(), null, null);

        HttpsServer httpsServer = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        httpsServer.setHttpsConfigurator(new HttpsConfigurator(sslContext));
        httpsServer.createContext("/service", exchange -> send(exchange, 200, new byte[] { 'o', 'k' }));
        httpsServer.start();
        return httpsServer;
    }
}
