package com.winter.example;

public class Person {
    private String  name;
    private int     age;
    private Address address;   // injected via <property ref="...">

    public void setName(String name)       { this.name = name; }
    public void setAge(int age)            { this.age = age; }
    public void setAddress(Address address) { this.address = address; }

    public String  getName()    { return name; }
    public int     getAge()     { return age; }
    public Address getAddress() { return address; }

    @Override
    public String toString() {
        return "Person{name='" + name + "', age=" + age + ", address=" + address + "}";
    }
}
