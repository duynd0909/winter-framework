package com.winter.example;

public class UserService {
    private Person person;   // injected via <property ref="person">

    public void setPerson(Person person) { this.person = person; }
    public Person getPerson()            { return person; }

    public String greet() {
        return "Hello, " + person.getName() + "! You live in " + person.getAddress().getCity() + ".";
    }

    @Override
    public String toString() {
        return "UserService{person=" + person + "}";
    }
}
