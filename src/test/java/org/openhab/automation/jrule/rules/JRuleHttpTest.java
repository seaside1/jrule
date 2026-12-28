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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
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
import java.net.http.HttpTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
    private static final char[] KEYSTORE_PASSWORD = "changeit".toCharArray();

    private final JRule jRule = new JRule();
    private final LinkedBlockingQueue<ReceivedRequest> requests = new LinkedBlockingQueue<>();
    private final CountDownLatch stalledResponses = new CountDownLatch(1);
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private HttpServer server;
    private String url;

    private record ReceivedRequest(String method, Headers headers, String body) {
    }

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(executor);
        server.start();
        url = "http://localhost:" + server.getAddress().getPort();
        respond("/service", 200, "foo".getBytes(StandardCharsets.UTF_8), Map.of());
    }

    @AfterEach
    void stopServer() {
        stalledResponses.countDown();
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    void testSendHttpGetRequest() throws Exception {
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/service", TIMEOUT));
        assertRequest("GET", null, "");

        assertEquals("foo", jRule.sendHttpGetRequest(url + "/service", Map.of("X-Test", "bar"), TIMEOUT));
        assertEquals("bar", assertRequest("GET", null, "").headers().getFirst("X-Test"));
    }

    @Test
    void testSendHttpPutRequest() throws Exception {
        assertEquals("foo", jRule.sendHttpPutRequest(url + "/service", TIMEOUT));
        assertRequest("PUT", null, "");

        assertEquals("foo", jRule.sendHttpPutRequest(url + "/service", "application/json", "string-contentø",
                Map.of("X-Test", "bar"), TIMEOUT));
        assertEquals("bar", assertRequest("PUT", "application/json", "string-contentø").headers().getFirst("X-Test"));

        assertEquals("foo", jRule.sendHttpPutRequest(url + "/service", "application/octet-stream",
                "binary-content".getBytes(StandardCharsets.UTF_8), Map.of(), TIMEOUT));
        assertRequest("PUT", "application/octet-stream", "binary-content");
    }

    @Test
    void testSendHttpPostRequest() throws Exception {
        assertEquals("foo", jRule.sendHttpPostRequest(url + "/service", TIMEOUT));
        assertRequest("POST", null, "");

        assertEquals("foo", jRule.sendHttpPostRequest(url + "/service", "application/json", "string-contentø",
                Map.of("X-Test", "bar"), TIMEOUT));
        assertEquals("bar", assertRequest("POST", "application/json", "string-contentø").headers().getFirst("X-Test"));

        assertEquals("foo", jRule.sendHttpPostRequest(url + "/service", "application/octet-stream",
                "binary-content".getBytes(StandardCharsets.UTF_8), Map.of(), TIMEOUT));
        assertRequest("POST", "application/octet-stream", "binary-content");
    }

    @Test
    void testSendHttpDeleteRequest() throws Exception {
        assertEquals("foo", jRule.sendHttpDeleteRequest(url + "/service", TIMEOUT));
        assertRequest("DELETE", null, "");

        assertEquals("foo", jRule.sendHttpDeleteRequest(url + "/service", Map.of("X-Test", "bar"), TIMEOUT));
        assertEquals("bar", assertRequest("DELETE", null, "").headers().getFirst("X-Test"));
    }

    @Test
    void testRequestIsPlainHttp11() throws Exception {
        jRule.sendHttpPostRequest(url + "/service", "text/plain", "content", null, TIMEOUT);

        Headers headers = requests.take().headers();
        assertNull(headers.getFirst("Upgrade"));
        assertNull(headers.getFirst("HTTP2-Settings"));
        assertNull(headers.getFirst("Transfer-Encoding"));
        assertEquals("7", headers.getFirst("Content-Length"));
    }

    @Test
    void testContentLengthWithoutContent() throws Exception {
        jRule.sendHttpGetRequest(url + "/service", TIMEOUT);
        assertNull(requests.take().headers().getFirst("Content-Length"));
        jRule.sendHttpDeleteRequest(url + "/service", TIMEOUT);
        assertNull(requests.take().headers().getFirst("Content-Length"));
        jRule.sendHttpPostRequest(url + "/service", TIMEOUT);
        assertEquals("0", requests.take().headers().getFirst("Content-Length"));
        jRule.sendHttpPutRequest(url + "/service", TIMEOUT);
        assertEquals("0", requests.take().headers().getFirst("Content-Length"));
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

    @Test
    void testRestrictedHeaderFails() {
        JRuleRuntimeException e = assertThrows(JRuleRuntimeException.class,
                () -> jRule.sendHttpGetRequest(url + "/service", Map.of("Host", "other"), TIMEOUT));
        assertTrue(e.getCause().getMessage().contains("jdk.httpclient.allowRestrictedHeaders=host"));
        assertTrue(requests.isEmpty());
    }

    @Test
    void testCredentialsInUrl() throws Exception {
        String urlWithUser = url.replace("http://", "http://user:pa:ss%20word@") + "/service";
        assertEquals("foo", jRule.sendHttpGetRequest(urlWithUser, TIMEOUT));
        assertEquals("Basic " + Base64.getEncoder().encodeToString("user:pa:ss word".getBytes(StandardCharsets.UTF_8)),
                requests.take().headers().getFirst("Authorization"));

        assertEquals("foo", jRule.sendHttpGetRequest(urlWithUser, Map.of("Authorization", "Bearer x"), TIMEOUT));
        assertEquals(List.of("Bearer x"), requests.take().headers().get("Authorization"));
    }

    @Test
    void testBodyOfErrorResponseIsReturned() {
        respond("/error", 500, "broken".getBytes(StandardCharsets.UTF_8), Map.of());
        respond("/unauthorized", 401, "login".getBytes(StandardCharsets.UTF_8),
                Map.of("WWW-Authenticate", "Basic realm=\"x\""));

        assertEquals("broken", jRule.sendHttpGetRequest(url + "/error", TIMEOUT));
        assertEquals("login", jRule.sendHttpGetRequest(url + "/unauthorized", TIMEOUT));
    }

    @Test
    void testEmptyResponse() {
        respond("/empty", 204, new byte[0], Map.of("Content-Encoding", "gzip"));
        assertEquals("", jRule.sendHttpGetRequest(url + "/empty", TIMEOUT));
    }

    @Test
    void testRedirectIsFollowed() {
        respond("/redirect", 302, new byte[0], Map.of("Location", "/service"));
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/redirect", TIMEOUT));
    }

    @Test
    void testRedirectChangesPostToGetButKeepsPut() throws Exception {
        respond("/redirect", 302, new byte[0], Map.of("Location", "/service"));
        respond("/redirect307", 307, new byte[0], Map.of("Location", "/service"));

        jRule.sendHttpPostRequest(url + "/redirect", "text/plain", "content", null, TIMEOUT);
        assertRequest("POST", "text/plain", "content");
        assertRequest("GET", null, "");

        jRule.sendHttpPutRequest(url + "/redirect", "text/plain", "content", null, TIMEOUT);
        assertRequest("PUT", "text/plain", "content");
        assertRequest("PUT", "text/plain", "content");

        jRule.sendHttpPostRequest(url + "/redirect307", "text/plain", "content", null, TIMEOUT);
        assertRequest("POST", "text/plain", "content");
        assertRequest("POST", "text/plain", "content");
    }

    @Test
    void testRedirectOnlyKeepsCredentialsOnTheSameServer() throws Exception {
        // Same server, but another host name
        String otherUrl = url.replace("localhost", "127.0.0.1");
        respond("/other", 302, new byte[0], Map.of("Location", otherUrl + "/service"));
        respond("/same", 302, new byte[0], Map.of("Location", url + "/service"));
        String urlWithUser = url.replace("http://", "http://user:secret@");
        Map<String, String> headers = Map.of("Cookie", "a=b", "X-Test", "bar");

        jRule.sendHttpGetRequest(urlWithUser + "/other", headers, TIMEOUT);
        requests.take();
        Headers other = requests.take().headers();
        assertNull(other.getFirst("Authorization"));
        assertNull(other.getFirst("Cookie"));
        assertEquals("bar", other.getFirst("X-Test"));

        jRule.sendHttpGetRequest(urlWithUser + "/same", headers, TIMEOUT);
        Headers first = requests.take().headers();
        Headers same = requests.take().headers();
        assertEquals(first.getFirst("Authorization"), same.getFirst("Authorization"));
        assertEquals("a=b", same.getFirst("Cookie"));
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
        assertThrows(JRuleRuntimeException.class, () -> jRule.sendHttpGetRequest(url + "/loop", TIMEOUT));
        assertEquals(9, requests.size());
    }

    @Test
    void testHeaderWithNonAsciiCharacters() throws Exception {
        jRule.sendHttpGetRequest(url + "/service", Map.of("X-Test", "Døra \uD83D\uDE00 5€"), TIMEOUT);
        assertEquals("D?ra ? 5?", requests.take().headers().getFirst("X-Test"));
    }

    @Test
    void testTooLargeResponseFails() throws IOException {
        byte[] large = new byte[2 * 1024 * 1024 + 1];
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write(large);
        }
        respond("/large", 200, large, Map.of());
        respond("/bomb", 200, compressed.toByteArray(), Map.of("Content-Encoding", "gzip"));
        respond("/limit", 200, Arrays.copyOf(large, large.length - 1), Map.of());

        assertThrows(JRuleRuntimeException.class, () -> jRule.sendHttpGetRequest(url + "/large", TIMEOUT));
        assertThrows(JRuleRuntimeException.class, () -> jRule.sendHttpGetRequest(url + "/bomb", TIMEOUT));
        assertEquals(large.length - 1, jRule.sendHttpGetRequest(url + "/limit", TIMEOUT).length());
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
            assertEquals("x", result.get());
        }
        assertEquals(2, maxRunning.get());
    }

    @Test
    void testNoContentResponseWithBodyHeaders() throws Exception {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Future<?> response = executor.submit(() -> {
                answerRaw(socket, "HTTP/1.1 204 No Content\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n");
                return null;
            });
            assertEquals("", jRule.sendHttpPutRequest("http://localhost:" + socket.getLocalPort() + "/", TIMEOUT));
            response.get();
        }
    }

    @Test
    void testProxy() throws Exception {
        try (ServerSocket proxy = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            System.setProperty("http.proxyHost", "127.0.0.1");
            System.setProperty("http.proxyPort", String.valueOf(proxy.getLocalPort()));
            System.setProperty("http.proxyUser", "user");
            System.setProperty("http.proxyPassword", "secret");

            Future<List<String>> request = executor
                    .submit(() -> answerRaw(proxy, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok"));
            assertEquals("ok", jRule.sendHttpGetRequest("http://example.invalid/x", TIMEOUT));
            assertEquals("GET http://example.invalid/x HTTP/1.1", request.get().get(0));
            assertTrue(request.get().contains("Proxy-Authorization: Basic "
                    + Base64.getEncoder().encodeToString("user:secret".getBytes(StandardCharsets.UTF_8))));

            // https uses http.proxyHost too
            request = executor.submit(() -> answerRaw(proxy, "HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n"));
            assertThrows(JRuleRuntimeException.class,
                    () -> jRule.sendHttpGetRequest("https://example.invalid/x", TIMEOUT));
            assertEquals("CONNECT example.invalid:443 HTTP/1.1", request.get().get(0));

            // Not sent to a server that is not behind the proxy, localhost is excluded by default
            jRule.sendHttpGetRequest(url + "/service", TIMEOUT);
            assertNull(requests.take().headers().getFirst("Proxy-Authorization"));
        } finally {
            List.of("http.proxyHost", "http.proxyPort", "http.proxyUser", "http.proxyPassword")
                    .forEach(System::clearProperty);
        }
    }

    @Test
    void testCookiesAreSentBack() throws Exception {
        respond("/login", 200, new byte[0], Map.of("Set-Cookie", "session=abc; Path=/"));
        jRule.sendHttpGetRequest(url + "/login", TIMEOUT);
        requests.take();

        jRule.sendHttpGetRequest(url + "/service", TIMEOUT);
        assertEquals("session=abc", requests.take().headers().getFirst("Cookie"));
    }

    @Test
    void testCharsetOfResponse() {
        respond("/default", 200, "blåbær".getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "text/plain"));
        respond("/latin1", 200, "blåbær".getBytes(StandardCharsets.ISO_8859_1),
                Map.of("Content-Type", "text/plain; charset=\"ISO-8859-1\""));
        respond("/utf16", 200, "blåbær".getBytes(Charset.forName("UTF-16LE")),
                Map.of("Content-Type", "text/plain;Charset=utf-16le; format=flowed"));
        respond("/unknown", 200, "blåbær".getBytes(StandardCharsets.UTF_8),
                Map.of("Content-Type", "text/plain; charset=no-such-charset"));

        for (String path : List.of("/default", "/latin1", "/utf16", "/unknown")) {
            assertEquals("blåbær", jRule.sendHttpGetRequest(url + path, TIMEOUT), path);
        }
    }

    @Test
    void testGzipResponse() throws IOException {
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write("foo".getBytes(StandardCharsets.UTF_8));
        }
        respond("/gzip", 200, compressed.toByteArray(), Map.of("Content-Encoding", "gzip"));

        assertEquals("foo", jRule.sendHttpGetRequest(url + "/gzip", Map.of("Accept-Encoding", "gzip"), TIMEOUT));
    }

    @Test
    void testTimeoutWithoutResponse() {
        server.createContext("/stalled", exchange -> awaitStalledResponses());
        assertTimeout("/stalled");
    }

    @Test
    void testTimeoutInTheMiddleOfTheBody() {
        server.createContext("/stalled", exchange -> {
            exchange.sendResponseHeaders(200, 100);
            exchange.getResponseBody().write('x');
            exchange.getResponseBody().flush();
            awaitStalledResponses();
        });
        assertTimeout("/stalled");
    }

    @Test
    void testNoTimeout() {
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/service", null));
        assertEquals("foo", jRule.sendHttpGetRequest(url + "/service", Duration.ZERO));
    }

    @Test
    void testInterruptCancelsRequest() {
        server.createContext("/stalled", exchange -> awaitStalledResponses());
        Thread.currentThread().interrupt();
        try {
            assertThrows(JRuleRuntimeException.class, () -> jRule.sendHttpGetRequest(url + "/stalled", TIMEOUT));
        } finally {
            assertTrue(Thread.interrupted());
        }
    }

    @Test
    void testInvalidUrlAndConnectionFailure() {
        for (String invalid : List.of("not a url", "/relative", "ftp://localhost/file")) {
            assertThrows(JRuleRuntimeException.class, () -> jRule.sendHttpGetRequest(invalid, TIMEOUT), invalid);
        }

        server.stop(0);
        JRuleRuntimeException e = assertThrows(JRuleRuntimeException.class,
                () -> jRule.sendHttpGetRequest(url + "/service", TIMEOUT));
        assertInstanceOf(IOException.class, e.getCause());
    }

    @Test
    void testHttpsUsesTheGivenTrustManager() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = getClass().getResourceAsStream("/http/localhost.p12")) {
            keyStore.load(in, KEYSTORE_PASSWORD);
        }
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keyStore, KEYSTORE_PASSWORD);
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(keyManagers.getKeyManagers(), null, null);
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        trustStore.load(null, null);
        trustStore.setCertificateEntry("test", keyStore.getCertificate("test"));
        TrustManagerFactory trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trustManagers.init(trustStore);
        TrustManagerFactory defaultTrustManagers = TrustManagerFactory
                .getInstance(TrustManagerFactory.getDefaultAlgorithm());
        defaultTrustManagers.init((KeyStore) null);

        HttpsServer httpsServer = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        httpsServer.setHttpsConfigurator(new HttpsConfigurator(sslContext));
        httpsServer.createContext("/service", exchange -> send(exchange, 200, new byte[] { 'o', 'k' }));
        httpsServer.start();
        String httpsUrl = "https://localhost:" + httpsServer.getAddress().getPort() + "/service";
        try {
            assertThrows(JRuleRuntimeException.class, () -> jRule.sendHttpGetRequest(httpsUrl, TIMEOUT));

            JRuleActionHandler.get().setTrustManager(trustManagers.getTrustManagers()[0]);
            assertEquals("ok", jRule.sendHttpGetRequest(httpsUrl, TIMEOUT));
        } finally {
            JRuleActionHandler.get().setTrustManager(defaultTrustManagers.getTrustManagers()[0]);
            httpsServer.stop(0);
        }
    }

    private void assertTimeout(String path) {
        JRuleRuntimeException e = assertTimeoutPreemptively(TIMEOUT, () -> assertThrows(JRuleRuntimeException.class,
                () -> jRule.sendHttpGetRequest(url + path, Duration.ofMillis(300))));
        assertInstanceOf(HttpTimeoutException.class, e.getCause());
    }

    private ReceivedRequest assertRequest(String method, String contentType, String body) throws InterruptedException {
        ReceivedRequest request = requests.take();
        assertEquals(method, request.method());
        assertEquals(contentType, request.headers().getFirst("Content-Type"));
        assertEquals(body, request.body());
        return request;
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

    private static List<String> answerRaw(ServerSocket serverSocket, String response) throws IOException {
        try (Socket socket = serverSocket.accept()) {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            List<String> lines = new ArrayList<>();
            for (String line = reader.readLine(); line != null && !line.isEmpty(); line = reader.readLine()) {
                lines.add(line);
            }
            socket.getOutputStream().write(response.getBytes(StandardCharsets.US_ASCII));
            return lines;
        }
    }

    private void awaitStalledResponses() {
        try {
            stalledResponses.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
