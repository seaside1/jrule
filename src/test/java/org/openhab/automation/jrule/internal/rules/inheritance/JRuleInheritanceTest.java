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
package org.openhab.automation.jrule.internal.rules.inheritance;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.openhab.automation.jrule.internal.engine.JRuleEngine;
import org.openhab.automation.jrule.internal.rules.JRuleAbstractTest;
import org.openhab.automation.jrule.rules.event.JRuleEvent;
import org.openhab.automation.jrule.rules.event.JRuleItemEvent;
import org.openhab.core.events.Event;
import org.openhab.core.items.Item;
import org.openhab.core.items.ItemNotFoundException;
import org.openhab.core.items.events.ItemEventFactory;
import org.openhab.core.library.items.StringItem;
import org.openhab.core.library.types.StringType;

/**
 * The {@link JRuleInheritanceTest} tests that rules declared in superclasses are picked up by subclasses
 *
 * @author Arne Seime - Initial contribution
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class JRuleInheritanceTest extends JRuleAbstractTest {

    @BeforeEach
    public void initTestClass() throws ItemNotFoundException {
        Mockito.when(itemRegistry.getItem(Mockito.anyString()))
                .then((Answer<Item>) invocationOnMock -> new StringItem(invocationOnMock.getArgument(0)));
    }

    @Test
    public void testInheritedRuleIsTriggered() {
        JRuleSubclassRules rule = initRule(JRuleSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleAbstractBaseRules.ITEM_BASE, "1", "2")));
        verify(rule, times(1)).baseRule(Mockito.any(JRuleEvent.class));
    }

    @Test
    public void testSubclassRuleIsTriggered() {
        JRuleSubclassRules rule = initRule(JRuleSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleSubclassRules.ITEM_SUBCLASS, "1", "2")));
        verify(rule, times(1)).subclassRule(Mockito.any(JRuleEvent.class));
    }

    @Test
    public void testOverridingMethodReplacesInheritedTriggers() {
        JRuleSubclassRules rule = initRule(JRuleSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleAbstractBaseRules.ITEM_OVERRIDDEN, "1", "2")));
        verify(rule, never()).overriddenRule(Mockito.any(JRuleEvent.class));

        fireEvents(false, List.of(itemChangeEvent(JRuleSubclassRules.ITEM_OVERRIDING, "1", "2")));
        verify(rule, times(1)).overriddenRule(Mockito.any(JRuleEvent.class));
    }

    @Test
    public void testOverridingWithoutAnnotationRemovesRule() {
        JRuleSubclassRules rule = initRule(JRuleSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleAbstractBaseRules.ITEM_REMOVED, "1", "2")));
        verify(rule, never()).removedRule(Mockito.any(JRuleEvent.class));
    }

    @Test
    public void testMultipleSubclassesOfSameBaseClass() {
        // Constructing a rule registers it (disabled) with the engine, so create both before resetting the engine
        JRuleSubclassRules rule = Mockito.spy(JRuleSubclassRules.class);
        JRuleOtherSubclassRules otherRule = Mockito.spy(JRuleOtherSubclassRules.class);
        JRuleEngine.get().reset();
        JRuleEngine.get().add(rule, true);
        JRuleEngine.get().add(otherRule, true);

        fireEvents(false, List.of(itemChangeEvent(JRuleAbstractBaseRules.ITEM_BASE, "1", "2")));
        verify(rule, times(1)).baseRule(Mockito.any(JRuleEvent.class));
        verify(otherRule, times(1)).baseRule(Mockito.any(JRuleEvent.class));
    }

    @Test
    public void testRuleInPackagePrivateBaseClass() {
        JRulePackagePrivateSubclassRules rule = initRule(JRulePackagePrivateSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRulePackagePrivateBaseRules.ITEM_PACKAGE_PRIVATE_BASE, "1", "2")));
        verify(rule, times(1)).packagePrivateBaseRule(Mockito.any(JRuleEvent.class));
    }

    @Test
    public void testInheritedRuleFromGenericBaseClassIsTriggered() {
        JRuleGenericSubclassRules rule = initRule(JRuleGenericSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleGenericBaseRules.ITEM_GENERIC_BASE, "1", "2")));
        verify(rule, times(1)).genericBaseRule(Mockito.any(JRuleItemEvent.class));
    }

    @Test
    public void testOverridingGenericMethodReplacesInheritedTriggers() {
        JRuleGenericSubclassRules rule = initRule(JRuleGenericSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleGenericBaseRules.ITEM_GENERIC_OVERRIDDEN, "1", "2")));
        verify(rule, never()).genericOverriddenRule(Mockito.any(JRuleItemEvent.class));

        fireEvents(false, List.of(itemChangeEvent(JRuleGenericSubclassRules.ITEM_GENERIC_OVERRIDING, "1", "2")));
        verify(rule, times(1)).genericOverriddenRule(Mockito.any(JRuleItemEvent.class));
    }

    @Test
    public void testOverridingGenericMethodWithoutAnnotationRemovesRule() {
        JRuleGenericSubclassRules rule = initRule(JRuleGenericSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleGenericBaseRules.ITEM_GENERIC_REMOVED, "1", "2")));
        verify(rule, never()).genericRemovedRule(Mockito.any(JRuleItemEvent.class));
    }

    @Test
    public void testRuleInPackagePrivateGenericBaseClass() {
        JRulePackagePrivateGenericSubclassRules rule = initRule(JRulePackagePrivateGenericSubclassRules.class);
        fireEvents(false, List
                .of(itemChangeEvent(JRulePackagePrivateGenericBaseRules.ITEM_PACKAGE_PRIVATE_GENERIC_BASE, "1", "2")));
        verify(rule, times(1)).packagePrivateGenericBaseRule(Mockito.any(JRuleItemEvent.class));
    }

    @Test
    public void testStaticRuleIsTriggered() {
        JRuleStaticRules.STATIC_RULE_CALLS.set(0);
        initRule(JRuleStaticRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleStaticRules.ITEM_STATIC, "1", "2")));
        Assertions.assertEquals(1, JRuleStaticRules.STATIC_RULE_CALLS.get());
    }

    @Test
    public void testRulesAreNotInheritedFromConcreteSuperclass() {
        JRuleConcreteSubclassRules rule = initRule(JRuleConcreteSubclassRules.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleConcreteBaseRules.ITEM_CONCRETE_BASE, "1", "2")));
        verify(rule, never()).concreteBaseRule(Mockito.any(JRuleEvent.class));

        fireEvents(false, List.of(itemChangeEvent(JRuleConcreteSubclassRules.ITEM_CONCRETE_SUBCLASS, "1", "2")));
        verify(rule, times(1)).concreteSubclassRule(Mockito.any(JRuleEvent.class));
    }

    private Event itemChangeEvent(String item, String from, String to) {
        return ItemEventFactory.createStateChangedEvent(item, new StringType(to), new StringType(from), null, null);
    }
}
