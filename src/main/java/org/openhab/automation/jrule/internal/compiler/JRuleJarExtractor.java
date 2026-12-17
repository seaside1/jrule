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
package org.openhab.automation.jrule.internal.compiler;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.security.CodeSource;

import org.openhab.automation.jrule.internal.JRuleLog;
import org.openhab.automation.jrule.rules.JRule;
import org.openhab.core.types.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies the JRule and openHAB core bundle jars to the JRule jar folder, so they can be put on the rule compile
 * classpath.
 *
 * @author Joseph (Seaside) Hagberg - Initial contribution
 */
public class JRuleJarExtractor {

    private final static int BUFFER_SIZE = 4096;
    private static final Logger logger = LoggerFactory.getLogger(JRuleJarExtractor.class);
    private static final String LOG_NAME_JAR = "JRuleJar";

    public void extractJRuleJar(String jarFilePath) {
        extractJar(JRule.class, jarFilePath);
    }

    public void extractOpenhabCoreJar(String jarFilePath) {
        extractJar(State.class, jarFilePath);
    }

    /**
     * Copies the jar that the class was loaded from.
     */
    void extractJar(Class<?> clazz, String jarFilePath) {
        copyJarToFolder(getCodeLocation(clazz), jarFilePath);
    }

    /**
     * Returns the location the class was loaded from, as a URL that opens the original file.
     * <p>
     * In Felix the code source URL carries the bundle location (file:..., mvn:...) but uses a stream handler of the
     * framework that cannot be read as a plain file, so the URL is parsed again from its string form, which picks
     * the default handler for its protocol. This is not done through toURI(): that throws for locations that are not
     * valid URIs, such as Windows paths with spaces or backslashes (issue #207).
     */
    private static URL getCodeLocation(Class<?> clazz) {
        CodeSource codeSource = clazz.getProtectionDomain().getCodeSource();
        URL location = codeSource == null ? null : codeSource.getLocation();
        if (location == null) {
            return null;
        }
        try {
            @SuppressWarnings("deprecation")
            URL reparsed = new URL(location.toExternalForm());
            return reparsed;
        } catch (MalformedURLException e) {
            JRuleLog.warn(logger, LOG_NAME_JAR, "Cannot parse code source location: {}: {}", location, e.toString());
            return null;
        }
    }

    void copyJarToFolder(URL jarUrl, String jarFilePath) {
        if (jarUrl == null) {
            JRuleLog.warn(logger, LOG_NAME_JAR, "Cannot find location of jar to write to: {}", jarFilePath);
            return;
        }
        JRuleLog.info(logger, LOG_NAME_JAR, "Extracting jar: {} to: {}", jarUrl, jarFilePath);
        try {
            copyFile(jarUrl, jarFilePath);
        } catch (IOException x) {
            JRuleLog.error(logger, LOG_NAME_JAR, x, "Failed to write jar: {} to: {}", jarUrl, jarFilePath);
        }
    }

    private void copyFile(URL source, String destFileName) throws IOException {
        final File destFile = new File(destFileName);
        final File destDirectory = destFile.getParentFile();
        if (destDirectory != null) {
            destDirectory.mkdirs();
        }
        try (InputStream in = source.openStream(); OutputStream out = new FileOutputStream(destFile)) {
            writeStream(in, out);
        }
    }

    private void writeStream(InputStream in, OutputStream out) throws IOException {
        final byte[] bytes = new byte[BUFFER_SIZE];
        for (;;) {
            int length = in.read(bytes);
            if (length == -1) {
                return;
            }
            out.write(bytes, 0, length);
        }
    }
}
