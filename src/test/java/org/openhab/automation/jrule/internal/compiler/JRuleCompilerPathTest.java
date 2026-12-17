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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openhab.automation.jrule.internal.JRuleConfig;

/**
 * Path handling in {@link JRuleCompiler} that must not depend on the platform (issue #207).
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleCompilerPathTest {

    @TempDir
    Path tempDir;

    private final JRuleCompiler compiler = new JRuleCompiler(new JRuleConfig(Map.of()));

    private String oldKarafHomeUri;
    private String oldKarafDefaultRepository;

    @BeforeEach
    public void saveProperties() {
        oldKarafHomeUri = System.getProperty(JRuleCompiler.PROPERTY_KARAF_HOME_URI);
        oldKarafDefaultRepository = System.getProperty(JRuleCompiler.PROPERTY_KARAF_DEFAULT_REPOSITORY);
    }

    @AfterEach
    public void restoreProperties() {
        restore(JRuleCompiler.PROPERTY_KARAF_HOME_URI, oldKarafHomeUri);
        restore(JRuleCompiler.PROPERTY_KARAF_DEFAULT_REPOSITORY, oldKarafDefaultRepository);
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    @Test
    public void testRelativePathToFullClassname() {
        assertEquals("org.x.Foo", JRuleCompiler.relativePathToFullClassname("org/x/Foo.class"));
        assertEquals("org.x.Foo", JRuleCompiler.relativePathToFullClassname("/org/x/Foo.class"));
        assertEquals("org.x.Foo", JRuleCompiler.relativePathToFullClassname("org\\x\\Foo.class"));
        assertEquals("org.x.Foo", JRuleCompiler.relativePathToFullClassname("\\org\\x\\Foo.class"));
        assertEquals("org.x.Foo$Inner", JRuleCompiler.relativePathToFullClassname("org/x/Foo$Inner.class"));
    }

    @Test
    public void testLoadClassesFromFolderWithSpaces() throws IOException {
        Path root = Files.createDirectories(tempDir.resolve("Program Files").resolve("class dir"));
        Files.createDirectories(root.resolve("org").resolve("x").resolve("sub"));
        Files.write(root.resolve("org").resolve("x").resolve("Foo.class"), new byte[0]);
        Files.write(root.resolve("org").resolve("x").resolve("sub").resolve("Bar.class"), new byte[0]);
        Files.write(root.resolve("org").resolve("x").resolve("Foo.java"), new byte[0]);
        Files.createDirectories(root.resolve("com"));
        Files.write(root.resolve("com").resolve("Other.class"), new byte[0]);

        RecordingClassLoader classLoader = new RecordingClassLoader();
        compiler.loadClassesFromFolder(classLoader, root.toFile(), "org.x", false);

        assertEquals(List.of("org.x.Foo", "org.x.sub.Bar"), classLoader.requested.stream().sorted().toList());
    }

    @Test
    public void testGetOpenHABJarFromKarafHomeUriWithSpaces() throws IOException {
        Path karafHome = Files.createDirectories(tempDir.resolve("Program Files").resolve("openhab"));
        Path jar = Files.createDirectories(karafHome.resolve("system").resolve("org").resolve("openhab"))
                .resolve("org.openhab.core-5.0.0.jar");
        Files.write(jar, new byte[0]);
        // Karaf sets karaf.home.uri to the escaped URI of the home folder, e.g. file:/C:/Program%20Files/openhab/
        String karafHomeUri = karafHome.toUri().toString();
        assertTrue(karafHomeUri.contains("%20"));
        System.setProperty(JRuleCompiler.PROPERTY_KARAF_HOME_URI, karafHomeUri);
        System.setProperty(JRuleCompiler.PROPERTY_KARAF_DEFAULT_REPOSITORY, "system");

        assertEquals(Optional.of(jar.toFile().getAbsolutePath()), compiler.getOpenHABJar("org.openhab.core-"));
    }

    @Test
    public void testGetOpenHABJarWithoutKarafProperties() {
        System.clearProperty(JRuleCompiler.PROPERTY_KARAF_HOME_URI);
        System.setProperty(JRuleCompiler.PROPERTY_KARAF_DEFAULT_REPOSITORY, "system");

        assertEquals(Optional.empty(), compiler.getOpenHABJar("org.openhab.core-"));
    }

    private static class RecordingClassLoader extends ClassLoader {
        final List<String> requested = new ArrayList<>();

        RecordingClassLoader() {
            super(null);
        }

        @Override
        public Class<?> loadClass(String name) throws ClassNotFoundException {
            requested.add(name);
            throw new ClassNotFoundException(name);
        }
    }
}
