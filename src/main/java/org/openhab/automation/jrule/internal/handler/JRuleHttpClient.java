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
package org.openhab.automation.jrule.internal.handler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow.Subscription;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.automation.jrule.internal.JRuleLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link JRuleHttpClient} sends the HTTP requests of the rules with the HTTP client of the JDK.
 *
 * @author Arne Seime - Initial contribution
 */
@NonNullByDefault
class JRuleHttpClient {

    private static final String LOG_NAME_HTTP = "JRuleHttpClient";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    private static final int MAX_REDIRECTS = 8;

    /**
     * The default limit of the Jetty client, which sent the requests before. It protects openHAB from running out of
     * memory if a response is very large or never ends.
     */
    private static final int MAX_BODY_SIZE = 2 * 1024 * 1024;

    /**
     * Many embedded devices only handle a few connections at the same time, further requests wait for their turn
     */
    private static final int MAX_REQUESTS_PER_SERVER = 2;

    /**
     * Headers that the client only accepts if the Java option jdk.httpclient.allowRestrictedHeaders contains them
     */
    private static final Set<String> RESTRICTED_HEADERS = Set.of("connection", "expect", "host", "upgrade");

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private static final Pattern CHARSET_PATTERN = Pattern.compile(";\\s*charset\\s*=\\s*[\"']?([^\\s;\"']+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NON_ASCII_PATTERN = Pattern.compile("[^\\x00-\\x7F]");
    private static final Pattern ILLEGAL_URI_CHARACTER_PATTERN = Pattern.compile("[^\\x21-\\x7E]|[\"<>\\\\^`{|}]");

    private final Logger logger = LoggerFactory.getLogger(JRuleHttpClient.class);

    private final HttpClient client;
    private final Map<String, Semaphore> serverPermits = new ConcurrentHashMap<>();

    /**
     * @param trustManager Decides which server certificates to trust, or null to use the defaults of the JDK
     */
    JRuleHttpClient(@Nullable TrustManager trustManager) {
        // HTTP/2 is off because the client then adds upgrade headers to every plain http request, which many
        // embedded devices can't handle. Redirects are followed in send(), because the client of JDK 21 sends the
        // credentials to the new server too.
        final HttpClient.Builder builder = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(CONNECT_TIMEOUT)
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .proxy(new HttpsFallbackProxySelector());
        if (trustManager != null) {
            builder.sslContext(createSslContext(trustManager));
        }
        client = builder.build();
    }

    /**
     * Sends a request, follows redirects and returns the response body, whatever the status code is.
     *
     * @param method HTTP method
     * @param url Target URL
     * @param headers Header parameters for the request
     * @param contentType Content type of the content, only used if there is content
     * @param content Request content
     * @param timeout Time after the request will be canceled, or null then it will never be canceled
     * @return Response body
     * @throws IOException If the request failed, timed out or was interrupted
     * @throws IllegalArgumentException If the url or a header is not valid
     */
    String send(String method, String url, @Nullable Map<String, String> headers, @Nullable String contentType,
            byte @Nullable [] content, @Nullable Duration timeout) throws IOException {
        final long start = System.nanoTime();
        final long timeoutNanos = timeout != null && timeout.toMillis() > 0 ? TimeUnit.NANOSECONDS.convert(timeout)
                : Long.MAX_VALUE;

        URI uri = URI.create(url);
        String currentMethod = method;
        byte[] currentContent = content;
        final Map<String, String> currentHeaders = createHeaders(uri, headers, contentType, content != null);
        try {
            for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
                final HttpRequest request = createRequest(currentMethod, uri, currentHeaders, currentContent);
                final HttpResponse<byte[]> response = exchange(request, timeoutNanos - (System.nanoTime() - start));
                if (response == null) {
                    return "";
                }
                final URI target = getRedirectTarget(response, uri);
                if (target == null) {
                    return decodeBody(response);
                }

                final int status = response.statusCode();
                if (status == 303 || (status <= 302 && "POST".equals(currentMethod))) {
                    currentMethod = "GET";
                    currentContent = null;
                    currentHeaders.remove("Content-Type");
                }
                if (!getServer(uri).equals(getServer(target))) {
                    List.of("Authorization", "Cookie", "Host").forEach(currentHeaders::remove);
                }
                uri = target;
            }
        } catch (TimeoutException e) {
            throw new HttpTimeoutException("No complete response within " + timeout);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for the response");
        }
        throw new IOException("More than " + MAX_REDIRECTS + " redirects");
    }

    /**
     * Cancels the running requests and releases the threads and connections.
     */
    void close() {
        client.shutdownNow();
    }

    /**
     * @return The response, or null for a response without content that the JDK client doesn't accept
     */
    private @Nullable HttpResponse<byte[]> exchange(HttpRequest request, long timeoutNanos)
            throws IOException, InterruptedException, TimeoutException {
        final long start = System.nanoTime();
        final Semaphore permits = Objects.requireNonNull(serverPermits.computeIfAbsent(getServer(request.uri()),
                server -> new Semaphore(MAX_REQUESTS_PER_SERVER, true)));
        if (!permits.tryAcquire(timeoutNanos, TimeUnit.NANOSECONDS)) {
            throw new TimeoutException();
        }
        try {
            final CompletableFuture<HttpResponse<byte[]>> future = client.sendAsync(request,
                    responseInfo -> new LimitedBodySubscriber());
            try {
                // The timeout of HttpRequest ends when the headers have arrived, this one includes the body
                return future.get(timeoutNanos - (System.nanoTime() - start), TimeUnit.NANOSECONDS);
            } catch (TimeoutException | InterruptedException e) {
                future.cancel(true);
                throw e;
            } catch (ExecutionException e) {
                final Throwable cause = e.getCause();
                final String message = cause != null ? cause.getMessage() : null;
                // Some devices send "Transfer-Encoding: chunked" with a 204. The request succeeded, but the client
                // reports that as an error and has no setting for it.
                if (message != null && message.contains("with 204 response")) {
                    return null;
                }
                throw new IOException(cause);
            }
        } finally {
            permits.release();
        }
    }

    private Map<String, String> createHeaders(URI uri, @Nullable Map<String, String> headers,
            @Nullable String contentType, boolean hasContent) {
        final Map<String, String> result = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (hasContent) {
            result.put("Content-Type", contentType != null ? contentType : DEFAULT_CONTENT_TYPE);
        }
        final String userInfo = uri.getUserInfo();
        if (userInfo != null) {
            result.put("Authorization", basicAuthorization(userInfo.contains(":") ? userInfo : userInfo + ":"));
        }
        final String proxyUser = System.getProperty("http.proxyUser");
        if (proxyUser != null) {
            // The client leaves this header out if the request doesn't go through a proxy
            result.put("Proxy-Authorization",
                    basicAuthorization(proxyUser + ":" + System.getProperty("http.proxyPassword", "")));
        }
        if (headers != null) {
            result.putAll(headers);
        }
        return result;
    }

    private HttpRequest createRequest(String method, URI uri, Map<String, String> headers, byte @Nullable [] content) {
        final HttpRequest.Builder builder = HttpRequest.newBuilder(uri);
        if (content != null) {
            builder.method(method, BodyPublishers.ofByteArray(content));
        } else if ("GET".equals(method)) {
            // method() would add "Content-Length: 0", which only belongs in a POST or PUT without content
            builder.GET();
        } else if ("DELETE".equals(method)) {
            builder.DELETE();
        } else {
            builder.method(method, BodyPublishers.noBody());
        }
        headers.forEach((name, value) -> setHeader(builder, name, value));
        return builder.build();
    }

    private void setHeader(HttpRequest.Builder builder, String name, String value) {
        if ("Content-Length".equalsIgnoreCase(name)) {
            // Always set by the client
            return;
        }
        final String asciiValue = NON_ASCII_PATTERN.matcher(value).replaceAll("?");
        if (!asciiValue.equals(value)) {
            JRuleLog.warn(logger, LOG_NAME_HTTP,
                    "Header {} contains characters that are not ASCII, they are sent as '?'", name);
        }
        if (isRestricted(name)) {
            final String option = "-Djdk.httpclient.allowRestrictedHeaders=" + name.toLowerCase(Locale.ROOT);
            if ("Connection".equalsIgnoreCase(name)) {
                JRuleLog.warn(logger, LOG_NAME_HTTP, "Ignoring header Connection, it needs the Java option {}", option);
                return;
            }
            throw new IllegalArgumentException("Header " + name + " needs the Java option " + option);
        }
        try {
            builder.setHeader(name, asciiValue);
        } catch (IllegalArgumentException e) {
            // The message of the original exception contains the value, which can be a password or token
            throw new IllegalArgumentException("Header '" + name + "' has an invalid name or value");
        }
    }

    /**
     * @return true if the client doesn't accept the header, whatever the value is
     */
    private static boolean isRestricted(String name) {
        if (!RESTRICTED_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
            return false;
        }
        try {
            HttpRequest.newBuilder().setHeader(name, "x");
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static @Nullable URI getRedirectTarget(HttpResponse<byte[]> response, URI uri) {
        final int status = response.statusCode();
        final String location = response.headers().firstValue("Location").orElse(null);
        if (location == null || !(status == 301 || status == 302 || status == 303 || status == 307 || status == 308)) {
            return null;
        }
        return uri.resolve(ILLEGAL_URI_CHARACTER_PATTERN.matcher(location)
                .replaceAll(match -> URLEncoder.encode(match.group(), StandardCharsets.UTF_8).replace("+", "%20")));
    }

    /**
     * @return Scheme, host and port
     */
    private static String getServer(URI uri) {
        final String scheme = String.valueOf(uri.getScheme()).toLowerCase();
        final int port = uri.getPort() != -1 ? uri.getPort() : "https".equals(scheme) ? 443 : 80;
        return scheme + "://" + String.valueOf(uri.getHost()).toLowerCase() + ":" + port;
    }

    private static String basicAuthorization(String credentials) {
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeBody(HttpResponse<byte[]> response) throws IOException {
        byte[] body = response.body();
        // Not requested by default, but a rule can set Accept-Encoding
        if (body.length > 0 && "gzip".equalsIgnoreCase(response.headers().firstValue("Content-Encoding").orElse(""))) {
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(body))) {
                body = gzip.readNBytes(MAX_BODY_SIZE + 1);
            }
            if (body.length > MAX_BODY_SIZE) {
                throw createTooLargeException();
            }
        }
        return new String(body, getCharset(response.headers().firstValue("Content-Type").orElse(null)));
    }

    private static Charset getCharset(@Nullable String contentType) {
        final Matcher matcher = CHARSET_PATTERN.matcher(contentType != null ? contentType : "");
        final String name = matcher.find() ? matcher.group(1) : null;
        if (name != null) {
            try {
                return Charset.forName(name);
            } catch (IllegalArgumentException e) {
                // Unknown charset, use the default
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static SSLContext createSslContext(TrustManager trustManager) {
        try {
            final SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[] { trustManager }, null);
            return sslContext;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not create the TLS context", e);
        }
    }

    private static IOException createTooLargeException() {
        return new IOException("The response is larger than " + MAX_BODY_SIZE + " bytes");
    }

    /**
     * Collects the body and cancels the request if it gets too large.
     */
    @NonNullByDefault({})
    private static class LimitedBodySubscriber implements BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();
        private Subscription subscription;

        @Override
        public CompletionStage<byte[]> getBody() {
            return result;
        }

        @Override
        public void onSubscribe(Subscription subscription) {
            this.subscription = subscription;
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (result.isDone()) {
                return;
            }
            for (ByteBuffer buffer : buffers) {
                if (body.size() + buffer.remaining() > MAX_BODY_SIZE) {
                    subscription.cancel();
                    result.completeExceptionally(createTooLargeException());
                    return;
                }
                final byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                body.writeBytes(bytes);
            }
        }

        @Override
        public void onError(Throwable throwable) {
            result.completeExceptionally(throwable);
        }

        @Override
        public void onComplete() {
            result.complete(body.toByteArray());
        }
    }

    /**
     * Uses the proxy settings of the JDK, but sends https through http.proxyHost too if there is no https.proxyHost.
     */
    @NonNullByDefault({})
    private static class HttpsFallbackProxySelector extends ProxySelector {
        @Override
        public List<Proxy> select(URI uri) {
            final boolean useHttpProxy = "https".equalsIgnoreCase(uri.getScheme())
                    && System.getProperty("https.proxyHost") == null;
            return ProxySelector.getDefault()
                    .select(useHttpProxy ? URI.create("http://" + uri.getRawAuthority()) : uri);
        }

        @Override
        public void connectFailed(URI uri, SocketAddress address, IOException e) {
            ProxySelector.getDefault().connectFailed(uri, address, e);
        }
    }
}
