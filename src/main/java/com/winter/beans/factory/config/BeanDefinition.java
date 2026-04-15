package com.winter.beans.factory.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
public class BeanDefinition {
    private String beanClassName;
    private String scope = "singleton";
    @Builder.Default
    private List<ConstructorArgumentValue> constructorArgs = new ArrayList<>();
    @Builder.Default
    private Map<String, Object> propertyValues = new LinkedHashMap<>();
    private String initMethodName;
    private String destroyMethodName;
}
