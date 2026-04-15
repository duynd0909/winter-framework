package com.winter.beans.factory.support;

import com.winter.beans.factory.BeanFactory;
import com.winter.beans.factory.config.BeanDefinition;
import com.winter.beans.factory.config.ConstructorArgumentValue;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public abstract class AbstractAutowireCapableBeanFactory extends AbstractBeanFactory {

    private BeanFactory parentBeanFactory;

    public AbstractAutowireCapableBeanFactory(BeanFactory parentBeanFactory) {
        this.parentBeanFactory = parentBeanFactory;
    }

    @Override
    protected Object createBean(String beanName, BeanDefinition bd) {
        // Step 1: instantiate
        Object bean = instantiate(bd);
        // Step 2: inject properties (setter injection)
        applyPropertyValues(bean, bd);
        // Step 3: lifecycle init callbacks
        initializeBean(bean, beanName, bd);

        return bean;
    }


    private Object instantiate(BeanDefinition bd) {
        try {
            List<ConstructorArgumentValue> ctorArgs = bd.getConstructorArgs();
            if (ctorArgs.isEmpty()) {
                return BeanUtils.instantiateClass(Class.forName(bd.getBeanClassName()));
            }
            Class<?> clazz = Class.forName(bd.getBeanClassName());
            List<Object> resolvedArgs = ctorArgs.stream()
                .sorted(Comparator.comparingInt(ConstructorArgumentValue::index))
                .map(arg -> {
                    if (arg.value() instanceof BeanReference ref) {
                        return getBean(ref.beanName());
                    }
                    return arg.value();
                }).toList();
            Constructor<?> ctor  = resolveConstructor(clazz, resolvedArgs);
            Object[] coerced = coercedArgs(ctor,resolvedArgs);
            return ctor.newInstance(coerced);
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException |
                 InvocationTargetException e) {
            throw new RuntimeException(e);
        }
    }

    private Object[] coercedArgs(Constructor<?> ctor, List<Object> resolvedArgs) {
        Class<?>[] paramTypes = ctor.getParameterTypes();
        Object[] coerced = new Object[resolvedArgs.size()];
        for (int i = 0; i < resolvedArgs.size(); i++) {
            coerced[i] = convertIfNecessary(resolvedArgs.get(i), paramTypes[i]);
        }
        return coerced;
    }

    private Constructor<?> resolveConstructor(Class<?> clazz, List<Object> args) {
        // score: exact type match = 2pts, assignable = 1pt, mismatch = -1
        return Arrays.stream(clazz.getConstructors())
            .filter(c -> c.getParameterCount() == args.size())
            .max(Comparator.comparingInt(c -> scoreConstructor(c, args)))
            .orElseThrow(() -> new RuntimeException(
                "No matching constructor for " + clazz.getName() + " with " + args.size() + " args"));
    }

    private int scoreConstructor(Constructor<?> c, List<Object> args) {
        int score = 0;
        Class<?>[] params = c.getParameterTypes();
        for (int i = 0; i < params.length; i++) {
            Object arg = args.get(i);
            if (arg == null) continue;
            if (params[i].equals(arg.getClass()))          score += 2; // exact match
            else if (params[i].isAssignableFrom(arg.getClass())) score += 1; // widening
            else score -= 1;                                              // needs conversion
        }
        return score;
    }
    private void applyPropertyValues(Object bean, BeanDefinition bd) {
        for (Map.Entry<String, Object> entry : bd.getPropertyValues().entrySet()) {
            String propertyName = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof BeanReference ref) {
                value = getBean(ref.beanName());
            }
            String setter =
                "set" + Character.toUpperCase(propertyName.charAt(0)) + propertyName.substring(1);
            try {
                Method m = findSetterMethod(bean.getClass(), setter);
                m.invoke(bean, convertIfNecessary(value, m.getParameterTypes()[0]));
            } catch (Exception e) {
                throw new RuntimeException(
                    "Failed to set property " + propertyName + " on bean " + bean.getClass()
                        .getName(), e);
            }
        }
    }

    private Object convertIfNecessary(Object value, Class<?> targetType) {
        if (targetType == int.class || targetType == Integer.class) {
            return Integer.parseInt(value.toString());
        }
        if (targetType == boolean.class || targetType == Boolean.class) {
            return Boolean.parseBoolean(value.toString());
        }
        if (targetType == long.class || targetType == Long.class) {
            return Long.parseLong(value.toString());
        }
        return value; // already correct type
    }

    private Method findSetterMethod(Class<?> aClass, String setter) {
        for (Method m : aClass.getMethods()) {
            if (m.getName().equals(setter) && m.getParameterCount() == 1) {
                return m;
            }
        }
        throw new RuntimeException("No setter found for property in class " + aClass.getName());
    }

    private void initializeBean(Object bean, String beanName, BeanDefinition bd) {
        // Will be filled in Sprint 1.4 — keep the hook here now
    }
}
