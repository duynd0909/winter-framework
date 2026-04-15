package com.winter.beans.factory.support;

import com.winter.beans.factory.BeanFactory;
import com.winter.beans.factory.config.BeanDefinition;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public class DefaultListableBeanFactory extends AbstractAutowireCapableBeanFactory implements BeanDefinitionRegistry {
    private final Map<String, BeanDefinition> beanDefinitionMap = new LinkedHashMap<>(); // preserve order

    public DefaultListableBeanFactory(BeanFactory parentBeanFactory) {
        super(parentBeanFactory);
    }
    public DefaultListableBeanFactory() {
        super(null);
    }

    @Override
    public void registerBeanDefinition(String name, BeanDefinition bd) {
        beanDefinitionMap.put(name, bd);
    }

    @Override
    public BeanDefinition getBeanDefinition(String name) {
        BeanDefinition bd = beanDefinitionMap.get(name);
        if(bd==null) throw new RuntimeException("No bean named '" + name + "' is defined");
        return bd;
    }

    @Override
    public boolean containsBeanDefinition(String name) {
        BeanDefinition bd = beanDefinitionMap.get(name);
        return Objects.nonNull(bd);
    }

    @Override
    public String[] getBeanDefinitionNames() {
        return beanDefinitionMap.keySet().toArray(new String[0]);
    }

}
