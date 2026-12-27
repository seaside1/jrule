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
package org.openhab.automation.jrule.internal.generator;

import java.util.Set;

import javax.lang.model.SourceVersion;

/**
 * The {@link JRuleJavaIdentifier} turns arbitrary names (e.g. {@code @ActionInput(name = "Device Id")}) into valid
 * Java identifiers for generated source code.
 *
 * @author Arne Seime - Initial contribution
 */
public final class JRuleJavaIdentifier {

    private static final String FALLBACK = "arg";

    private JRuleJavaIdentifier() {
    }

    /**
     * Converts the given name to a valid Java identifier that is not contained in {@code used}, and adds the result
     * to {@code used}. Names that already are valid identifiers are kept unchanged (unless taken). Other names are
     * converted to lowerCamelCase, e.g. "Device Id" becomes "deviceId".
     *
     * @param name the raw name, may be null
     * @param used identifiers already taken in the same scope; the returned identifier is added to it
     * @return a valid, unused Java identifier
     */
    public static String toIdentifier(String name, Set<String> used) {
        String base = name != null && SourceVersion.isName(name) && !name.contains(".") ? name : camelCase(name);
        if (SourceVersion.isKeyword(base)) {
            base = base + "_";
        }
        String candidate = base;
        int counter = 2;
        while (used.contains(candidate)) {
            candidate = base + counter++;
        }
        used.add(candidate);
        return candidate;
    }

    private static String camelCase(String name) {
        StringBuilder sb = new StringBuilder();
        boolean upperNext = false;
        if (name != null) {
            for (int i = 0; i < name.length(); i++) {
                char c = name.charAt(i);
                if (!Character.isJavaIdentifierPart(c) || Character.isIdentifierIgnorable(c)) {
                    upperNext = sb.length() > 0;
                } else if (sb.length() == 0) {
                    sb.append(Character.toLowerCase(c));
                } else if (upperNext) {
                    sb.append(Character.toUpperCase(c));
                    upperNext = false;
                } else {
                    sb.append(c);
                }
            }
        }
        if (sb.length() == 0) {
            return FALLBACK;
        }
        if (!Character.isJavaIdentifierStart(sb.charAt(0))) {
            sb.insert(0, FALLBACK);
        }
        return sb.toString();
    }
}
