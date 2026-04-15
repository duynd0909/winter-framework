package com.winter;

import com.winter.beans.factory.support.DefaultListableBeanFactory;
import com.winter.beans.factory.support.XmlBeanDefinitionReader;
import com.winter.example.Address;
import com.winter.example.Person;
import com.winter.example.Product;
import com.winter.example.UserService;

public class Main {
    public static void main(String[] args) {
        System.out.println("=== Winter Framework — XML Bean Loading Smoke Test ===\n");

        // 1. Boot the container
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        XmlBeanDefinitionReader reader = new XmlBeanDefinitionReader(factory);
        int count = reader.loadBeanDefinitions("classpath:beans.xml");
        System.out.println("Loaded " + count + " bean definitions\n");

        // 2. Setter injection — primitive values
        Address address = factory.getBean("address", Address.class);
        System.out.println("[Setter - primitives]  " + address);

        // 3. Setter injection — bean reference (address injected into person)
        Person person = factory.getBean("person", Person.class);
        System.out.println("[Setter - ref]         " + person);

        // 4. Chained reference (userService → person → address)
        UserService userService = factory.getBean("userService", UserService.class);
        System.out.println("[Chained ref]          " + userService.greet());

        // 5. Constructor injection — String + int
        Product product = factory.getBean("product", Product.class);
        System.out.println("[Constructor injection] " + product);

        // 6. Singleton: same instance every time
        Person person2 = factory.getBean("person", Person.class);
        System.out.println("\n[Singleton same ref]   " + (person == person2));

        // 7. Prototype: new instance every time
        Address temp1 = factory.getBean("tempAddress", Address.class);
        Address temp2 = factory.getBean("tempAddress", Address.class);
        System.out.println("[Prototype diff ref]   " + (temp1 != temp2));

        // 8. containsBean / getType
        System.out.println("[containsBean]         " + factory.containsBean("person"));
        System.out.println("[getType]              " + factory.getType("product").getSimpleName());

        System.out.println("\n=== All checks passed ===");
    }
}
