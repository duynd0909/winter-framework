package com.winter.beans.factory.support;

import com.winter.beans.factory.BeanFactory;
import com.winter.beans.factory.config.BeanDefinition;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public abstract class AbstractBeanFactory implements BeanFactory {

    private final Map<String, Object> singletonObjects = new ConcurrentHashMap<>();

    // Tracks beans currently mid-creation; detects constructor/setter circular dependencies
    private final Set<String> singletonsCurrentlyInCreation =
        Collections.newSetFromMap(new ConcurrentHashMap<>());

    // Template Method: subclass (DefaultListableBeanFactory) supplies the registry lookup
    protected abstract BeanDefinition getBeanDefinition(String beanName);

    // Template Method: subclass (AbstractAutowireCapableBeanFactory) supplies instantiation
    protected abstract Object createBean(String beanName, BeanDefinition bd);

    protected abstract String[] getBeanDefinitionNames();

    @Override
    public Object getBean(String beanName) {
        Object singleton = singletonObjects.get(beanName);
        if (singleton != null) {
            return singleton;
        }

        // Circular dependency check: if we are already creating this bean,
        // a dependency cycle exists (A→B→A). Fail fast rather than StackOverflow.
        if (singletonsCurrentlyInCreation.contains(beanName)) {
            throw new RuntimeException(
                "Circular dependency detected: bean '" + beanName + "' is currently in creation");
        }

        BeanDefinition bd = getBeanDefinition(beanName);
        singletonsCurrentlyInCreation.add(beanName);
        try {
            Object bean = createBean(beanName, bd);
            if ("singleton".equals(bd.getScope())) {
                singletonObjects.put(beanName, bean);
            }
            return bean;
        } finally {
            // Always remove — even if createBean throws, so the set stays consistent
            singletonsCurrentlyInCreation.remove(beanName);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getBean(Class<T> requiredType) {
        for (String name : getBeanDefinitionNames()) {
            Object bean = getBean(name);
            if (requiredType.isInstance(bean)) {
                return requiredType.cast(bean);
            }
        }
        throw new RuntimeException("No bean found with name " + requiredType.getName());
    }

    @Override
    public <T> T getBean(String name, Class<T> requiredType) {
        Object bean = getBean(name);
        if (requiredType.isInstance(bean)) {
            return requiredType.cast(bean);
        }
        throw new RuntimeException(
            "Bean named '" + name + "' is not of type " + requiredType.getName());
    }

    @Override
    public boolean containsBean(String name) {
        try {
            getBeanDefinition(name);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean isSingleton(String name) {
        return "singleton".equals(getBeanDefinition(name).getScope());
    }

    @Override
    public boolean isPrototype(String name) {
        return "prototype".equals(getBeanDefinition(name).getScope());
    }

    @Override
    public Class<?> getType(String name) {
        try {
            return Class.forName(getBeanDefinition(name).getBeanClassName());
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }
}
