package com.winter.beans.factory.config;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class BeanDefinitionTest {
    @Test
    public void testBeanDefinition() {
         BeanDefinition beanDefinition = new BeanDefinition();
         Assertions.assertEquals("SINGLETON", beanDefinition.getScope().name());
    }
}
