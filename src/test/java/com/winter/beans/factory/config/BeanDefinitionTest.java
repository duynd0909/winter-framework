package com.winter.beans.factory.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class BeanDefinitionTest {
    @Test
    public void testBeanDefinition() {
         BeanDefinition beanDefinition = new BeanDefinition();
         assertEquals("singleton", beanDefinition.getScope());
    }

    @Test
    void propertyValuesAreStoredAndRetrievable() {
        BeanDefinition bd = new BeanDefinition();
        bd.getPropertyValues().put("name", "Alice");
        bd.getPropertyValues().put("age", 30);
        assertEquals("Alice", bd.getPropertyValues().get("name"));
        assertEquals(30, bd.getPropertyValues().get("age"));
    }

    @Test
    void constructorArgsPreserveInsertionOrder() {
        BeanDefinition bd = new BeanDefinition();
        bd.getConstructorArgs().add(new ConstructorArgumentValue(0, "hello"));
        bd.getConstructorArgs().add(new ConstructorArgumentValue(1, 42));
        assertEquals(0, bd.getConstructorArgs().get(0).index());
        assertEquals(1, bd.getConstructorArgs().get(1).index());
    }

    @Test
    void initAndDestroyMethodNamesAreStored() {
        BeanDefinition bd = new BeanDefinition();
        bd.setInitMethodName("init");
        bd.setDestroyMethodName("cleanup");
        assertEquals("init",    bd.getInitMethodName());
        assertEquals("cleanup", bd.getDestroyMethodName());
    }
}
