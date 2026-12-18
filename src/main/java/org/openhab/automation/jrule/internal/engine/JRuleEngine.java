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
package org.openhab.automation.jrule.internal.engine;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.TypeVariable;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.openhab.automation.jrule.exception.JRuleItemNotFoundException;
import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.automation.jrule.internal.JRuleConfig;
import org.openhab.automation.jrule.internal.JRuleLog;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleChannelExecutionContext;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleExecutionContext;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleItemExecutionContext;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleThingExecutionContext;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleTimedExecutionContext;
import org.openhab.automation.jrule.internal.engine.timer.JRuleTimerExecutor;
import org.openhab.automation.jrule.internal.events.JRuleEventSubscriber;
import org.openhab.automation.jrule.internal.handler.JRuleTimerHandler;
import org.openhab.automation.jrule.internal.module.JRuleModuleEntry;
import org.openhab.automation.jrule.internal.module.JRuleRuleProvider;
import org.openhab.automation.jrule.rules.JRule;
import org.openhab.automation.jrule.rules.JRuleCondition;
import org.openhab.automation.jrule.rules.JRuleDebounce;
import org.openhab.automation.jrule.rules.JRuleDelayed;
import org.openhab.automation.jrule.rules.JRuleLogName;
import org.openhab.automation.jrule.rules.JRuleMemberOf;
import org.openhab.automation.jrule.rules.JRuleName;
import org.openhab.automation.jrule.rules.JRulePrecondition;
import org.openhab.automation.jrule.rules.JRuleTag;
import org.openhab.automation.jrule.rules.JRuleWhenChannelTrigger;
import org.openhab.automation.jrule.rules.JRuleWhenCronTrigger;
import org.openhab.automation.jrule.rules.JRuleWhenItemChange;
import org.openhab.automation.jrule.rules.JRuleWhenItemReceivedCommand;
import org.openhab.automation.jrule.rules.JRuleWhenItemReceivedUpdate;
import org.openhab.automation.jrule.rules.JRuleWhenThingTrigger;
import org.openhab.automation.jrule.rules.JRuleWhenTimeTrigger;
import org.openhab.automation.jrule.rules.event.JRuleEvent;
import org.openhab.automation.jrule.things.JRuleThingStatus;
import org.openhab.core.events.AbstractEvent;
import org.openhab.core.items.GroupItem;
import org.openhab.core.items.Item;
import org.openhab.core.items.ItemNotFoundException;
import org.openhab.core.items.ItemRegistry;
import org.openhab.core.items.events.ItemEvent;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.persistence.PersistenceServiceRegistry;
import org.openhab.core.scheduler.CronScheduler;
import org.openhab.core.types.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * The {@link JRuleEngine}
 *
 * @author Joseph (Seaside) Hagberg - Initial Contribution
 * @author Robert Delbrück - Refactoring
 */
public class JRuleEngine implements PropertyChangeListener {
    public static final String MDC_KEY_TIMER = "timer";
    public static final String[] EMPTY_LOG_TAGS = new String[0];
    private static final int AWAIT_TERMINATION_THREAD_SECONDS = 2;
    private final List<JRuleExecutionContext> contextList = new CopyOnWriteArrayList<>();
    private final JRuleTimerExecutor timerExecutor = new JRuleTimerExecutor(this);
    public static final String MDC_KEY_RULE = "rule";
    protected ThreadPoolExecutor ruleExecutorService;
    protected JRuleConfig config;
    private final Logger logger = LoggerFactory.getLogger(JRuleEngine.class);
    protected ItemRegistry itemRegistry;
    protected JRuleLoadingStatistics ruleLoadingStatistics;
    private static final JRuleEngine INSTANCE = new JRuleEngine();

    JRuleRuleProvider ruleProvider;
    private PersistenceServiceRegistry persistenceServiceRegistry;

    public static JRuleEngine get() {
        return INSTANCE;
    }

    private JRuleEngine() {
        this.ruleLoadingStatistics = new JRuleLoadingStatistics(null);
    }

    public void add(JRule jRule, boolean enableRule) {
        logDebug("Adding rule: {}, enabled: {}", jRule, enableRule);
        ruleLoadingStatistics.addRuleClass();
        findRuleMethods(jRule.getClass()).forEach(method -> this.add(method, jRule, enableRule));
    }

    /**
     * Find all rule methods (annotated with {@link JRuleName}) declared in the given rule class or any of its
     * superclasses below {@link JRule}. Method annotations are not inherited in Java, so if a subclass overrides a
     * method only the annotations on the overriding method count: overriding a rule method without
     * {@link JRuleName} removes that rule from the subclass.
     * <p>
     * Rules are only inherited from abstract superclasses. A concrete superclass is a rule class of its own and
     * registers its rules itself (including the ones it inherits), so a subclass of it does not register them again.
     */
    List<Method> findRuleMethods(Class<?> ruleClass) {
        Map<String, Method> mostSpecific = new LinkedHashMap<>();
        Set<Class<?>> inheritFrom = new HashSet<>();
        boolean onlyAbstractSoFar = true;
        for (Class<?> current = ruleClass; current != null && JRule.class.isAssignableFrom(current)
                && current != JRule.class; current = current.getSuperclass()) {
            if (current != ruleClass && !Modifier.isAbstract(current.getModifiers())) {
                onlyAbstractSoFar = false;
            }
            if (onlyAbstractSoFar) {
                inheritFrom.add(current);
            }
            Method[] declaredMethods = current.getDeclaredMethods();
            // Real methods before bridges, so a bridge never takes the signature of a method declared in the same class
            for (Method method : declaredMethods) {
                // Static rule methods are only registered on the class that declares them, as before inheritance
                if (method.isSynthetic() || (Modifier.isStatic(method.getModifiers()) && current != ruleClass)
                        || method.getName().startsWith("lambda$")) {
                    continue;
                }
                putMostSpecific(mostSpecific, signature(method), method);
            }
            // An override of a generic superclass method has a different erased signature than the method it
            // overrides; only its bridge has the superclass signature, so the bridge must hide the superclass method
            for (Method method : declaredMethods) {
                if (method.isBridge() && !Modifier.isStatic(method.getModifiers())
                        && bridgesGenericOverride(current, method)) {
                    putMostSpecific(mostSpecific, signature(method), method);
                }
            }
        }
        return mostSpecific.values().stream()
                .filter(method -> !method.isBridge() && method.isAnnotationPresent(JRuleName.class))
                .filter(method -> inheritFrom.contains(method.getDeclaringClass())).collect(Collectors.toList());
    }

    private void putMostSpecific(Map<String, Method> mostSpecific, String signature, Method method) {
        Method existing = mostSpecific.putIfAbsent(signature, method);
        if (existing != null && method.isAnnotationPresent(JRuleName.class)
                && !existing.isAnnotationPresent(JRuleName.class)) {
            logDebug("Rule method {} of class {} is removed by an override without @JRuleName in class {}",
                    method.getName(), method.getDeclaringClass().getName(), existing.getDeclaringClass().getName());
        }
    }

    private static String signature(Method method) {
        // Private and static methods are not overridden, so they must not hide a superclass method of the same
        // signature
        String signature = method.getName() + Arrays.toString(method.getParameterTypes());
        return Modifier.isPrivate(method.getModifiers()) || Modifier.isStatic(method.getModifiers())
                ? method.getDeclaringClass().getName() + "#" + signature
                : signature;
    }

    /**
     * Tells a bridge generated for an override of a generic superclass method apart from a visibility bridge, which
     * javac generates when a public class inherits a public method from a non-public superclass. A visibility bridge
     * does not override anything, so it must not hide the superclass method. A generic override bridge always
     * comes with the overriding method in the same class, with the same name and narrower parameter types.
     */
    private static boolean bridgesGenericOverride(Class<?> declaringClass, Method bridge) {
        boolean hasNarrowerOverride = Arrays.stream(declaringClass.getDeclaredMethods())
                .anyMatch(method -> !method.isBridge() && !Modifier.isStatic(method.getModifiers())
                        && method.getName().equals(bridge.getName())
                        && isNarrowerParameterList(method.getParameterTypes(), bridge.getParameterTypes()));
        if (!hasNarrowerOverride) {
            return false;
        }
        for (Class<?> current = declaringClass.getSuperclass(); current != null; current = current.getSuperclass()) {
            for (Method overridden : current.getDeclaredMethods()) {
                if (!overridden.isBridge() && overridden.getName().equals(bridge.getName())
                        && Arrays.equals(overridden.getParameterTypes(), bridge.getParameterTypes())) {
                    return Arrays.stream(overridden.getGenericParameterTypes())
                            .anyMatch(type -> type instanceof TypeVariable || type instanceof GenericArrayType);
                }
            }
        }
        return false;
    }

    private static boolean isNarrowerParameterList(Class<?>[] parameterTypes, Class<?>[] bridgeParameterTypes) {
        if (parameterTypes.length != bridgeParameterTypes.length
                || Arrays.equals(parameterTypes, bridgeParameterTypes)) {
            return false;
        }
        for (int i = 0; i < parameterTypes.length; i++) {
            if (!bridgeParameterTypes[i].isAssignableFrom(parameterTypes[i])) {
                return false;
            }
        }
        return true;
    }

    public void addDynamicWhenReceivedCommand(Method method, JRule jRule, String ruleName, List<String> items) {
        JRuleBuilder jRuleBuilder = createJRuleBuilder(ruleName, jRule, method);
        for (String itemName : items) {
            jRuleBuilder.whenItemReceivedCommand(itemName, JRuleMemberOf.None, null, null);
            logInfo("Adding Dynamic Rule Name: {} item: {}", ruleName, itemName);
        }
        jRuleBuilder.build();
        ruleLoadingStatistics.addRuleClass();
    }

    private void add(Method method, JRule jRule, boolean enableRule) {
        logDebug("Adding rule method: {}", method.getName());

        // Check if method is public, else execution will fail at runtime
        boolean isPublic = (method.getModifiers() & Modifier.PUBLIC) != 0;
        if (!isPublic) {
            logWarn("Skipping non-public method {} on class {}", method.getName(), jRule.getClass().getName());
            return;
        }
        // A public rule method declared in a non-public (e.g. package-private abstract) superclass cannot be invoked
        // reflectively from the engine without making it accessible
        if (!Modifier.isPublic(method.getDeclaringClass().getModifiers()) && !method.trySetAccessible()) {
            logWarn("Skipping method {} on class {}: declared in non-public class {} and cannot be made accessible",
                    method.getName(), jRule.getClass().getName(), method.getDeclaringClass().getName());
            return;
        }
        // Check if method has none or a single parameter
        if (method.getParameterCount() > 1) {
            logWarn("Skipping method {} on class {}. Rule methods should have none or a single parameter",
                    method.getName(), jRule.getClass().getName());
            return;
        }

        String jRuleName = Optional.ofNullable(method.getDeclaredAnnotation(JRuleName.class).value())
                .filter(n -> !StringUtils.isBlank(n)).orElse(method.getName());
        final String logName = Optional.ofNullable(method.getDeclaredAnnotation(JRuleLogName.class))
                .map(JRuleLogName::value).filter(n -> !StringUtils.isBlank(n)).orElse(jRuleName);

        JRuleBuilder jRuleBuilder = createJRuleBuilder(jRuleName, jRule, method).logName(logName);

        ruleLoadingStatistics.addRuleMethod();

        Arrays.stream(method.getAnnotationsByType(JRulePrecondition.class)).forEach(jRulePrecondition -> {
            JRuleBuilder.Condition condition = createConditionFromJRuleCondition(jRulePrecondition.condition());
            jRuleBuilder.preCondition(jRulePrecondition.item(), condition);
        });

        final String[] loggingTags = Optional.ofNullable(method.getDeclaredAnnotation(JRuleTag.class))
                .map(JRuleTag::value).orElse(EMPTY_LOG_TAGS);
        jRuleBuilder.loggingTags(loggingTags);

        Duration timedLock = Optional.ofNullable(method.getDeclaredAnnotation(JRuleDebounce.class))
                .filter(jRuleDebounce -> jRuleDebounce.value() > 0)
                .map(jRuleDebounce -> Duration.of(jRuleDebounce.value(), jRuleDebounce.unit())).orElse(null);

        Duration delayed = Optional.ofNullable(method.getAnnotation(JRuleDelayed.class))
                .filter(jRuleDelayed -> jRuleDelayed.value() > 0)
                .map(jRuleDebounce -> Duration.of(jRuleDebounce.value(), jRuleDebounce.unit())).orElse(null);

        jRuleBuilder.enableRule(enableRule);
        jRuleBuilder.timedLock(timedLock);
        jRuleBuilder.delayed(delayed);

        Arrays.stream(method.getAnnotationsByType(JRuleWhenItemReceivedUpdate.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenItemReceivedUpdate(jRuleWhen.item(), jRuleWhen.memberOf(),
                        Optional.of(jRuleWhen.state()).filter(StringUtils::isNotEmpty).orElse(null),
                        createConditionFromJRuleCondition(jRuleWhen.condition())));

        Arrays.stream(method.getAnnotationsByType(JRuleWhenItemReceivedCommand.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenItemReceivedCommand(jRuleWhen.item(), jRuleWhen.memberOf(),
                        Optional.of(jRuleWhen.command()).filter(StringUtils::isNotEmpty).orElse(null),
                        createConditionFromJRuleCondition(jRuleWhen.condition())));

        Arrays.stream(method.getAnnotationsByType(JRuleWhenItemChange.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenItemChange(jRuleWhen.item(), jRuleWhen.memberOf(),
                        Optional.of(jRuleWhen.from()).filter(StringUtils::isNotEmpty).orElse(null),
                        Optional.of(jRuleWhen.to()).filter(StringUtils::isNotEmpty).orElse(null),
                        createConditionFromJRuleCondition(jRuleWhen.previousCondition()),
                        createConditionFromJRuleCondition(jRuleWhen.condition())));

        Arrays.stream(method.getAnnotationsByType(JRuleWhenChannelTrigger.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenChannelTrigger(jRuleWhen.channel(),
                        Optional.of(jRuleWhen.event()).filter(StringUtils::isNotEmpty).orElse(null)));

        Arrays.stream(method.getAnnotationsByType(JRuleWhenCronTrigger.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenCronTrigger(jRuleWhen.cron()));

        Arrays.stream(method.getAnnotationsByType(JRuleWhenTimeTrigger.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenTimeTrigger(
                        Optional.of(jRuleWhen.hours()).filter(i -> i != -1).orElse(null),
                        Optional.of(jRuleWhen.minutes()).filter(i -> i != -1).orElse(null),
                        Optional.of(jRuleWhen.seconds()).filter(i -> i != -1).orElse(null)));

        Arrays.stream(method.getAnnotationsByType(JRuleWhenThingTrigger.class))
                .forEach(jRuleWhen -> jRuleBuilder.whenThingTrigger(
                        Optional.of(jRuleWhen.thing()).filter(StringUtils::isNotEmpty).filter(s -> !s.equals("*"))
                                .orElse(null),
                        Optional.of(jRuleWhen.from()).filter(s -> s != JRuleThingStatus.THING_UNKNOWN).orElse(null),
                        Optional.of(jRuleWhen.to()).filter(s -> s != JRuleThingStatus.THING_UNKNOWN).orElse(null)));

        // Check if rule was actually activated, i.e. if triggers are present
        if (!jRuleBuilder.build()) {
            logWarn("Skipping rule method {} on class {} with no JRuleWhenXXX annotation triggers", method.getName(),
                    jRule.getClass().getName());
        }
    }

    boolean addToContext(JRuleExecutionContext context, boolean enableRule) {
        logDebug("add to context: {}", context);
        context.setEnabled(enableRule);
        if (context instanceof JRuleTimedExecutionContext) {
            timerExecutor.add(context);
        } else {
            contextList.add(context);
        }

        return true;
    }

    public void fire(AbstractEvent event) {
        JRuleItemExecutionContext.JRuleAdditionalItemCheckData additionalCheckData = getAdditionalCheckData(event);

        List<JRuleExecutionContext> matchingExecutionContexts = contextList.stream()
                .filter(context -> context.match(event, additionalCheckData)).filter(this::matchPrecondition)
                .filter(distinctByKey(JRuleExecutionContext::getUid)).toList();
        matchingExecutionContexts.forEach(context -> invokeRule(context, context.createJRuleEvent(event)));
    }

    public static <T> Predicate<T> distinctByKey(Function<? super T, ?> keyExtractor) {
        Map<Object, Boolean> seen = new ConcurrentHashMap<>();
        return t -> seen.putIfAbsent(keyExtractor.apply(t), Boolean.TRUE) == null;
    }

    private JRuleItemExecutionContext.JRuleAdditionalItemCheckData getAdditionalCheckData(AbstractEvent event) {
        return Optional.ofNullable(event instanceof ItemEvent ? ((ItemEvent) event).getItemName() : null).map(s -> {
            try {
                return itemRegistry.getItem(s);
            } catch (ItemNotFoundException e) {
                throw new IllegalStateException("this can never occur", e);
            }
        }).map(item -> new JRuleItemExecutionContext.JRuleAdditionalItemCheckData(item.getType().equals(GroupItem.TYPE),
                item.getGroupNames()))
                .orElse(new JRuleItemExecutionContext.JRuleAdditionalItemCheckData(false, List.of()));
    }

    private Item getItem(String name) {
        try {
            return itemRegistry.getItem(name);
        } catch (ItemNotFoundException e) {
            throw new JRuleRuntimeException(String.format("cannot find item: %s", name), e);
        }
    }

    public boolean matchPrecondition(JRuleExecutionContext jRuleExecutionContext) {
        return jRuleExecutionContext.getPreconditionContextList().stream().allMatch(context -> {
            final Item item;
            try {
                item = itemRegistry.getItem(context.getItem());
            } catch (ItemNotFoundException e) {
                throw new JRuleItemNotFoundException("Cannot find item for precondition", e);
            }

            final State state = item.getState();
            final String stateAsString = state.toString();

            if (context.getEq().isPresent() && context.getEq().filter(stateAsString::equals).isEmpty()) {
                logDebug("precondition mismatch: {} = {}", stateAsString, context.getEq().get());
                return false;
            }
            if (context.getNeq().isPresent() && context.getNeq().filter(ref -> !stateAsString.equals(ref)).isEmpty()) {
                logDebug("precondition mismatch: {} != {}", stateAsString, context.getNeq().get());
                return false;
            }

            // lt/lte/gt/gte only match numeric states (DecimalType incl. PercentType, QuantityType); UNDEF/NULL or
            // other non-numeric states never match
            final Double numericState = (state instanceof DecimalType || state instanceof QuantityType)
                    ? ((Number) state).doubleValue()
                    : null;

            if (context.getLt().isPresent()
                    && (numericState == null || context.getLt().filter(ref -> numericState < ref).isEmpty())) {
                logDebug("precondition mismatch: {} < {}", stateAsString, context.getLt().get());
                return false;
            }
            if (context.getLte().isPresent()
                    && (numericState == null || context.getLte().filter(ref -> numericState <= ref).isEmpty())) {
                logDebug("precondition mismatch: {} <= {}", stateAsString, context.getLte().get());
                return false;
            }
            if (context.getGt().isPresent()
                    && (numericState == null || context.getGt().filter(ref -> numericState > ref).isEmpty())) {
                logDebug("precondition mismatch: {} > {}", stateAsString, context.getGt().get());
                return false;
            }
            if (context.getGte().isPresent()
                    && (numericState == null || context.getGte().filter(ref -> numericState >= ref).isEmpty())) {
                logDebug("precondition mismatch: {} >= {}", stateAsString, context.getGte().get());
                return false;
            }

            logDebug("precondition match: {} matches {}", stateAsString, context);
            return true;
        });
    }

    @Override
    public void propertyChange(PropertyChangeEvent evt) {
        if (evt.getPropertyName().equals(JRuleEventSubscriber.PROPERTY_ITEM_EVENT)
                || evt.getPropertyName().equals(JRuleEventSubscriber.PROPERTY_CHANNEL_EVENT)
                || evt.getPropertyName().equals(JRuleEventSubscriber.PROPERTY_THING_STATUS_EVENT)) {
            fire((AbstractEvent) evt.getNewValue());
        }
    }

    public void dispose() {
        if (config.isExecutorsEnabled()) {
            ruleExecutorService.shutdownNow();
            try {
                ruleExecutorService.awaitTermination(AWAIT_TERMINATION_THREAD_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                logWarn("Not all rules ran to completion before rule engine shutdown", e);
            }
        }
    }

    public synchronized void reset() {
        contextList.clear();
        timerExecutor.clear();

        ruleLoadingStatistics = new JRuleLoadingStatistics(ruleLoadingStatistics);
        ruleProvider.reset();
    }

    public boolean watchingForItem(String itemName) {
        if (itemRegistry == null) {
            // JRuleEngine not completely initialized
            return false;
        }
        List<String> parentGroups = Optional.of(itemName).map(this::getItem).map(Item::getGroupNames).orElse(List.of());

        boolean b = this.contextList.stream().filter(context -> context instanceof JRuleItemExecutionContext)
                .map(context -> ((JRuleItemExecutionContext) context))
                .anyMatch(context -> (context.getItemName().equals(itemName)
                        && context.getMemberOf() == JRuleMemberOf.None)
                        || (parentGroups.contains(context.getItemName())
                                && context.getMemberOf() != JRuleMemberOf.None));
        logDebug("watching for item: '{}'? -> {}", itemName, b);
        return b;
    }

    public boolean watchingForChannel(String channel) {
        boolean b = this.contextList.stream().filter(context -> context instanceof JRuleChannelExecutionContext)
                .map(context -> ((JRuleChannelExecutionContext) context))
                .anyMatch(context -> context.getChannel().equals(channel));
        logDebug("watching for channel: '{}'? -> {}", channel, b);
        return b;
    }

    public boolean watchingForThing(String thing) {
        boolean b = this.contextList.stream().filter(context -> context instanceof JRuleThingExecutionContext)
                .map(context -> ((JRuleThingExecutionContext) context))
                .anyMatch(context -> context.getThing().map(s -> s.equals(thing)).orElse(true));
        logDebug("watching for thing: '{}'? -> {}", thing, b);
        return b;
    }

    public void setCronScheduler(CronScheduler cronScheduler) {
        this.timerExecutor.setCronScheduler(cronScheduler);
    }

    public JRuleLoadingStatistics getRuleLoadingStatistics() {
        return this.ruleLoadingStatistics;
    }

    protected void logInfo(String message, Object... parameters) {
        JRuleLog.info(logger, JRuleEngine.class.getSimpleName(), message, parameters);
    }

    protected void logDebug(String message, Object... parameters) {
        JRuleLog.debug(logger, JRuleEngine.class.getSimpleName(), message, parameters);
    }

    protected void logWarn(String message, Object... parameters) {
        JRuleLog.warn(logger, JRuleEngine.class.getSimpleName(), message, parameters);
    }

    protected void logError(String message, Object... parameters) {
        JRuleLog.error(logger, JRuleEngine.class.getSimpleName(), message, parameters);
    }

    public void setConfig(JRuleConfig config) {
        this.config = config;
    }

    public void setItemRegistry(ItemRegistry itemRegistry) {
        this.itemRegistry = itemRegistry;
    }

    public void initialize() {
        if (config.isExecutorsEnabled()) {
            logInfo("Initializing Java Rule Engine with Separate Thread Executors min: {} max: {}",
                    config.getMinExecutors(), config.getMaxExecutors());
            final ThreadFactory ruleExecutorThreadFactory = new ThreadFactory() {
                private final AtomicLong threadIndex = new AtomicLong(0);

                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable);
                    thread.setName("JRule-Executor-" + threadIndex.getAndIncrement());
                    return thread;
                }
            };

            // Keep unused threads for 2 minutes before scaling back
            ruleExecutorService = new ThreadPoolExecutor(config.getMinExecutors(), config.getMaxExecutors(),
                    config.getKeepAliveExecutors(), TimeUnit.MINUTES, new LinkedBlockingQueue<>(),
                    ruleExecutorThreadFactory);
        } else {
            logInfo("Initializing Java Rule Engine with Single Thread Execution");
        }
    }

    public void invokeRule(JRuleExecutionContext context, JRuleEvent event) {
        if (context.isEnabled()) {
            if (config.isExecutorsEnabled()) {
                ruleExecutorService.submit(() -> invokeDelayed(context, event,
                        (jRuleExecutionContext, jRuleEvent) -> invokeRuleInternal(context, event)));
            } else {
                invokeDelayed(context, event,
                        (jRuleExecutionContext, jRuleEvent) -> invokeRuleInternal(context, event));
            }
        } else {
            JRuleLog.debug(logger, context.getLogName(), "Not invoking rule because context {} is disabled", context);

        }
    }

    private void invokeRuleInternal(JRuleExecutionContext context, JRuleEvent event) {
        Duration timedLock = context.getTimedLock();
        if (timedLock != null) {
            if (!JRuleTimerHandler.get().getTimeLock(context.getUid(), timedLock)) {
                JRuleLog.debug(logger, context.getLogName(),
                        "Not invoking rule because method has an active debounce lock (context={})", context);
                return;
            }
        }

        JRuleLog.debug(logger, context.getLogName(), "Invoking rule for context: {}", context);

        try {
            ruleProvider.runRule(context);
            JRule.JRULE_EXECUTION_CONTEXT.set(context);
            JRuleLog.debug(logger, context.getLogName(), "setting mdc tags: {}", context.getLoggingTags());
            MDC.put(MDC_KEY_RULE, context.getLogName());
            Arrays.stream(context.getLoggingTags()).forEach(s -> MDC.put(s, s));
            context.getInvocationCallback().accept(event);
        } catch (Exception e) {
            logError("Error in rule: {}", ExceptionUtils.getStackTrace(e));
        } finally {
            Arrays.stream(context.getLoggingTags()).forEach(MDC::remove);
            MDC.remove(MDC_KEY_RULE);
            JRule.JRULE_EXECUTION_CONTEXT.remove();
            ruleProvider.stopRule(context);
        }
    }

    private void invokeDelayed(JRuleExecutionContext context, JRuleEvent event,
            BiConsumer<JRuleExecutionContext, JRuleEvent> ruleInvoker) {
        if (context.getDelayed() != null) {
            JRuleTimerHandler.get().createTimer(null, context.getDelayed(), t -> ruleInvoker.accept(context, event),
                    context);
        } else {
            ruleInvoker.accept(context, event);
        }
    }

    public void setRuleProvider(JRuleRuleProvider ruleProvider) {
        this.ruleProvider = ruleProvider;
    }

    public void setPersistenceServiceRegistry(PersistenceServiceRegistry persistenceServiceRegistry) {
        this.persistenceServiceRegistry = persistenceServiceRegistry;
    }

    public PersistenceServiceRegistry getPersistenceServiceRegistry() {
        return persistenceServiceRegistry;
    }

    public JRuleBuilder createJRuleBuilder(String ruleName, JRule jRule, Method method) {
        return createJRuleBuilder(ruleName, event -> {
            try {
                if (Arrays.stream(method.getParameters())
                        .anyMatch(param -> (JRuleEvent.class.isAssignableFrom(param.getType())))) {
                    method.invoke(jRule, event);
                } else {
                    method.invoke(jRule);
                }
            } catch (InvocationTargetException e) {
                logError("Error in rule: {}\ntarget: {}", ExceptionUtils.getStackTrace(e),
                        ExceptionUtils.getStackTrace(e.getCause()));
            } catch (IllegalAccessException | IllegalArgumentException | SecurityException e) {
                logError("Error calling rule method '{}#{}': {}", method.getDeclaringClass().getName(),
                        method.getName(), ExceptionUtils.getStackTrace(e));
            }
        }).uid(JRuleModuleEntry.createUid(jRule, method));
    }

    public JRuleBuilder createJRuleBuilder(String ruleName, JRuleInvocationCallback invocationCallback) {
        return new JRuleBuilder(this, ruleName, invocationCallback);
    }

    private JRuleBuilder.Condition createConditionFromJRuleCondition(JRuleCondition jRuleCondition) {
        return new JRuleBuilder.Condition(
                Optional.of(jRuleCondition.lt()).filter(aDouble -> aDouble != Double.MIN_VALUE).orElse(null),
                Optional.of(jRuleCondition.lte()).filter(aDouble -> aDouble != Double.MIN_VALUE).orElse(null),
                Optional.of(jRuleCondition.gt()).filter(aDouble -> aDouble != Double.MIN_VALUE).orElse(null),
                Optional.of(jRuleCondition.gte()).filter(aDouble -> aDouble != Double.MIN_VALUE).orElse(null),
                Optional.of(jRuleCondition.eq()).filter(StringUtils::isNotEmpty).orElse(null),
                Optional.of(jRuleCondition.neq()).filter(StringUtils::isNotEmpty).orElse(null));
    }
}
