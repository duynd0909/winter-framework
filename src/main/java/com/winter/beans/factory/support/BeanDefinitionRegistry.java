package com.winter.beans.factory.support;

import com.winter.beans.factory.config.BeanDefinition;

public interface BeanDefinitionRegistry {
    void registerBeanDefinition(String name, BeanDefinition bd);
     BeanDefinition getBeanDefinition(String name);
     boolean containsBeanDefinition(String name);
     String[] getBeanDefinitionNames();
}
