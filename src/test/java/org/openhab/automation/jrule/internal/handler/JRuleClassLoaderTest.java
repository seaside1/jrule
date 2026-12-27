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

import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link JRuleHandler.JRuleClassLoader} must find class files in folders whose URL is escaped, such as a folder with
 * a space in its name (issue #207).
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleClassLoaderTest {

    @TempDir
    Path tempDir;

    public static class Sample {
    }

    @Test
    public void testLoadsClassFromFolderWithSpaces() throws Exception {
        Path classesDir = Files.createDirectories(tempDir.resolve("Program Files").resolve("classes"));
        String className = Sample.class.getName();
        Path classFile = classesDir.resolve(className.replace('.', '/') + ".class");
        Files.createDirectories(classFile.getParent());
        try (InputStream in = Sample.class.getResourceAsStream("/" + className.replace('.', '/') + ".class")) {
            Files.copy(in, classFile);
        }
        URL classesUrl = classesDir.toUri().toURL();

        try (JRuleHandler.JRuleClassLoader loader = new JRuleHandler.JRuleClassLoader(new URL[] { classesUrl },
                getClass().getClassLoader())) {
            Class<?> loaded = loader.loadClass(className);
            // Loaded by the JRule class loader from the folder, not handed over by the parent
            assertSame(loader, loaded.getClassLoader());
        }
    }
}
