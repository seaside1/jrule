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

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

import javax.net.ssl.TrustManager;

import org.eclipse.jdt.annotation.Nullable;
import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.core.io.net.exec.ExecUtil;

/**
 * The {@link JRuleEventHandler} is responsible for handling commands and status
 * updates for JRule
 *
 * @author Joseph (Seaside) Hagberg - Initial contribution
 */
public class JRuleActionHandler {

    private static final JRuleActionHandler INSTANCE = new JRuleActionHandler();

    private volatile JRuleHttpClient httpClient = new JRuleHttpClient(null);

    private JRuleActionHandler() {
    }

    public static JRuleActionHandler get() {
        return INSTANCE;
    }

    /**
     * Sets the trust manager for https requests, so that the certificates that openHAB trusts work in rules too
     *
     * @param trustManager Trust manager of openHAB
     */
    public void setTrustManager(TrustManager trustManager) {
        final JRuleHttpClient oldClient = httpClient;
        httpClient = new JRuleHttpClient(trustManager);
        oldClient.close();
    }

    /**
     * Cancels the running HTTP requests
     */
    public void dispose() {
        httpClient.close();
    }

    public void executeCommandLine(String... commandLine) {
        ExecUtil.executeCommandLine(commandLine);
    }

    public String executeCommandAndAwaitResponse(Duration timeout, String... commandLine) {
        return ExecUtil.executeCommandLineAndWaitResponse(timeout, commandLine);
    }

    /**
     * Sends a GET-HTTP request with the given request headers, and timeout in ms, and returns the result as a String
     * 
     * @param url Target URL
     * @param headers Header parameters for the request
     * @param timeout Time after the request will be canceled
     * @return Result as String
     */
    public String sendHttpGetRequest(String url, @Nullable Map<String, String> headers, @Nullable Duration timeout) {
        return sendHttpRequest("GET", url, headers, null, null, timeout);
    }

    /**
     * Sends a PUT-HTTP request with the given content, request headers, and timeout in ms, and returns the result as a
     * String
     * 
     * @param url Target URL
     * @param contentType @see javax.ws.rs.core.MediaType
     * @param content Request content
     * @param headers Header parameters for the request
     * @param timeout Time after the request will be canceled
     * @return Result as String
     */
    public String sendHttpPutRequest(String url, String contentType, byte @Nullable [] content,
            Map<String, String> headers, @Nullable Duration timeout) {
        return sendHttpRequest("PUT", url, headers, contentType, content, timeout);
    }

    /**
     * Sends a POST-HTTP request with the given content, request headers, and timeout in ms, and returns the result as a
     * String
     * <br/>
     * 
     * @param url Target URL
     * @param contentType @see javax.ws.rs.core.MediaType
     * @param content Request content
     * @param headers Header parameters for the request
     * @param timeout Time after the request will be canceled
     * @return Result as String
     */
    public String sendHttpPostRequest(String url, String contentType, byte @Nullable [] content,
            Map<String, String> headers, @Nullable Duration timeout) {
        return sendHttpRequest("POST", url, headers, contentType, content, timeout);
    }

    /**
     * Sends a DELETE-HTTP request with the given request headers, and timeout in ms, and returns the result as a String
     * 
     * @param url Target URL
     * @param headers Header parameters for the request
     * @param timeout Time after the request will be canceled
     * @return Result as String
     */
    public String sendHttpDeleteRequest(String url, Map<String, String> headers, @Nullable Duration timeout) {
        return sendHttpRequest("DELETE", url, headers, null, null, timeout);
    }

    private String sendHttpRequest(String method, String url, @Nullable Map<String, String> headers,
            @Nullable String contentType, byte @Nullable [] content, @Nullable Duration timeout) {
        try {
            return httpClient.send(method, url, headers, contentType, content, timeout);
        } catch (IOException | IllegalArgumentException e) {
            throw new JRuleRuntimeException("Error executing Http action", e);
        }
    }
}
