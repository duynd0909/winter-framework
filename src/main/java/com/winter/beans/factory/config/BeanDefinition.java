package com.winter.beans.factory.config;

import com.winter.beans.factory.constant.BeanScope;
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
    @Builder.Default
    private BeanScope scope = BeanScope.SINGLETON;
    @Builder.Default
    private List<ConstructorArgumentValues> constructorArgs = new ArrayList<>();
    @Builder.Default
    private Map<String, Object> propertyValues = new LinkedHashMap<>();
    private String initMethodName;
    private String destroyMethodName;
}
