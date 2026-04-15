package com.winter.beans.factory.support;

public abstract class AbstractBeanDefinitionReader {

    private final BeanDefinitionRegistry registry;

    public AbstractBeanDefinitionReader(BeanDefinitionRegistry registry) {
        this.registry = registry;
    }

    public final BeanDefinitionRegistry getRegistry() {
        return this.registry;
    }

    public abstract int loadBeanDefinitions(String location);

}
