package com.winter.beans.factory.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.winter.beans.factory.config.BeanDefinition;
import com.winter.beans.factory.config.ConstructorArgumentValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration tests for Sprint 1.3 — property injection, constructor injection,
 * singleton/prototype scope, and circular dependency detection.
 *
 * All tests use DefaultListableBeanFactory with programmatically registered
 * BeanDefinitions (no XML required).
 */
class BeanFactoryTest {

    private DefaultListableBeanFactory factory;

    @BeforeEach
    void setUp() {
        factory = new DefaultListableBeanFactory();
    }

    // -----------------------------------------------------------------------
    // Fixture classes (inner static so they live only in this test file)
    // -----------------------------------------------------------------------

    public static class Person {
        private String  name;
        private int     age;
        private boolean active;

        public void setName(String name)      { this.name = name; }
        public void setAge(int age)           { this.age = age; }
        public void setActive(boolean active) { this.active = active; }

        public String  getName()   { return name; }
        public int     getAge()    { return age; }
        public boolean isActive()  { return active; }
    }

    public static class Address {
        private String city;
        public void setCity(String city) { this.city = city; }
        public String getCity()          { return city; }
    }

    /** Has a dependency on Address (setter injection via BeanReference). */
    public static class Employee {
        private String  name;
        private Address address;

        public void setName(String name)       { this.name = name; }
        public void setAddress(Address address) { this.address = address; }

        public String  getName()    { return name; }
        public Address getAddress() { return address; }
    }

    /** Constructor injection: requires name + age. */
    public static class Product {
        private final String name;
        private final int    price;

        public Product(String name, int price) {
            this.name  = name;
            this.price = price;
        }

        public String getName()  { return name; }
        public int    getPrice() { return price; }
    }

    /** For circular dependency test: A depends on B, B depends on A. */
    public static class CircularA {
        private CircularB b;
        public void setB(CircularB b) { this.b = b; }
    }

    public static class CircularB {
        private CircularA a;
        public void setA(CircularA a) { this.a = a; }
    }

    // -----------------------------------------------------------------------
    // 1. Setter injection — primitive types
    // -----------------------------------------------------------------------

    @Test
    void setterInjection_stringAndPrimitives() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Person.class.getName());
        bd.getPropertyValues().put("name",   "Alice");   // String
        bd.getPropertyValues().put("age",    "30");      // XML always gives String; convertIfNecessary handles it
        bd.getPropertyValues().put("active", "true");    // boolean
        factory.registerBeanDefinition("person", bd);

        Person person = factory.getBean("person", Person.class);

        assertEquals("Alice", person.getName());
        assertEquals(30,      person.getAge());
        assertTrue(person.isActive());
    }

    // -----------------------------------------------------------------------
    // 2. Setter injection — bean reference
    // -----------------------------------------------------------------------

    @Test
    void setterInjection_beanReference() {
        // Register Address bean
        BeanDefinition addressBd = new BeanDefinition();
        addressBd.setBeanClassName(Address.class.getName());
        addressBd.getPropertyValues().put("city", "Hanoi");
        factory.registerBeanDefinition("address", addressBd);

        // Register Employee bean that references address
        BeanDefinition employeeBd = new BeanDefinition();
        employeeBd.setBeanClassName(Employee.class.getName());
        employeeBd.getPropertyValues().put("name",    "Bob");
        employeeBd.getPropertyValues().put("address", new BeanReference("address"));
        factory.registerBeanDefinition("employee", employeeBd);

        Employee employee = factory.getBean("employee", Employee.class);

        assertEquals("Bob",   employee.getName());
        assertNotNull(employee.getAddress());
        assertEquals("Hanoi", employee.getAddress().getCity());
    }

    // -----------------------------------------------------------------------
    // 3. Constructor injection
    // -----------------------------------------------------------------------

    @Test
    void constructorInjection_stringAndInt() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Product.class.getName());
        bd.getConstructorArgs().add(new ConstructorArgumentValue(0, "Laptop")); // String
        bd.getConstructorArgs().add(new ConstructorArgumentValue(1, "999"));    // String → int via convertIfNecessary
        factory.registerBeanDefinition("product", bd);

        Product product = factory.getBean("product", Product.class);

        assertEquals("Laptop", product.getName());
        assertEquals(999,      product.getPrice());
    }

    // -----------------------------------------------------------------------
    // 4. Singleton scope — same instance returned
    // -----------------------------------------------------------------------

    @Test
    void singleton_sameInstanceReturnedOnEveryCall() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Address.class.getName());
        bd.setScope("singleton"); // or BeanScope.SINGLETON
        factory.registerBeanDefinition("address", bd);

        Address first  = factory.getBean("address", Address.class);
        Address second = factory.getBean("address", Address.class);

        assertSame(first, second, "Singleton must return the same instance");
    }

    // -----------------------------------------------------------------------
    // 5. Prototype scope — new instance on every call
    // -----------------------------------------------------------------------

    @Test
    void prototype_newInstanceOnEveryCall() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Address.class.getName());
        bd.setScope("prototype");
        factory.registerBeanDefinition("address", bd);

        Address first  = factory.getBean("address", Address.class);
        Address second = factory.getBean("address", Address.class);

        assertNotSame(first, second, "Prototype must return a new instance each time");
    }

    // -----------------------------------------------------------------------
    // 6. Circular dependency — must throw, not StackOverflow
    // -----------------------------------------------------------------------

    @Test
    void circularDependency_throwsInsteadOfStackOverflow() {
        BeanDefinition aBd = new BeanDefinition();
        aBd.setBeanClassName(CircularA.class.getName());
        aBd.getPropertyValues().put("b", new BeanReference("circularB"));
        factory.registerBeanDefinition("circularA", aBd);

        BeanDefinition bBd = new BeanDefinition();
        bBd.setBeanClassName(CircularB.class.getName());
        bBd.getPropertyValues().put("a", new BeanReference("circularA"));
        factory.registerBeanDefinition("circularB", bBd);

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> factory.getBean("circularA"));

        assertTrue(ex.getMessage().contains("Circular dependency"),
            "Exception message should mention circular dependency, was: " + ex.getMessage());
    }

    // -----------------------------------------------------------------------
    // 7. containsBean / getType
    // -----------------------------------------------------------------------

    @Test
    void containsBean_returnsTrueForRegisteredBean() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Address.class.getName());
        factory.registerBeanDefinition("address", bd);

        assertTrue(factory.containsBean("address"));
        assertFalse(factory.containsBean("nonExistent"));
    }

    @Test
    void getType_returnsCorrectClass() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Address.class.getName());
        factory.registerBeanDefinition("address", bd);

        assertEquals(Address.class, factory.getType("address"));
    }

    // -----------------------------------------------------------------------
    // 8. getBean(Class) — lookup by type
    // -----------------------------------------------------------------------

    @Test
    void getBean_byType_returnsMatchingBean() {
        BeanDefinition bd = new BeanDefinition();
        bd.setBeanClassName(Address.class.getName());
        bd.getPropertyValues().put("city", "HCMC");
        factory.registerBeanDefinition("address", bd);

        Address address = factory.getBean(Address.class);

        assertEquals("HCMC", address.getCity());
    }
}
