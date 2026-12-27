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
package org.openhab.automation.jrule.internal.codegenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.openhab.automation.jrule.internal.generator.JRuleJavaIdentifier;

/**
 * The {@link JRuleJavaIdentifierTest}
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleJavaIdentifierTest {

    private static String convert(String name) {
        return JRuleJavaIdentifier.toIdentifier(name, new HashSet<>());
    }

    @Test
    public void testValidIdentifiersAreKept() {
        assertEquals("value", convert("value"));
        assertEquals("Value", convert("Value"));
        assertEquals("my_value2", convert("my_value2"));
        assertEquals("deviceID", convert("deviceID"));
    }

    @Test
    public void testInvalidCharactersAreCamelCased() {
        assertEquals("deviceId", convert("Device Id"));
        assertEquals("deviceId", convert("device-id"));
        assertEquals("deviceId", convert("  device   id  "));
        assertEquals("aBC", convert("a.b.c"));
        assertEquals("tempC", convert("temp (°C)"));
    }

    @Test
    public void testLeadingDigit() {
        assertEquals("arg1stValue", convert("1st value"));
        assertEquals("arg1", convert("1"));
    }

    @Test
    public void testKeywords() {
        assertEquals("class_", convert("class"));
        assertEquals("null_", convert("null"));
        assertEquals("true_", convert("true"));
        assertEquals("aB", convert("a b"));
    }

    @Test
    public void testEmpty() {
        assertEquals("arg", convert(null));
        assertEquals("arg", convert(""));
        assertEquals("arg", convert(" - "));
    }

    @Test
    public void testDuplicates() {
        Set<String> used = new HashSet<>(Set.of("context"));
        assertEquals("context2", JRuleJavaIdentifier.toIdentifier("context", used));
        assertEquals("deviceId", JRuleJavaIdentifier.toIdentifier("Device Id", used));
        assertEquals("deviceId2", JRuleJavaIdentifier.toIdentifier("device-id", used));
        assertEquals("deviceId3", JRuleJavaIdentifier.toIdentifier("deviceId", used));
        assertEquals("arg", JRuleJavaIdentifier.toIdentifier("", used));
        assertEquals("arg2", JRuleJavaIdentifier.toIdentifier(null, used));
    }
}
