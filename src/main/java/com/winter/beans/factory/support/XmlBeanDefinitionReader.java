package com.winter.beans.factory.support;

import com.winter.beans.factory.config.BeanDefinition;
import com.winter.beans.factory.config.ConstructorArgumentValue;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Objects;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public class XmlBeanDefinitionReader extends AbstractBeanDefinitionReader {

    public XmlBeanDefinitionReader(BeanDefinitionRegistry registry) {
        super(registry);
    }

    //    public static final int VALIDATION_AUTO = 1;
//    public static final int VALIDATION_DTD = 2;
//    public static final int VALIDATION_NONE = 0;
//    public static final int VALIDATION_XSD = 3;
    /** Resolve location to an InputStream.
     *  Supports "classpath:foo.xml" (loaded from classloader) and plain file paths. */
    private InputStream openInputStream(String location) throws Exception {
        if (location.startsWith("classpath:")) {
            String path = location.substring("classpath:".length());
            InputStream is = Thread.currentThread().getContextClassLoader().getResourceAsStream(path);
            Objects.requireNonNull(is, "Classpath resource not found: " + path);
            return is;
        }
        return new FileInputStream(location);
    }

    @Override
    public int loadBeanDefinitions(String location) {
        int count = 0;
        try (InputStream is = openInputStream(location)) {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(is);
            NodeList beans = doc.getElementsByTagName("bean");
            for (int i = 0; i < beans.getLength(); i++) {
                Element el = (Element) beans.item(i);
                String id = el.getAttribute("id");
                String clazz = el.getAttribute("class");
                String scope = el.getAttribute("scope");


                BeanDefinition bd = BeanDefinition.builder()
                    .beanClassName(clazz)
                    .scope(scope.isEmpty() ? "singleton" : scope)
                    .build();

                // Parse <property name="xxx" value="yyy"/> or <property name="xxx" ref="beanId"/>
                NodeList props = el.getElementsByTagName("property");
                for (int j = 0; j < props.getLength(); j++) {
                    Element prop = (Element) props.item(j);
                    String name = prop.getAttribute("name");
                    // "ref" means a reference to another bean, "value" means a literal value
                    if (prop.hasAttribute("ref")) {
                        bd.getPropertyValues()
                            .put(name, new BeanReference(prop.getAttribute("ref")));
                    } else {
                        bd.getPropertyValues().put(name, prop.getAttribute("value"));
                    }
                }

                // Parse <constructor-arg index="0" value="..."/> or ref="..."
                NodeList ctorArgs = el.getElementsByTagName("constructor-arg");
                for (int j = 0; j < ctorArgs.getLength(); j++) {
                    Element arg = (Element) ctorArgs.item(j);
                    int index = Integer.parseInt(arg.getAttribute("index"));
                    Object val = arg.hasAttribute("ref") ?
                        new BeanReference(arg.getAttribute("ref")) :
                        arg.getAttribute("value");
                    bd.getConstructorArgs().add(new ConstructorArgumentValue(index, val));
                }
                getRegistry().registerBeanDefinition(id, bd);
                count++;
            }

        } catch (Exception e) {
            throw new RuntimeException("Failed to load bean definitions from location: " + location,
                e);
        }
        return count;
    }
}
