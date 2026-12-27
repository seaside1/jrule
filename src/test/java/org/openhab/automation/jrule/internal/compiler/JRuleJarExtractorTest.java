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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.SecureClassLoader;
import java.security.cert.Certificate;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link JRuleJarExtractor}: jar locations with spaces must work (issue #207).
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleJarExtractorTest {

    @TempDir
    Path tempDir;

    private final JRuleJarExtractor extractor = new JRuleJarExtractor();

    @Test
    public void testCopyJarFromLocationWithSpaces() throws IOException {
        byte[] content = new byte[10000];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) i;
        }
        Path source = Files.createDirectories(tempDir.resolve("Program Files").resolve("openhab"))
                .resolve("org.openhab.core-5.0.0.jar");
        Files.write(source, content);
        Path target = tempDir.resolve("conf dir").resolve("automation").resolve("jrule").resolve("jar")
                .resolve("openhab-core.jar");

        URL sourceUrl = source.toUri().toURL();
        extractor.copyJarToFolder(sourceUrl, target.toString());

        assertTrue(Files.exists(target));
        assertArrayEquals(content, Files.readAllBytes(target));
    }

    @Test
    public void testCopyJarFromUnescapedLocation() throws Exception {
        // A code source URL with a raw space is not a valid URI: toURI() throws URISyntaxException on it, which is
        // what made the extraction fail on Windows
        Path source = Files.createDirectories(tempDir.resolve("Program Files")).resolve("jrule.jar");
        Files.write(source, new byte[] { 1, 2, 3 });
        @SuppressWarnings("deprecation")
        URL sourceUrl = new URL("file:" + source.toAbsolutePath());
        Path target = tempDir.resolve("out dir").resolve("jrule.jar");

        extractor.copyJarToFolder(sourceUrl, target.toString());

        assertArrayEquals(new byte[] { 1, 2, 3 }, Files.readAllBytes(target));
    }

    public static class Sample {
    }

    @Test
    public void testExtractJarOfClassLoadedFromLocationWithSpaces() throws Exception {
        // Felix can hand out a code source URL that is not a valid URI, such as one with a raw space
        String entryName = Sample.class.getName().replace('.', '/') + ".class";
        Path jar = Files.createDirectories(tempDir.resolve("Program Files")).resolve("sample.jar");
        try (InputStream in = Sample.class.getResourceAsStream("/" + entryName);
                JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry(entryName));
            in.transferTo(out);
            out.closeEntry();
        }
        @SuppressWarnings("deprecation")
        URL unescapedJarUrl = new URL("file:" + jar.toAbsolutePath());
        Path target = tempDir.resolve("out dir").resolve("sample.jar");

        try (URLClassLoader loader = new URLClassLoader(new URL[] { unescapedJarUrl },
                ClassLoader.getPlatformClassLoader())) {
            Class<?> sampleClass = loader.loadClass(Sample.class.getName());
            assertEquals(unescapedJarUrl, sampleClass.getProtectionDomain().getCodeSource().getLocation());

            extractor.extractJar(sampleClass, target.toString());
        }

        assertArrayEquals(Files.readAllBytes(jar), Files.readAllBytes(target));
    }

    /**
     * Like Felix: the code source URL holds the bundle location, but its stream handler does not open that file.
     */
    @Test
    public void testExtractJarWhenCodeSourceHandlerCannotBeRead() throws Exception {
        Path jar = Files.createDirectories(tempDir.resolve("Program Files").resolve("addons")).resolve("bundle.jar");
        Files.write(jar, new byte[] { 4, 5, 6 });
        URLStreamHandler frameworkHandler = new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL u) throws IOException {
                throw new IOException("framework handler can not be used");
            }
        };
        @SuppressWarnings("deprecation")
        URL bundleLocation = new URL(null, "file:" + jar.toAbsolutePath(), frameworkHandler);

        String className = Sample.class.getName();
        byte[] classBytes;
        try (InputStream in = Sample.class.getResourceAsStream("/" + className.replace('.', '/') + ".class")) {
            classBytes = in.readAllBytes();
        }
        Class<?> bundleClass = new SecureClassLoader(ClassLoader.getPlatformClassLoader()) {
            Class<?> define() {
                return defineClass(className, classBytes, 0, classBytes.length,
                        new CodeSource(bundleLocation, (Certificate[]) null));
            }
        }.define();
        Path target = tempDir.resolve("out dir").resolve("bundle.jar");

        extractor.extractJar(bundleClass, target.toString());

        assertArrayEquals(new byte[] { 4, 5, 6 }, Files.readAllBytes(target));
    }

    @Test
    public void testExtractJRuleJar() {
        // In a test the code source of JRule is the target/classes folder, which cannot be copied: this must only
        // log, not throw
        Path target = tempDir.resolve("jrule.jar");
        extractor.extractJRuleJar(target.toString());
    }

    @Test
    public void testMissingLocationIsSkipped() {
        Path target = tempDir.resolve("missing.jar");
        extractor.copyJarToFolder(null, target.toString());
        assertFalse(Files.exists(target));
    }
}
