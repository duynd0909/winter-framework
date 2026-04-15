# Build Spring Framework from Scratch — Full Roadmap

> **Goal:** Rebuild Spring step by step, one phase at a time, facing the same bugs and design decisions the original team faced.
> Each phase mirrors a real Spring major version. Code by hand. No AI assistance during implementation.

---

## How to use this file

- `[ ]` = not started · `[x]` = done
- Each task has **keywords / sample code** to guide your implementation without spoiling the solution
- Bugs marked 🐛 are real issues from Spring's history — you will hit them
- Insights marked 💡 are design breakthroughs — pause and reflect when you reach them
- Refactor moments marked 🔧 mean your current design needs rethinking

---

## Phase 1 — IoC Core Container

> **Mirrors:** Spring 1.0 (March 2004)
> **Duration:** 3–4 weeks
> **Goal:** Build a working IoC container: BeanFactory, XML config, singleton/prototype scopes

### Sprint 1.1 — BeanDefinition model

- [ ] **Create `BeanDefinition` POJO**

  Define the metadata Spring needs to create a bean. No framework dependencies.

  ```java
  public class BeanDefinition {
      private String beanClassName;
      private String scope = "singleton"; // "prototype"
      private List<ConstructorArgumentValue> constructorArgs = new ArrayList<>();
      private Map<String, Object> propertyValues = new LinkedHashMap<>();
      private String initMethodName;
      private String destroyMethodName;
      // getters/setters
  }
  ```

- [ ] **Create `BeanDefinitionRegistry` interface**

  The contract for registering and retrieving bean definitions by name.

  ```java
  public interface BeanDefinitionRegistry {
      void registerBeanDefinition(String name, BeanDefinition bd);
      BeanDefinition getBeanDefinition(String name);
      boolean containsBeanDefinition(String name);
      String[] getBeanDefinitionNames();
  }
  ```

- [ ] **Write unit tests for BeanDefinition**

  Test: scope defaults, property value storage, constructor arg ordering.

  ```java
  @Test
  void scopeDefaultIsSingleton() {
      BeanDefinition bd = new BeanDefinition();
      assertEquals("singleton", bd.getScope());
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
      assertEquals(0, bd.getConstructorArgs().get(0).getIndex());
      assertEquals(1, bd.getConstructorArgs().get(1).getIndex());
  }

  @Test
  void initAndDestroyMethodNamesAreStored() {
      BeanDefinition bd = new BeanDefinition();
      bd.setInitMethodName("init");
      bd.setDestroyMethodName("cleanup");
      assertEquals("init",    bd.getInitMethodName());
      assertEquals("cleanup", bd.getDestroyMethodName());
  }
  ```

  Also define `ConstructorArgumentValue` as a simple value holder:

  ```java
  public class ConstructorArgumentValue {
      private final int    index; // position in constructor parameter list
      private final Object value; // the raw value (String from XML, or bean ref)
      // constructor + getters
  }
  ```

---

### Sprint 1.2 — XML parsing and BeanFactory

- [ ] **Parse `beans.xml` using DOM**

  Read `<bean id="..." class="..." scope="...">` with `javax.xml.parsers.DocumentBuilder`.
  Also parse `<property>` children for setter injection and `<constructor-arg>` for constructor injection.

  ```java
  Document doc = DocumentBuilderFactory.newInstance()
      .newDocumentBuilder().parse(inputStream);
  NodeList beans = doc.getElementsByTagName("bean");
  for (int i = 0; i < beans.getLength(); i++) {
      Element el    = (Element) beans.item(i);
      String id     = el.getAttribute("id");
      String clazz  = el.getAttribute("class");
      String scope  = el.getAttribute("scope");  // may be empty → default to "singleton"

      BeanDefinition bd = new BeanDefinition();
      bd.setBeanClassName(clazz);
      bd.setScope(scope.isEmpty() ? "singleton" : scope);

      // Parse <property name="xxx" value="yyy"/> or <property name="xxx" ref="beanId"/>
      NodeList props = el.getElementsByTagName("property");
      for (int j = 0; j < props.getLength(); j++) {
          Element prop  = (Element) props.item(j);
          String  name  = prop.getAttribute("name");
          // "ref" means a dependency on another bean; "value" means a literal
          if (prop.hasAttribute("ref")) {
              bd.getPropertyValues().put(name, new BeanReference(prop.getAttribute("ref")));
          } else {
              bd.getPropertyValues().put(name, prop.getAttribute("value"));
          }
      }

      // Parse <constructor-arg index="0" value="..."/> or ref="..."
      NodeList ctorArgs = el.getElementsByTagName("constructor-arg");
      for (int j = 0; j < ctorArgs.getLength(); j++) {
          Element arg   = (Element) ctorArgs.item(j);
          int     index = Integer.parseInt(arg.getAttribute("index"));
          Object  val   = arg.hasAttribute("ref")
              ? new BeanReference(arg.getAttribute("ref"))
              : arg.getAttribute("value");
          bd.getConstructorArgs().add(new ConstructorArgumentValue(index, val));
      }

      getRegistry().registerBeanDefinition(id, bd);
  }
  ```

  `BeanReference` is a marker that tells the injector "resolve this name from the container":

  ```java
  public class BeanReference {
      private final String beanName;
      public BeanReference(String beanName) { this.beanName = beanName; }
      public String getBeanName() { return beanName; }
  }
  ```

  > **🐛 Watch out for infinite recursion in `loadBeanDefinitions`**: if your overloaded
  > `loadBeanDefinitions(String location)` calls `loadBeanDefinitions(String... locations)` and
  > vice-versa you get a `StackOverflowError`. Keep a single concrete implementation and call it directly.

- [ ] **Implement `BeanFactory` with singleton cache**

  `getBean(name)` checks `singletonObjects` map first; creates and caches on miss.
  The class hierarchy is: `AbstractBeanFactory` (cache + getBean) → `AbstractAutowireCapableBeanFactory`
  (createBean) → `DefaultListableBeanFactory` (registry map + getBean with registry lookup).

  ```java
  // In AbstractBeanFactory — provides the singleton cache and the getBean contract:
  private final Map<String, Object> singletonObjects = new ConcurrentHashMap<>();

  @Override
  public Object getBean(String name) {
      Object singleton = singletonObjects.get(name);
      if (singleton != null) return singleton;

      // Not in cache — delegate creation to subclass
      BeanDefinition bd = getBeanDefinition(name);   // abstract: implemented by DefaultListableBeanFactory
      Object bean = createBean(name, bd);             // abstract: implemented by AbstractAutowireCapableBeanFactory

      if ("singleton".equals(bd.getScope())) {
          singletonObjects.put(name, bean);
      }
      return bean;
  }

  // Convenience typed variant:
  @Override
  @SuppressWarnings("unchecked")
  public <T> T getBean(String name, Class<T> requiredType) {
      Object bean = getBean(name);
      if (!requiredType.isInstance(bean)) {
          throw new BeanNotOfRequiredTypeException(name, requiredType, bean.getClass());
      }
      return (T) bean;
  }

  // Lookup by type — scan all registered names:
  @Override
  public <T> T getBean(Class<T> requiredType) {
      for (String name : getBeanDefinitionNames()) {
          Object bean = getBean(name);
          if (requiredType.isInstance(bean)) return requiredType.cast(bean);
      }
      throw new NoSuchBeanDefinitionException(requiredType);
  }
  ```

  ```java
  // In DefaultListableBeanFactory — owns the BeanDefinition registry:
  private final Map<String, BeanDefinition> beanDefinitionMap = new LinkedHashMap<>(); // preserve order

  @Override
  public void registerBeanDefinition(String name, BeanDefinition bd) {
      beanDefinitionMap.put(name, bd);
  }

  @Override
  public BeanDefinition getBeanDefinition(String name) {
      BeanDefinition bd = beanDefinitionMap.get(name);
      if (bd == null) throw new NoSuchBeanDefinitionException(name);
      return bd;
  }

  @Override
  public String[] getBeanDefinitionNames() {
      return beanDefinitionMap.keySet().toArray(new String[0]);
  }
  ```

- [ ] **Instantiate beans via reflection**

  Use `Class.forName(className).getDeclaredConstructor().newInstance()` initially.
  Live in `AbstractAutowireCapableBeanFactory`. The full `createBean` pipeline is 3 steps:

  ```java
  // In AbstractAutowireCapableBeanFactory:
  protected Object createBean(String beanName, BeanDefinition bd) {
      // Step 1: instantiate
      Object bean = instantiate(bd);
      // Step 2: inject properties (setter injection)
      applyPropertyValues(bean, bd);
      // Step 3: lifecycle init callbacks
      initializeBean(bean, beanName, bd);
      return bean;
  }

  private Object instantiate(BeanDefinition bd) {
      try {
          Class<?> clazz = Class.forName(bd.getBeanClassName());
          // no-arg constructor path — constructor injection handled separately
          return clazz.getDeclaredConstructor().newInstance();
      } catch (Exception e) {
          throw new BeanCreationException("Failed to instantiate " + bd.getBeanClassName(), e);
      }
  }

  private void applyPropertyValues(Object bean, BeanDefinition bd) {
      for (Map.Entry<String, Object> entry : bd.getPropertyValues().entrySet()) {
          String propName = entry.getKey();
          Object value    = entry.getValue();
          // Resolve bean reference before injection
          if (value instanceof BeanReference ref) {
              value = getBean(ref.getBeanName());  // recursive: ensures dependency is created first
          }
          // Setter name: "name" → "setName"
          String setter = "set" + Character.toUpperCase(propName.charAt(0)) + propName.substring(1);
          try {
              Method m = findSetter(bean.getClass(), setter);
              m.invoke(bean, convertIfNecessary(value, m.getParameterTypes()[0]));
          } catch (Exception e) {
              throw new BeanCreationException("Failed to set property '" + propName + "'", e);
          }
      }
  }

  private void initializeBean(Object bean, String beanName, BeanDefinition bd) {
      // Will be filled in Sprint 1.4 — keep the hook here now
  }
  ```

- [ ] **🐛 Detect circular dependencies**

  Bean A constructor needs B, B constructor needs A → `StackOverflowError`.

  ```java
  // Add a "currently creating" set BEFORE recursive createBean calls
  private final Set<String> singletonsCurrentlyInCreation = new HashSet<>();

  if (singletonsCurrentlyInCreation.contains(name)) {
      throw new BeanCurrentlyInCreationException(name);
  }
  singletonsCurrentlyInCreation.add(name);
  try {
      // ... create bean
  } finally {
      singletonsCurrentlyInCreation.remove(name);
  }
  ```

---

### Sprint 1.3 — Property and constructor injection

- [ ] **Implement setter-based property injection**

  After instantiation, call `setX(value)` for each `<property name="x" value="y">` via reflection.

  ```java
  private void applyPropertyValues(Object bean, BeanDefinition bd) throws Exception {
      for (Map.Entry<String, Object> entry : bd.getPropertyValues().entrySet()) {
          String propName = entry.getKey();
          Object value    = entry.getValue();
          // find setter: "setFoo" for property "foo"
          String setterName = "set" + Character.toUpperCase(propName.charAt(0))
                            + propName.substring(1);
          Method setter = findSetter(bean.getClass(), setterName, value);
          setter.invoke(bean, convertIfNecessary(value, setter.getParameterTypes()[0]));
      }
  }
  ```

- [ ] **🐛 Type conversion (String → int/boolean)**

  XML values are always `String`. Setters may expect `int`, `long`, `boolean`.

  ```java
  private Object convertIfNecessary(Object value, Class<?> targetType) {
      if (targetType == int.class || targetType == Integer.class)
          return Integer.parseInt(value.toString());
      if (targetType == boolean.class || targetType == Boolean.class)
          return Boolean.parseBoolean(value.toString());
      if (targetType == long.class || targetType == Long.class)
          return Long.parseLong(value.toString());
      return value; // already correct type
  }
  ```

- [ ] **Implement constructor injection**

  Parse `<constructor-arg>` elements. Match constructor by arg count + types using scored matching.
  When `BeanDefinition` has constructor args, override the no-arg path in `instantiate()`.

  ```java
  private Object instantiate(BeanDefinition bd) {
      List<ConstructorArgumentValue> ctorArgs = bd.getConstructorArgs();
      if (ctorArgs.isEmpty()) {
          // Fast path: no-arg constructor
          return BeanUtils.instantiateClass(Class.forName(bd.getBeanClassName()));
      }
      // Slow path: resolve args first, then pick best constructor
      Class<?> clazz = Class.forName(bd.getBeanClassName());
      List<Object> resolvedArgs = ctorArgs.stream()
          .sorted(Comparator.comparingInt(ConstructorArgumentValue::getIndex))
          .map(arg -> arg.getValue() instanceof BeanReference ref
              ? getBean(ref.getBeanName())
              : arg.getValue())
          .toList();
      Constructor<?> ctor = resolveConstructor(clazz, resolvedArgs);
      Object[] coerced = coerceArgs(ctor, resolvedArgs);
      return ctor.newInstance(coerced);
  }

  private Constructor<?> resolveConstructor(Class<?> clazz, List<Object> args) {
      // score: exact type match = 2pts, assignable = 1pt, mismatch = -1
      return Arrays.stream(clazz.getConstructors())
          .filter(c -> c.getParameterCount() == args.size())
          .max(Comparator.comparingInt(c -> scoreConstructor(c, args)))
          .orElseThrow(() -> new BeanCreationException(
              "No matching constructor for " + clazz.getName() + " with " + args.size() + " args"));
  }

  private int scoreConstructor(Constructor<?> c, List<Object> args) {
      int score = 0;
      Class<?>[] params = c.getParameterTypes();
      for (int i = 0; i < params.length; i++) {
          Object arg = args.get(i);
          if (arg == null) continue;
          if (params[i].equals(arg.getClass()))          score += 2; // exact match
          else if (params[i].isAssignableFrom(arg.getClass())) score += 1; // widening
          else score -= 1;                                              // needs conversion
      }
      return score;
  }
  ```

- [ ] **💡 Extract `BeanWrapper` for property access**

  Centralise property read/write + type conversion. This is Spring's `BeanWrapper` pattern.

  ```java
  BeanWrapper bw = new BeanWrapperImpl(beanInstance);
  bw.setPropertyValue("maxConnections", "10"); // auto-converts to int
  ```

---

### Sprint 1.4 — Lifecycle callbacks

- [ ] **Support `InitializingBean` and `DisposableBean`**

  After property injection: call `afterPropertiesSet()`. On container close: call `destroy()`.

  ```java
  // In initializeBean() inside AbstractAutowireCapableBeanFactory:
  private void initializeBean(Object bean, String beanName, BeanDefinition bd) {
      // 1. @Aware interfaces (filled in Phase 2)

      // 2. BeanPostProcessor before-init
      for (BeanPostProcessor bpp : beanPostProcessors) {
          bean = bpp.postProcessBeforeInitialization(bean, beanName);
      }

      // 3. init callbacks
      if (bean instanceof InitializingBean ib) {
          ib.afterPropertiesSet();
      }
      if (bd.getInitMethodName() != null) {
          bean.getClass().getMethod(bd.getInitMethodName()).invoke(bean);
      }

      // 4. BeanPostProcessor after-init
      for (BeanPostProcessor bpp : beanPostProcessors) {
          bean = bpp.postProcessAfterInitialization(bean, beanName);
      }
  }
  ```

  For destroy, register an adapter at creation time so the container can call it on shutdown:

  ```java
  // After createBean(), if the bean needs destroy callbacks:
  if ("singleton".equals(bd.getScope())) {
      if (bean instanceof DisposableBean || bd.getDestroyMethodName() != null) {
          registerDisposableBean(beanName, new DisposableBeanAdapter(bean, bd.getDestroyMethodName()));
      }
  }

  // DisposableBeanAdapter wraps both interface-based and method-name-based destroy:
  public class DisposableBeanAdapter implements DisposableBean {
      private final Object bean;
      private final String destroyMethodName;

      @Override
      public void destroy() throws Exception {
          if (bean instanceof DisposableBean db) db.destroy();
          if (destroyMethodName != null) {
              bean.getClass().getMethod(destroyMethodName).invoke(bean);
          }
      }
  }

  // In DefaultListableBeanFactory — the dispose registry:
  private final Map<String, DisposableBean> disposableBeans = new LinkedHashMap<>();

  protected void registerDisposableBean(String name, DisposableBean bean) {
      disposableBeans.put(name, bean);
  }
  ```

- [ ] **🔧 Introduce `BeanPostProcessor`**

  Before and after init callbacks, allow external processors to wrap/modify the bean.

  ```java
  public interface BeanPostProcessor {
      default Object postProcessBeforeInitialization(Object bean, String name) { return bean; }
      default Object postProcessAfterInitialization(Object bean, String name)  { return bean; }
  }
  // In createBean():
  for (BeanPostProcessor bpp : getBeanPostProcessors()) {
      bean = bpp.postProcessBeforeInitialization(bean, beanName);
  }
  invokeInitMethods(bean, bd);
  for (BeanPostProcessor bpp : getBeanPostProcessors()) {
      bean = bpp.postProcessAfterInitialization(bean, beanName);
  }
  ```

- [ ] **Implement `ConfigurableListableBeanFactory.destroySingletons()`**

  Iterate all singletons, call destroy callbacks in reverse registration order.

  ```java
  public void destroySingletons() {
      // Reverse: beans registered last should be destroyed first (LIFO — matches creation deps)
      List<String> names = new ArrayList<>(disposableBeans.keySet());
      Collections.reverse(names);
      for (String name : names) {
          destroySingleton(name);
      }
  }

  private void destroySingleton(String name) {
      singletonObjects.remove(name); // remove from cache
      DisposableBean disposable = disposableBeans.remove(name);
      if (disposable != null) {
          try {
              disposable.destroy();
          } catch (Exception ex) {
              log.warn("Destroy method on bean '{}' threw an exception", name, ex);
              // swallow — other beans must still be destroyed
          }
      }
  }
  ```

  Hook this up to a `close()` method on the context so the JVM shutdown hook can call it:

  ```java
  // In ClassPathXmlApplicationContext (Phase 2):
  public void registerShutdownHook() {
      Runtime.getRuntime().addShutdownHook(new Thread(this::close));
  }
  public void close() {
      getBeanFactory().destroySingletons();
  }
  ```

---

## Phase 2 — ApplicationContext

> **Mirrors:** Spring 1.1 – 1.2 (2004–2005)
> **Duration:** 2–3 weeks
> **Goal:** Upgrade BeanFactory to ApplicationContext: events, i18n, resource loading, BPP auto-detection

### Sprint 2.1 — ApplicationContext interface and hierarchy

- [ ] **Define `ApplicationContext` interface**

  Extends `BeanFactory` + adds `getEnvironment()`, `publishEvent()`, `getMessage()`, `getResource()`.

  ```java
  public interface ApplicationContext extends BeanFactory, 
          ApplicationEventPublisher, MessageSource, ResourceLoader {
      String getId();
      ApplicationContext getParent();
      Environment getEnvironment();
  }
  ```

- [ ] **Implement `ClassPathXmlApplicationContext`**

  Constructor accepts `String... configLocations`. Calls `refresh()` to boot the container.
  The bulk of the logic lives in `AbstractApplicationContext.refresh()` — a Template Method pattern.

  ```java
  public ClassPathXmlApplicationContext(String... configLocations) {
      this.configLocations = configLocations;
      refresh();
  }

  // In AbstractApplicationContext — the template method (never override, only extend hooks):
  public synchronized void refresh() {
      // 1. Create/obtain the internal BeanFactory
      ConfigurableListableBeanFactory beanFactory = obtainFreshBeanFactory();

      // 2. Load bean definitions from XML (calls XmlBeanDefinitionReader)
      loadBeanDefinitions(beanFactory);

      // 3. Find and register all BeanDefinitionRegistryPostProcessors, then invoke them
      invokeBeanFactoryPostProcessors(beanFactory);

      // 4. Find and register BeanPostProcessor beans (order matters: PriorityOrdered first)
      registerBeanPostProcessors(beanFactory);

      // 5. Pre-instantiate all non-lazy singletons
      beanFactory.preInstantiateSingletons();

      // 6. Publish ContextRefreshedEvent to all listeners
      publishEvent(new ContextRefreshedEvent(this));
  }

  // Subclass hook — ClassPathXmlApplicationContext overrides this:
  protected abstract void loadBeanDefinitions(ConfigurableListableBeanFactory beanFactory);
  ```

  ```java
  // In ClassPathXmlApplicationContext:
  @Override
  protected void loadBeanDefinitions(ConfigurableListableBeanFactory beanFactory) {
      XmlBeanDefinitionReader reader = new XmlBeanDefinitionReader((BeanDefinitionRegistry) beanFactory);
      reader.loadBeanDefinitions(configLocations); // uses classpath: resources
  }
  ```

- [ ] **💡 Parent context for hierarchical lookup**

  `getBean()` checks own context, then delegates to parent if not found. Key for web app root vs servlet context split.

  ```java
  public Object getBean(String name) {
      if (containsBean(name)) return super.getBean(name);
      if (parent != null)     return parent.getBean(name);
      throw new NoSuchBeanDefinitionException(name);
  }
  ```

---

### Sprint 2.2 — Events and MessageSource

- [ ] **Implement application event system**

  `ApplicationEvent` base class. `ApplicationListener<E>` interface. Context publishes to all matching listeners
  via `SimpleApplicationEventMulticaster`.

  ```java
  public abstract class ApplicationEvent extends EventObject {
      private final long timestamp = System.currentTimeMillis();
      public ApplicationEvent(Object source) { super(source); }
  }

  public interface ApplicationListener<E extends ApplicationEvent> extends EventListener {
      void onApplicationEvent(E event);
  }
  ```

  ```java
  // SimpleApplicationEventMulticaster — holds all listeners and dispatches events:
  public class SimpleApplicationEventMulticaster {
      private final List<ApplicationListener<?>> listeners = new ArrayList<>();

      public void addApplicationListener(ApplicationListener<?> listener) {
          listeners.add(listener);
      }

      @SuppressWarnings({"unchecked", "rawtypes"})
      public void multicastEvent(ApplicationEvent event) {
          for (ApplicationListener listener : getApplicationListeners(event)) {
              try {
                  listener.onApplicationEvent(event);
              } catch (Exception ex) {
                  // 🐛 isolate — do not let one bad listener stop others
                  log.error("Listener {} threw on event {}", listener, event, ex);
              }
          }
      }

      private List<ApplicationListener<?>> getApplicationListeners(ApplicationEvent event) {
          // Filter by generic type: listener's E must be assignable from event.getClass()
          return listeners.stream()
              .filter(l -> supportsEvent(l, event))
              .toList();
      }

      private boolean supportsEvent(ApplicationListener<?> listener, ApplicationEvent event) {
          // Use ResolvableType or inspect generic superclass to get E
          Type genericInterface = listener.getClass().getGenericInterfaces()[0];
          if (genericInterface instanceof ParameterizedType pt) {
              Type eventType = pt.getActualTypeArguments()[0];
              return ((Class<?>) eventType).isAssignableFrom(event.getClass());
          }
          return true; // raw listener — gets all events
      }
  }
  ```

  Hook up in `AbstractApplicationContext`:

  ```java
  // In refresh(), after registerBeanPostProcessors:
  this.applicationEventMulticaster = new SimpleApplicationEventMulticaster();
  // Register all ApplicationListener beans found in the context:
  getBeansOfType(ApplicationListener.class).values()
      .forEach(applicationEventMulticaster::addApplicationListener);

  // publishEvent() delegate:
  public void publishEvent(ApplicationEvent event) {
      applicationEventMulticaster.multicastEvent(event);
  }
  ```

- [ ] **🐛 Listener exception isolation**

  A failing listener must not prevent other listeners from receiving the event.

  ```java
  for (ApplicationListener listener : getApplicationListeners(event)) {
      try {
          listener.onApplicationEvent(event);
      } catch (Exception ex) {
          log.error("Listener {} threw exception for event {}", listener, event, ex);
          // do NOT rethrow — other listeners must still run
      }
  }
  ```

- [ ] **Implement `ResourceBundleMessageSource`**

  Load `.properties` files per locale. Use `MessageFormat` for argument substitution.

  ```java
  public String getMessage(String code, Object[] args, Locale locale) {
      ResourceBundle bundle = ResourceBundle.getBundle(basename, locale);
      String pattern = bundle.getString(code);
      // 🐛 MessageFormat is NOT thread-safe — create per call:
      return new MessageFormat(pattern, locale).format(args);
  }
  ```

---

### Sprint 2.3 — Resource abstraction

- [ ] **Define `Resource` interface**

  Abstracts `InputStream` source — classpath, file, URL.

  ```java
  public interface Resource {
      InputStream getInputStream() throws IOException;
      boolean exists();
      String getDescription();
      URL getURL() throws IOException;
  }
  ```

- [ ] **Implement `ClassPathResource`, `FileSystemResource`, `UrlResource`**

  `ResourceLoader.getResource(location)` dispatches by prefix.

  ```java
  public Resource getResource(String location) {
      if (location.startsWith("classpath:"))
          return new ClassPathResource(location.substring(10), getClassLoader());
      if (location.startsWith("file:"))
          return new FileSystemResource(location.substring(5));
      try { return new UrlResource(new URL(location)); }
      catch (MalformedURLException e) { /* fall through */ }
      return new ClassPathResource(location, getClassLoader());
  }
  ```

  Minimal implementations:

  ```java
  public class ClassPathResource implements Resource {
      private final String path;
      private final ClassLoader classLoader;

      public ClassPathResource(String path, ClassLoader cl) {
          this.path = path.startsWith("/") ? path.substring(1) : path;
          this.classLoader = cl != null ? cl : Thread.currentThread().getContextClassLoader();
      }

      @Override public InputStream getInputStream() {
          InputStream is = classLoader.getResourceAsStream(path);
          if (is == null) throw new FileNotFoundException("Classpath resource not found: " + path);
          return is;
      }
      @Override public boolean exists() { return classLoader.getResource(path) != null; }
      @Override public String getDescription() { return "classpath:" + path; }
  }

  public class FileSystemResource implements Resource {
      private final File file;

      public FileSystemResource(String path) { this.file = new File(path); }

      @Override public InputStream getInputStream() throws IOException { return new FileInputStream(file); }
      @Override public boolean exists() { return file.exists(); }
      @Override public String getDescription() { return "file:" + file.getAbsolutePath(); }
  }
  ```

  Integrate with `XmlBeanDefinitionReader` so it loads via classpath:

  ```java
  // Change XmlBeanDefinitionReader.loadBeanDefinitions to accept Resource:
  public int loadBeanDefinitions(Resource resource) {
      try (InputStream is = resource.getInputStream()) {
          // ... existing DOM parse logic
      }
  }

  // The string overload converts to a Resource first:
  public int loadBeanDefinitions(String location) {
      Resource resource = resourceLoader.getResource(location);
      return loadBeanDefinitions(resource);
  }
  ```

- [ ] **🔧 Introduce `Aware` interfaces**

  `BeanNameAware`, `BeanFactoryAware`, `ApplicationContextAware` — inject container references during init.

  ```java
  if (bean instanceof BeanNameAware bna)           bna.setBeanName(beanName);
  if (bean instanceof BeanFactoryAware bfa)        bfa.setBeanFactory(this);
  if (bean instanceof ApplicationContextAware aca) aca.setApplicationContext(this);
  // call these BEFORE postProcessBeforeInitialization
  ```

---

## Phase 3 — AOP Framework

> **Mirrors:** Spring 2.0 (October 2006)
> **Duration:** 3–4 weeks
> **Goal:** Proxy-based AOP: JDK proxies, CGLIB, pointcuts, advice, auto-proxy creator

### Sprint 3.1 — Core AOP abstractions

- [ ] **Define AOP interfaces**

  `Advice`, `Pointcut` (ClassFilter + MethodMatcher), `Advisor` (Pointcut + Advice), `MethodInterceptor`.

  ```java
  // Marker — all advice types implement this:
  public interface Advice {}

  // ClassFilter narrows which classes an Advisor applies to:
  public interface ClassFilter {
      boolean matches(Class<?> clazz);
      ClassFilter TRUE = clazz -> true; // match everything
  }

  // MethodMatcher narrows which methods an Advisor applies to:
  public interface MethodMatcher {
      boolean matches(Method method, Class<?> targetClass);
      MethodMatcher TRUE = (m, c) -> true;
  }

  // Pointcut = ClassFilter + MethodMatcher together:
  public interface Pointcut {
      ClassFilter  getClassFilter();
      MethodMatcher getMethodMatcher();
      Pointcut TRUE = new Pointcut() {
          public ClassFilter  getClassFilter()  { return ClassFilter.TRUE; }
          public MethodMatcher getMethodMatcher() { return MethodMatcher.TRUE; }
      };
  }

  // Advisor ties a Pointcut to an Advice:
  public interface Advisor {
      Pointcut getPointcut();
      Advice   getAdvice();
  }

  // AOP Alliance interceptor — the advice actually runs here:
  public interface MethodInterceptor extends Advice {
      Object invoke(MethodInvocation invocation) throws Throwable;
  }

  // MethodInvocation carries the context through the interceptor chain:
  public interface MethodInvocation {
      Method   getMethod();
      Object[] getArguments();
      Object   getThis();           // the target (unwrapped) object
      Object   proceed() throws Throwable; // advance to next interceptor or real method
  }
  ```

- [ ] **Implement `ReflectiveMethodInvocation`**

  Walks the interceptor chain recursively. Calls the real method when the chain is exhausted.

  ```java
  public Object proceed() throws Throwable {
      if (currentInterceptorIndex == interceptors.size() - 1) {
          return method.invoke(target, arguments); // real call
      }
      MethodInterceptor interceptor = interceptors.get(++currentInterceptorIndex);
      return interceptor.invoke(this); // delegate to next
  }
  ```

---

### Sprint 3.2 — JDK dynamic proxy

- [ ] **Build `JdkDynamicAopProxy`**

  Implements `InvocationHandler`. For each method call: find matching advisors, build interceptor chain, call `proceed()`.

  ```java
  public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
      List<MethodInterceptor> chain = getInterceptorsForMethod(method, targetClass);
      if (chain.isEmpty()) {
          return method.invoke(target, args); // no advice — direct call
      }
      return new ReflectiveMethodInvocation(target, method, args, chain).proceed();
  }
  ```

- [ ] **🐛 Document the self-invocation limitation**

  `this.methodB()` inside a Spring bean bypasses the proxy. Write a failing test that demonstrates it.

  ```java
  @Test
  void selfInvocationBypassesProxy() {
      // serviceProxy.methodA() -> internally calls this.methodB()
      // methodB() advice is NOT applied — this is expected, document it
      assertThat(advice.wasInvoked()).isFalse(); // documents the known limitation
  }
  ```

---

### Sprint 3.3 — CGLIB proxy

- [ ] **Build `CglibAopProxy` for class-based proxies**

  Use `net.sf.cglib.proxy.Enhancer` to subclass the target. Intercept all non-final methods.

  ```java
  Enhancer enhancer = new Enhancer();
  enhancer.setSuperclass(targetClass);
  enhancer.setCallback(new DynamicAdvisedInterceptor(advisors, target));
  return enhancer.create();
  ```

- [ ] **🐛 Constructor invoked twice with CGLIB**

  CGLIB creates a subclass and must invoke the constructor. Avoid side effects in constructors, or use objenesis.

  ```java
  // Use objenesis to instantiate without calling constructor:
  ObjenesisStd objenesis = new ObjenesisStd();
  Object instance = objenesis.newInstance(enhancer.createClass());
  ```

---

### Sprint 3.4 — Pointcut matching and @AspectJ

- [ ] **Implement `NameMatchMethodPointcut`**

  Match methods by name pattern with `*` wildcard.

  ```java
  public boolean matches(Method method, Class<?> targetClass) {
      for (String pattern : mappedNames) {
          if (PatternMatchUtils.simpleMatch(pattern, method.getName())) return true;
      }
      return false;
  }
  ```

- [ ] **Implement `AspectJExpressionPointcut`**

  Parse `execution(* com.example.service.*.*(..))` using AspectJ's `PointcutParser`.

  ```java
  PointcutParser parser = PointcutParser
      .getPointcutParserSupportingSpecifiedPrimitivesAndUsingContextClassloaderForResolution(
          PointcutPrimitive.EXECUTION, ...);
  PointcutExpression expr = parser.parsePointcutExpression(expression);
  boolean matches = expr.couldMatchJoinPointsInType(targetClass);
  ```

- [ ] **💡 Cache pointcut decisions per method**

  Pointcut matching is called on every method invocation. Cache the boolean result per Method object.

  ```java
  private final Map<Method, Boolean> methodCache = new ConcurrentHashMap<>();

  public boolean matches(Method method, Class<?> targetClass) {
      return methodCache.computeIfAbsent(method, m -> doMatch(m, targetClass));
  }
  ```

- [ ] **Build `AbstractAutoProxyCreator` as BeanPostProcessor**

  After each bean initializes, check if any Advisor applies. If yes, wrap in proxy.
  Choose JDK proxy if the bean implements at least one interface; CGLIB otherwise.

  ```java
  @Override
  public Object postProcessAfterInitialization(Object bean, String beanName) {
      // Avoid proxying infrastructure beans (BeanPostProcessors, Advisors themselves)
      if (isInfrastructureClass(bean.getClass())) return bean;

      List<Advisor> advisors = findEligibleAdvisors(bean.getClass());
      if (advisors.isEmpty()) return bean;

      return createProxy(bean, beanName, advisors);
  }

  private Object createProxy(Object target, String beanName, List<Advisor> advisors) {
      ProxyFactory factory = new ProxyFactory();
      factory.setTarget(target);
      factory.addAdvisors(advisors);

      // Choose proxy type:
      Class<?>[] interfaces = target.getClass().getInterfaces();
      if (interfaces.length > 0) {
          factory.setInterfaces(interfaces);
          return factory.getJdkProxy();     // uses InvocationHandler
      } else {
          return factory.getCglibProxy();   // subclasses the class
      }
  }

  // findEligibleAdvisors: pull all Advisor beans from the context, filter by pointcut match:
  private List<Advisor> findEligibleAdvisors(Class<?> targetClass) {
      List<Advisor> allAdvisors = getBeansOfType(Advisor.class).values().stream().toList();
      return allAdvisors.stream()
          .filter(a -> a.getPointcut().getClassFilter().matches(targetClass))
          .toList();
  }

  private boolean isInfrastructureClass(Class<?> clazz) {
      return Advice.class.isAssignableFrom(clazz)
          || Advisor.class.isAssignableFrom(clazz)
          || BeanPostProcessor.class.isAssignableFrom(clazz);
  }
  ```

- [ ] **Support `@Aspect`, `@Before`, `@After`, `@Around`**

  Scan `@Aspect` beans. Reflect on methods annotated with advice annotations. Register as Advisors.

  ```java
  for (Method method : aspectClass.getMethods()) {
      if (method.isAnnotationPresent(Before.class)) {
          String pointcutExpr = method.getAnnotation(Before.class).value();
          advisors.add(new AspectJMethodBeforeAdvice(method, pointcutExpr, aspectInstance));
      }
  }
  ```

---

## Phase 4 — Annotation-Driven Configuration

> **Mirrors:** Spring 2.5 (Nov 2007) + Spring 3.0 (Dec 2009)
> **Duration:** 3 weeks
> **Goal:** Replace XML with annotations: @Component scanning, @Autowired, @Configuration/@Bean, SpEL

### Sprint 4.1 — Classpath scanning

- [ ] **Implement classpath scanner**

  Walk the classpath for `.class` files under `basePackage`. Use ASM `ClassReader` to read annotations without loading the class.

  ```java
  // Using ASM to read annotations without class-loading:
  ClassReader reader = new ClassReader(inputStream);
  AnnotationDetectingClassVisitor visitor = new AnnotationDetectingClassVisitor();
  reader.accept(visitor, ClassReader.SKIP_CODE);
  if (visitor.hasAnnotation(Component.class)) {
      // register as BeanDefinition
  }
  ```

  The file-walking part — convert `basePackage` to a directory path, recurse into jars/dirs:

  ```java
  public Set<Class<?>> scan(String basePackage) {
      String packagePath = basePackage.replace('.', '/');
      Enumeration<URL> resources = classLoader.getResources(packagePath);
      Set<Class<?>> candidates = new LinkedHashSet<>();

      while (resources.hasMoreElements()) {
          URL url = resources.nextElement();
          if ("file".equals(url.getProtocol())) {
              // Filesystem directory — walk .class files recursively
              scanDirectory(new File(url.toURI()), basePackage, candidates);
          } else if ("jar".equals(url.getProtocol())) {
              // JAR — iterate JarEntry names
              JarFile jar = ((JarURLConnection) url.openConnection()).getJarFile();
              jar.stream()
                  .filter(e -> e.getName().startsWith(packagePath) && e.getName().endsWith(".class"))
                  .forEach(e -> tryLoadClass(e.getName(), candidates));
          }
      }
      return candidates;
  }

  private void scanDirectory(File dir, String packageName, Set<Class<?>> out) {
      for (File file : Objects.requireNonNull(dir.listFiles())) {
          if (file.isDirectory()) {
              scanDirectory(file, packageName + "." + file.getName(), out);
          } else if (file.getName().endsWith(".class")) {
              String className = packageName + "." + file.getName().replace(".class", "");
              tryLoadClass(className, out);
          }
      }
  }

  private void tryLoadClass(String className, Set<Class<?>> out) {
      try {
          Class<?> clazz = classLoader.loadClass(className.replace('/', '.').replace(".class", ""));
          if (isComponentCandidate(clazz)) out.add(clazz);
      } catch (ClassNotFoundException | NoClassDefFoundError ignored) {}
  }
  ```

  Convert a scanned class into a `BeanDefinition` with a default bean name:

  ```java
  // Default name: "UserService" → "userService" (lower-case first letter)
  private String generateBeanName(Class<?> clazz) {
      String simpleName = clazz.getSimpleName();
      return Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
  }
  ```

- [ ] **Support meta-annotations (`@Service`, `@Repository`, `@Controller`)**

  These are all `@Component`-based. Check the annotation's own annotations recursively.

  ```java
  private boolean isComponentCandidate(Class<?> clazz) {
      if (clazz.isAnnotationPresent(Component.class)) return true;
      for (Annotation ann : clazz.getAnnotations()) {
          if (ann.annotationType().isAnnotationPresent(Component.class)) return true;
      }
      return false;
  }
  ```

- [ ] **🐛 Limit scan to basePackage only**

  Without filtering, you'll scan the entire JDK classpath.

  ```java
  // Filter: only process paths that match basePackage
  String packagePath = basePackage.replace('.', '/');
  Enumeration<URL> resources = classLoader.getResources(packagePath);
  // Only walk directories/JARs under this package path
  ```

---

### Sprint 4.2 — @Autowired injection

- [ ] **Build `AutowiredAnnotationBeanPostProcessor`**

  As a `BeanPostProcessor`, scan fields and methods for `@Autowired`. Resolve and inject dependencies.

  ```java
  @Override
  public Object postProcessBeforeInitialization(Object bean, String name) {
      Class<?> clazz = bean.getClass();
      for (Field field : clazz.getDeclaredFields()) {
          if (field.isAnnotationPresent(Autowired.class)) {
              Object dependency = resolveDependency(field.getType(), field.getName());
              field.setAccessible(true);
              field.set(bean, dependency);
          }
      }
      return bean;
  }
  ```

- [ ] **Resolve by type, then by name**

  Multiple beans of same type: use `@Qualifier` or `@Primary` to disambiguate.

  ```java
  private Object resolveDependency(Class<?> type, String fieldName) {
      Map<String, Object> candidates = getBeansOfType(type);
      if (candidates.size() == 1) return candidates.values().iterator().next();
      // check @Primary first
      Optional<Object> primary = candidates.values().stream()
          .filter(b -> b.getClass().isAnnotationPresent(Primary.class))
          .findFirst();
      if (primary.isPresent()) return primary.get();
      // fall back to matching name
      if (candidates.containsKey(fieldName)) return candidates.get(fieldName);
      throw new NoUniqueBeanDefinitionException(type, candidates.keySet());
  }
  ```

---

### Sprint 4.3 — @Configuration and @Bean

- [ ] **Build `ConfigurationClassPostProcessor`**

  A `BeanDefinitionRegistryPostProcessor`. Find all `@Configuration` classes and process their `@Bean` methods.
  This runs during `invokeBeanFactoryPostProcessors()` in `refresh()`, before any beans are instantiated.

  ```java
  // BeanDefinitionRegistryPostProcessor — runs before regular BeanFactoryPostProcessors:
  public interface BeanDefinitionRegistryPostProcessor extends BeanFactoryPostProcessor {
      void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry);
  }

  public class ConfigurationClassPostProcessor implements BeanDefinitionRegistryPostProcessor {
      @Override
      public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
          // Find all @Configuration beans already registered (from XML or component scan)
          for (String name : registry.getBeanDefinitionNames()) {
              BeanDefinition bd = registry.getBeanDefinition(name);
              Class<?> clazz = Class.forName(bd.getBeanClassName());
              if (clazz.isAnnotationPresent(Configuration.class)) {
                  processConfigurationClass(clazz, name, registry);
              }
          }
      }

      private void processConfigurationClass(Class<?> configClass, String configBeanName,
                                             BeanDefinitionRegistry registry) {
          for (Method method : configClass.getMethods()) {
              if (!method.isAnnotationPresent(Bean.class)) continue;

              BeanDefinition bd = new BeanDefinition();
              bd.setFactoryBeanName(configBeanName);      // the @Configuration bean's name
              bd.setFactoryMethodName(method.getName());  // the @Bean method to call
              bd.setBeanClassName(method.getReturnType().getName());
              // Bean name from @Bean(name=...) or default to method name:
              String beanName = method.getAnnotation(Bean.class).name().length > 0
                  ? method.getAnnotation(Bean.class).name()[0]
                  : method.getName();
              registry.registerBeanDefinition(beanName, bd);
          }
      }
  }
  ```

  When `AbstractAutowireCapableBeanFactory.instantiate()` sees a `factoryMethodName`, it calls the method
  on the factory bean instead of using a constructor:

  ```java
  // In instantiate() — factory method path:
  if (bd.getFactoryMethodName() != null) {
      Object factoryBean = getBean(bd.getFactoryBeanName()); // the @Configuration instance
      Method factoryMethod = factoryBean.getClass().getMethod(bd.getFactoryMethodName());
      // Resolve @Bean method parameters via dependency injection:
      Object[] args = resolveFactoryMethodArgs(factoryMethod);
      return factoryMethod.invoke(factoryBean, args);
  }

  private Object[] resolveFactoryMethodArgs(Method method) {
      return Arrays.stream(method.getParameters())
          .map(p -> getBean(p.getType()))  // resolve each param by type
          .toArray();
  }
  ```

- [ ] **💡 CGLIB-proxy @Configuration classes for singleton guarantee**

  A `@Bean` method called directly from another `@Bean` method must return the cached singleton, not a new instance.

  ```java
  // Without CGLIB:
  @Configuration class AppConfig {
      @Bean DataSource dataSource() { return new HikariDataSource(); }
      @Bean UserRepo  userRepo()    { return new UserRepo(dataSource()); } 
      // ^ dataSource() called directly = NEW instance each time (wrong!)
  }
  // With CGLIB proxy on AppConfig: dataSource() is intercepted, returns cached singleton ✓
  ```

- [ ] **Support `@Value` property placeholders**

  `@Value("${db.url}")` resolved via `PropertySourcesPlaceholderConfigurer`.

  ```java
  // In AutowiredAnnotationBeanPostProcessor, also handle @Value:
  if (field.isAnnotationPresent(Value.class)) {
      String expr = field.getAnnotation(Value.class).value();
      Object value = resolveValue(expr); // "${...}" → property, "#{...}" → SpEL
      field.setAccessible(true);
      field.set(bean, convertIfNecessary(value, field.getType()));
  }
  ```

- [ ] **🔧 Implement basic SpEL parser**

  Start with `${placeholder}`, then add `#{expression}` for property access and simple arithmetic.

  ```java
  // Keywords: ExpressionParser, StandardEvaluationContext, SpelExpressionParser
  ExpressionParser parser = new SpelExpressionParser();
  Expression exp = parser.parseExpression("systemProperties['java.version']");
  String javaVersion = (String) exp.getValue(context);
  ```

---

## Phase 5 — Spring Web MVC

> **Mirrors:** Spring 3.1 – 4.3 (2011–2016)
> **Duration:** 4–5 weeks
> **Goal:** DispatcherServlet, handler mapping, argument resolution, view resolution, @RestController, CORS

### Sprint 5.1 — DispatcherServlet core

- [ ] **Extend `HttpServlet` as `DispatcherServlet`**

  Central dispatcher. Delegate to: `HandlerMapping` → `HandlerAdapter` → `ViewResolver`.
  First define the key SPI interfaces:

  ```java
  // HandlerMapping: maps a request to a handler object (usually a HandlerMethod):
  public interface HandlerMapping {
      HandlerExecutionChain getHandler(HttpServletRequest request) throws Exception;
  }

  // HandlerAdapter: knows how to invoke a specific handler type:
  public interface HandlerAdapter {
      boolean supports(Object handler);
      ModelAndView handle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception;
  }

  // ViewResolver: resolves a logical view name to a View:
  public interface ViewResolver {
      View resolveViewName(String viewName, Locale locale) throws Exception;
  }

  // View: renders model to response:
  public interface View {
      void render(Map<String, ?> model, HttpServletRequest req, HttpServletResponse res) throws Exception;
  }
  ```

  The dispatch loop — iterate through all registered HandlerMappings and HandlerAdapters:

  ```java
  @Override
  protected void service(HttpServletRequest req, HttpServletResponse res)
          throws ServletException, IOException {
      try {
          doDispatch(req, res);
      } catch (Exception ex) {
          processHandlerException(req, res, null, ex);
      }
  }

  protected void doDispatch(HttpServletRequest req, HttpServletResponse res) throws Exception {
      HandlerExecutionChain mappedHandler = null;

      // 1. Find handler
      for (HandlerMapping hm : handlerMappings) {
          mappedHandler = hm.getHandler(req);
          if (mappedHandler != null) break;
      }
      if (mappedHandler == null) { res.sendError(404); return; }

      // 2. Find adapter that supports this handler type
      Object handler = mappedHandler.getHandler();
      HandlerAdapter ha = getHandlerAdapter(handler);

      // 3. Invoke handler
      ModelAndView mv = ha.handle(req, res, handler);

      // 4. Resolve view (null means @ResponseBody was used — already written)
      if (mv != null) {
          View view = viewResolvers.stream()
              .map(vr -> vr.resolveViewName(mv.getViewName(), req.getLocale()))
              .filter(Objects::nonNull).findFirst()
              .orElseThrow(() -> new ServletException("No view found: " + mv.getViewName()));
          view.render(mv.getModel(), req, res);
      }
  }
  ```

- [ ] **Initialize strategies on `init()`**

  Detect `HandlerMapping`, `HandlerAdapter`, `ViewResolver`, `HandlerExceptionResolver` beans from WebApplicationContext.

  ```java
  @Override
  public void init() {
      WebApplicationContext wac = createWebApplicationContext();
      this.handlerMappings    = wac.getBeansOfType(HandlerMapping.class);
      this.handlerAdapters    = wac.getBeansOfType(HandlerAdapter.class);
      this.viewResolvers      = wac.getBeansOfType(ViewResolver.class);
      this.exceptionResolvers = wac.getBeansOfType(HandlerExceptionResolver.class);
  }
  ```

---

### Sprint 5.2 — @RequestMapping handler mapping

- [ ] **Build `RequestMappingHandlerMapping`**

  At startup, scan all `@Controller` beans. Build a `Map<RequestMappingInfo, HandlerMethod>`.

  ```java
  public class RequestMappingInfo {
      private final Set<String> patterns;    // "/users/{id}"
      private final Set<HttpMethod> methods; // GET, POST
      // matching logic: antPathMatch + method filter
  }
  ```

- [ ] **Support path variables `{id}`**

  Use `AntPathMatcher` to match `/users/{id}` against `/users/42`. Extract template variables.

  ```java
  AntPathMatcher matcher = new AntPathMatcher();
  if (matcher.match("/users/{id}", requestPath)) {
      Map<String, String> vars = matcher.extractUriTemplateVariables("/users/{id}", requestPath);
      // vars = {"id": "42"}
  }
  ```

- [ ] **🐛 Ambiguous mapping resolution**

  `/users/{id}` and `/users/me` both match `GET /users/me`. Literal path wins over pattern.

  ```java
  // Score a mapping: more literals = higher score; fewer wildcards = higher score
  private int specificity(String pattern, String path) {
      if (!pattern.contains("{") && !pattern.contains("*")) return Integer.MAX_VALUE; // exact
      return pattern.length() - countWildcardChars(pattern); // longer literal sections = higher
  }
  ```

---

### Sprint 5.3 — Method argument resolution

- [ ] **Define `HandlerMethodArgumentResolver` SPI**

  ```java
  public interface HandlerMethodArgumentResolver {
      boolean supportsParameter(MethodParameter param);
      Object  resolveArgument(MethodParameter param, HttpServletRequest req,
                               HttpServletResponse res, ModelAndView mv) throws Exception;
  }
  ```

  Composite resolver iterates the list and delegates — this is how `RequestMappingHandlerAdapter`
  uses them internally:

  ```java
  public class HandlerMethodArgumentResolverComposite implements HandlerMethodArgumentResolver {
      private final List<HandlerMethodArgumentResolver> resolvers = new ArrayList<>();

      public void addResolver(HandlerMethodArgumentResolver resolver) {
          resolvers.add(resolver);
      }

      @Override
      public boolean supportsParameter(MethodParameter param) {
          return resolvers.stream().anyMatch(r -> r.supportsParameter(param));
      }

      @Override
      public Object resolveArgument(MethodParameter param, HttpServletRequest req,
                                    HttpServletResponse res, ModelAndView mv) throws Exception {
          return resolvers.stream()
              .filter(r -> r.supportsParameter(param))
              .findFirst()
              .orElseThrow(() -> new IllegalStateException("No resolver for " + param))
              .resolveArgument(param, req, res, mv);
      }
  }
  ```

  `MethodParameter` wraps a `Parameter` + its position so resolvers can inspect both annotation and type:

  ```java
  public class MethodParameter {
      private final Method    method;
      private final int       parameterIndex;
      private final Parameter parameter;   // java.lang.reflect.Parameter

      public <A extends Annotation> A getParameterAnnotation(Class<A> annotationType) {
          return parameter.getAnnotation(annotationType);
      }
      public boolean hasParameterAnnotation(Class<? extends Annotation> type) {
          return parameter.isAnnotationPresent(type);
      }
      public Class<?> getParameterType() { return parameter.getType(); }
  }
  ```

- [ ] **Implement core resolvers**

  | Resolver | What it handles |
  |---|---|
  | `PathVariableMethodArgumentResolver` | `@PathVariable String id` |
  | `RequestParamMethodArgumentResolver` | `@RequestParam String q` |
  | `RequestBodyMethodArgumentResolver` | `@RequestBody User u` via Jackson |
  | `ModelAttributeMethodArgumentResolver` | `@ModelAttribute` form binding |
  | `ServletRequestMethodArgumentResolver` | Raw `HttpServletRequest` param |

  ```java
  // RequestBody example:
  if (param.hasParameterAnnotation(RequestBody.class)) {
      ObjectMapper mapper = new ObjectMapper();
      return mapper.readValue(request.getInputStream(), param.getParameterType());
  }
  ```

---

### Sprint 5.4 — Data binding and validation

- [ ] **Bind request params to model objects**

  `WebDataBinder`: for each field in the target object, look for a matching request parameter. Apply type conversion.

  ```java
  WebDataBinder binder = new WebDataBinder(targetObject, "user");
  binder.bind(new MutablePropertyValues(request.getParameterMap()));
  ```

- [ ] **Integrate Bean Validation (`@Valid`)**

  When a parameter has `@Valid`, run `javax.validation.Validator` after binding.

  ```java
  if (param.hasParameterAnnotation(Valid.class)) {
      Set<ConstraintViolation<Object>> violations = validator.validate(boundObject);
      if (!violations.isEmpty()) {
          bindingResult.addAllErrors(toSpringErrors(violations));
      }
  }
  ```

- [ ] **🐛 Binding failure vs validation failure distinction**

  Non-numeric string → int field = binding error (added to BindingResult without exception). Don't throw.

  ```java
  try {
      binder.bind(propertyValues);
  } catch (PropertyAccessException ex) {
      // Convert to FieldError and add to BindingResult — do NOT rethrow
      bindingResult.addError(new FieldError(objectName, ex.getPropertyName(), ex.getMessage()));
  }
  ```

---

### Sprint 5.5 — Exception handling and @RestController

- [ ] **`@ExceptionHandler` support**

  In `HandlerExceptionResolver`, look for `@ExceptionHandler` methods on the controller first, then `@ControllerAdvice` beans.

  ```java
  // Controller-local takes precedence over @ControllerAdvice
  Method handler = findExceptionHandlerMethod(exception, controller.getClass());
  if (handler == null) handler = findExceptionHandlerMethod(exception, controllerAdvice.getClass());
  ```

- [ ] **`@RestController` shortcut**

  `@RestController` = `@Controller` + `@ResponseBody`. Skip view resolution; serialize return value directly.

  ```java
  if (handlerMethod.hasMethodAnnotation(ResponseBody.class)
      || handlerMethod.getBeanType().isAnnotationPresent(RestController.class)) {
      // write directly to response body via HttpMessageConverter
      messageConverter.write(returnValue, mediaType, response);
      return null; // no ModelAndView needed
  }
  ```

---

## Phase 6 — Data Access and Transactions

> **Mirrors:** Spring 4.0 – 5.0 (2013–2017)
> **Duration:** 3 weeks
> **Goal:** JdbcTemplate, DataAccessException hierarchy, @Transactional, propagation behaviors, ThreadLocal sync

### Sprint 6.1 — JdbcTemplate

- [ ] **Build `JdbcTemplate` core**

  Wraps `DataSource`. Handles connection lifecycle, PreparedStatement, ResultSet, and cleanup.

  ```java
  public <T> T query(String sql, Object[] args, ResultSetExtractor<T> extractor) throws DataAccessException {
      Connection con = DataSourceUtils.getConnection(dataSource);
      try (PreparedStatement ps = con.prepareStatement(sql)) {
          setArguments(ps, args);
          try (ResultSet rs = ps.executeQuery()) {
              return extractor.extractData(rs);
          }
      } catch (SQLException ex) {
          throw translateException("query", sql, ex);
      } finally {
          DataSourceUtils.releaseConnection(con, dataSource);
      }
  }
  ```

- [ ] **`RowMapper<T>` for single-row and list queries**

  ```java
  public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
      return query(sql, args, rs -> {
          List<T> results = new ArrayList<>();
          int rowNum = 0;
          while (rs.next()) results.add(rowMapper.mapRow(rs, rowNum++));
          return results;
      });
  }
  ```

- [ ] **🐛 Connection leak on RowMapper exception**

  If `RowMapper.mapRow()` throws, connection must still be released.

  ```java
  // DataSourceUtils.releaseConnection() in finally always runs.
  // But: if connection is transaction-bound, do NOT close it here —
  // only release it back to the transaction synchronization context.
  boolean transactionBound = TransactionSynchronizationManager.hasResource(dataSource);
  if (!transactionBound) DataSourceUtils.doReleaseConnection(con, dataSource);
  ```

---

### Sprint 6.2 — DataAccessException translation

- [ ] **Define the exception hierarchy**

  ```
  DataAccessException
  ├── DataIntegrityViolationException  (constraint, duplicate key)
  ├── DeadlockLoserDataAccessException
  ├── QueryTimeoutException
  ├── EmptyResultDataAccessException
  └── CannotAcquireLockException
  ```

- [ ] **`SQLErrorCodeSQLExceptionTranslator`**

  Map vendor-specific error codes to the hierarchy. Load mappings from `sql-error-codes.xml`.

  ```java
  // MySQL duplicate key = 1062
  // PostgreSQL unique violation = 23505
  // Oracle integrity constraint = 1
  public DataAccessException translate(String task, String sql, SQLException ex) {
      String[] codes = getErrorCodes(ex.getSQLState(), dataSource);
      if (Arrays.asList(codes).contains(String.valueOf(ex.getErrorCode()))) {
          return new DataIntegrityViolationException(buildMessage(task, sql, ex), ex);
      }
      return new UncategorizedSQLException(task, sql, ex);
  }
  ```

---

### Sprint 6.3 — Declarative transaction management

- [ ] **`PlatformTransactionManager` interface**

  ```java
  public interface PlatformTransactionManager {
      TransactionStatus getTransaction(TransactionDefinition def) throws TransactionException;
      void commit(TransactionStatus status)   throws TransactionException;
      void rollback(TransactionStatus status) throws TransactionException;
  }
  ```

- [ ] **`DataSourceTransactionManager`**

  Binds `Connection` to thread via `TransactionSynchronizationManager`. Commit/rollback the connection.

  ```java
  @Override
  public TransactionStatus getTransaction(TransactionDefinition def) {
      Connection con = dataSource.getConnection();
      con.setAutoCommit(false);
      TransactionSynchronizationManager.bindResource(dataSource, new ConnectionHolder(con));
      return new DefaultTransactionStatus(con, true, ...);
  }
  ```

- [ ] **`TransactionInterceptor` as AOP around advice**

  Before method: begin/join transaction. After: commit or rollback based on exception type.

  ```java
  @Override
  public Object invoke(MethodInvocation invocation) throws Throwable {
      TransactionInfo txInfo = createTransactionIfNecessary(invocation.getMethod());
      Object retVal;
      try {
          retVal = invocation.proceed();
          commitTransactionAfterReturning(txInfo);
      } catch (Throwable ex) {
          completeTransactionAfterThrowing(txInfo, ex); // rollback if applicable
          throw ex;
      }
      return retVal;
  }
  ```

- [ ] **🐛 Self-invocation bypasses @Transactional**

  `this.save()` inside a service doesn't go through the proxy. Write a test documenting this.

  ```java
  @Service class OrderService {
      public void placeOrder() {
          save(); // direct call — @Transactional on save() is IGNORED
      }
      @Transactional
      public void save() { ... }
  }
  // Fix options: inject self, use AspectJ load-time weaving, or refactor
  ```

- [ ] **Implement all 7 propagation behaviors**

  | Propagation | Behavior |
  |---|---|
  | `REQUIRED` | Join existing or start new |
  | `REQUIRES_NEW` | Suspend existing, start new |
  | `MANDATORY` | Must have existing, else throw |
  | `SUPPORTS` | Join if exists, no-tx if not |
  | `NOT_SUPPORTED` | Suspend existing, run without tx |
  | `NEVER` | Must have no existing, else throw |
  | `NESTED` | Savepoint within existing |

  The propagation logic lives in `DataSourceTransactionManager.getTransaction()`:

  ```java
  @Override
  public TransactionStatus getTransaction(TransactionDefinition def) {
      boolean existingTx = TransactionSynchronizationManager.hasResource(dataSource);

      switch (def.getPropagationBehavior()) {
          case REQUIRED:
              return existingTx ? joinExistingTransaction() : startNewTransaction(def);

          case REQUIRES_NEW:
              SuspendedResourcesHolder suspended = suspend(existingTx ? getCurrentTransaction() : null);
              try {
                  return startNewTransaction(def);
              } catch (Exception ex) {
                  resume(suspended);
                  throw ex;
              }

          case MANDATORY:
              if (!existingTx) throw new IllegalTransactionStateException(
                  "No existing transaction found for MANDATORY propagation");
              return joinExistingTransaction();

          case SUPPORTS:
              return existingTx ? joinExistingTransaction() : new DefaultTransactionStatus(null, false);

          case NOT_SUPPORTED:
              SuspendedResourcesHolder susp = suspend(existingTx ? getCurrentTransaction() : null);
              return new DefaultTransactionStatus(susp, false); // no active tx

          case NEVER:
              if (existingTx) throw new IllegalTransactionStateException(
                  "Existing transaction found for NEVER propagation");
              return new DefaultTransactionStatus(null, false);

          case NESTED:
              if (!existingTx) return startNewTransaction(def);
              // Use JDBC Savepoint:
              Connection con = getCurrentConnection();
              Savepoint sp = con.setSavepoint("NESTED_" + System.currentTimeMillis());
              return new DefaultTransactionStatus(con, false, sp); // track savepoint for rollback
      }
  }

  // Suspend: unbind current connection from ThreadLocal, save it for later:
  private SuspendedResourcesHolder suspend(TransactionStatus current) {
      if (current == null) return null;
      ConnectionHolder held = (ConnectionHolder) TransactionSynchronizationManager.unbindResource(dataSource);
      return new SuspendedResourcesHolder(held);
  }

  // Resume: rebind the suspended connection after REQUIRES_NEW completes:
  private void resume(SuspendedResourcesHolder suspended) {
      if (suspended != null) {
          TransactionSynchronizationManager.bindResource(dataSource, suspended.getConnectionHolder());
      }
  }
  ```

---

## Phase 7 — Reactive Programming (WebFlux)

> **Mirrors:** Spring 5.0 – 5.3 (September 2017–2020)
> **Duration:** 4–5 weeks
> **Goal:** Reactor Core from scratch, WebFlux router functions, reactive transaction binding via Reactor Context

### Sprint 7.1 — Reactive Streams implementation

- [ ] **Implement `Publisher<T>`, `Subscriber<T>`, `Subscription` from spec**

  Zero external dependencies. Implement the 9 rules of the Reactive Streams specification.

  ```java
  public interface Publisher<T> {
      void subscribe(Subscriber<? super T> subscriber);
  }
  public interface Subscriber<T> {
      void onSubscribe(Subscription s);
      void onNext(T item);
      void onError(Throwable t);
      void onComplete();
  }
  public interface Subscription {
      void request(long n); // backpressure
      void cancel();
  }
  ```

- [ ] **Build `Mono<T>` (0..1 values)**

  ```java
  public class Mono<T> implements Publisher<T> {
      public static <T> Mono<T> just(T value)     { return new MonoJust<>(value); }
      public static <T> Mono<T> empty()            { return new MonoEmpty<>(); }
      public static <T> Mono<T> error(Throwable t) { return new MonoError<>(t); }

      public <R> Mono<R> map(Function<T, R> mapper)           { return new MonoMap<>(this, mapper); }
      public <R> Mono<R> flatMap(Function<T, Mono<R>> mapper) { return new MonoFlatMap<>(this, mapper); }
      public Mono<T> filter(Predicate<T> predicate)            { return new MonoFilter<>(this, predicate); }
  }
  ```

- [ ] **Build `Flux<T>` (0..N values)**

  ```java
  public class Flux<T> implements Publisher<T> {
      public static <T> Flux<T> fromIterable(Iterable<T> it) { return new FluxIterable<>(it); }
      public static <T> Flux<T> range(int start, int count)  { return new FluxRange(start, count); }

      public <R> Flux<R>  map(Function<T, R> mapper)             { ... }
      public <R> Flux<R>  flatMap(Function<T, Publisher<R>> fn)  { ... }
      public Mono<List<T>> collectList()                           { ... }
  }
  ```

- [ ] **🐛 Backpressure: respect `request(n)`**

  Publisher must not emit more items than the subscriber requested.

  ```java
  // In FluxRange subscription:
  public void request(long n) {
      long toEmit = Math.min(n, remaining);
      for (long i = 0; i < toEmit; i++) {
          if (cancelled) return;
          subscriber.onNext(current++);
          remaining--;
      }
      if (remaining == 0) subscriber.onComplete();
  }
  ```

---

### Sprint 7.2 — Schedulers and context switching

- [ ] **`subscribeOn` vs `publishOn`**

  `subscribeOn`: where the subscription (and source emission) runs.
  `publishOn`: where downstream operators and subscriber run.

  ```java
  Flux.fromIterable(expensiveList)
      .subscribeOn(Schedulers.boundedElastic()) // source runs on elastic pool
      .map(this::transform)
      .publishOn(Schedulers.parallel())          // map result processed on parallel pool
      .subscribe(System.out::println);
  ```

- [ ] **💡 Reactor Context replaces ThreadLocal**

  In reactive pipelines, the thread changes between operators. Use `Context` for propagating metadata (like security/transaction) instead of `ThreadLocal`.

  ```java
  Mono.deferContextual(ctx -> {
      String userId = ctx.get("userId");
      return userRepository.findById(userId);
  }).contextWrite(Context.of("userId", "42"));
  ```

---

### Sprint 7.3 — WebFlux

- [ ] **Build `RouterFunction` API**

  Functional endpoint style. No annotations.

  ```java
  RouterFunction<ServerResponse> routes = RouterFunctions
      .route(GET("/users"),         handler::list)
      .andRoute(GET("/users/{id}"), handler::findById)
      .andRoute(POST("/users"),     handler::create);
  ```

- [ ] **`HandlerFunction<ServerResponse>`**

  ```java
  public class UserHandler {
      public Mono<ServerResponse> list(ServerRequest request) {
          return ServerResponse.ok()
              .contentType(MediaType.APPLICATION_JSON)
              .body(userRepository.findAll(), User.class);
      }
  }
  ```

- [ ] **Abstract HTTP server: Netty vs Servlet 3.1**

  `ServerHttpRequest` / `ServerHttpResponse` abstractions over both Netty and Servlet async channels.

  ```java
  public interface ServerHttpRequest {
      HttpMethod getMethod();
      URI getURI();
      Flux<DataBuffer> getBody();
      HttpHeaders getHeaders();
  }
  ```

---

## Phase 8 — Native, Jakarta, Virtual Threads

> **Mirrors:** Spring 6.0 – 7.0 (November 2022–2025)
> **Duration:** 4–6 weeks
> **Goal:** Jakarta EE migration, AOT processing for GraalVM, Virtual Thread support, Micrometer observability

### Sprint 8.1 — Jakarta EE namespace migration

- [ ] **Migrate all `javax.*` imports to `jakarta.*`**

  Key packages: `javax.servlet` → `jakarta.servlet`, `javax.persistence` → `jakarta.persistence`, `javax.validation` → `jakarta.validation`.

  ```java
  // Before (Spring 5.x):
  import javax.servlet.http.HttpServletRequest;
  import javax.persistence.Entity;

  // After (Spring 6.x):
  import jakarta.servlet.http.HttpServletRequest;
  import jakarta.persistence.Entity;
  ```

- [ ] **Write migration validation script**

  Fail the build if any `javax.*` import remains in your source (except `javax.xml`, `javax.sql`, `javax.crypto`).

  ```bash
  # Grep for remaining javax imports (excluding allowed packages):
  grep -r "import javax\." src/main/java \
    | grep -v "import javax\.xml\." \
    | grep -v "import javax\.sql\." \
    | grep -v "import javax\.crypto\."
  # Should return empty output
  ```

---

### Sprint 8.2 — AOT processing

- [ ] **Build `BeanDefinitionAotProcessor`**

  At build time (not runtime): resolve all `@Autowired`, generate Java source that registers BeanDefinitions without reflection.

  ```java
  // Generated code example (written to target/generated-sources/):
  public class AppContextAotRegistrar implements ApplicationContextInitializer<GenericApplicationContext> {
      @Override
      public void initialize(GenericApplicationContext context) {
          context.registerBean("userService", UserService.class,
              () -> new UserService(context.getBean(UserRepository.class)));
      }
  }
  ```

- [ ] **🐛 Use `LinkedHashMap` everywhere in scanning**

  `HashMap` produces non-deterministic ordering → non-reproducible generated code → build cache misses.

  ```java
  // Everywhere you collect beans during scanning:
  private final Map<String, BeanDefinition> beanDefinitionMap = new LinkedHashMap<>(); // NOT HashMap
  ```

---

### Sprint 8.3 — GraalVM native hints

- [ ] **Define `RuntimeHintsRegistrar`**

  Register reflection, proxy, and resource hints for GraalVM native-image compilation.

  ```java
  public interface RuntimeHintsRegistrar {
      void registerHints(RuntimeHints hints, ClassLoader classLoader);
  }
  // Usage:
  hints.reflection().registerType(UserService.class,
      MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
      MemberCategory.INVOKE_DECLARED_METHODS);
  hints.proxies().registerJdkProxy(UserRepository.class);
  hints.resources().registerPattern("sql-error-codes.xml");
  ```

- [ ] **Generate `reflect-config.json` at build time**

  ```json
  [
    {
      "name": "com.example.UserService",
      "allDeclaredConstructors": true,
      "allDeclaredMethods": true
    }
  ]
  ```

- [ ] **💡 Test in native image from the start**

  Missing one hint = `ClassNotFoundException` at runtime only in native (not in JVM). Fail fast.

  ```bash
  # Build native image with your framework:
  native-image -cp app.jar \
    -H:ReflectionConfigurationFiles=reflect-config.json \
    -H:DynamicProxyConfigurationFiles=proxy-config.json \
    com.example.Main
  ```

---

### Sprint 8.4 — Virtual Threads

- [ ] **Enable virtual thread executor for `@Async` and MVC**

  ```java
  // Spring 6.1+ style:
  @Bean
  public AsyncTaskExecutor applicationTaskExecutor() {
      return new TaskExecutorAdapter(Executors.newVirtualThreadPerTaskExecutor());
  }

  // For Tomcat:
  tomcat.addConnectorCustomizers(connector ->
      connector.setExecutor(Executors.newVirtualThreadPerTaskExecutor()));
  ```

- [ ] **🐛 Audit `synchronized` blocks for virtual thread pinning**

  Virtual threads pin to carrier threads inside `synchronized` blocks. Replace with `ReentrantLock`.

  ```java
  // Bad (pins virtual thread to carrier):
  synchronized (this) { /* ... */ }

  // Good (virtual-thread friendly):
  private final ReentrantLock lock = new ReentrantLock();
  lock.lock();
  try { /* ... */ }
  finally { lock.unlock(); }
  ```

---

### Sprint 8.5 — Observability with Micrometer

- [ ] **Instrument `JdbcTemplate` with `Observation`**

  Wrap each query in an Observation. Emits span + metrics in one go.

  ```java
  public <T> T query(String sql, Object[] args, ResultSetExtractor<T> extractor) {
      return Observation.createNotStarted("jdbc.query", observationRegistry)
          .lowCardinalityKeyValue("db.statement", abbreviate(sql))
          .observe(() -> doQuery(sql, args, extractor));
  }
  ```

- [ ] **`ObservedAspect` via your AOP system**

  Apply Micrometer `@Observed` support as an Advisor — a final test that your AOP system is production-grade.

  ```java
  @Bean
  public ObservedAspect observedAspect(ObservationRegistry registry) {
      return new ObservedAspect(registry);
  }
  // Now any method annotated @Observed is automatically traced + metered via your AOP
  ```

---

## Summary — All 8 Phases

| Phase | Spring Version | Focus | Est. Duration |
|---|---|---|---|
| 1 | 1.0 (2004) | IoC Core: BeanFactory, XML, lifecycle | 3–4 weeks |
| 2 | 1.1–1.2 (2004–05) | ApplicationContext, Events, i18n, Resources | 2–3 weeks |
| 3 | 2.0 (2006) | AOP: JDK proxy, CGLIB, pointcuts, @AspectJ | 3–4 weeks |
| 4 | 2.5–3.0 (2007–09) | Annotation config: scanning, @Autowired, @Configuration | 3 weeks |
| 5 | 3.1–4.3 (2011–16) | Web MVC: DispatcherServlet, binding, REST | 4–5 weeks |
| 6 | 4.0–5.0 (2013–17) | Data access: JdbcTemplate, @Transactional, propagation | 3 weeks |
| 7 | 5.0–5.3 (2017–20) | Reactive: Reactor Core, WebFlux, Reactor Context | 4–5 weeks |
| 8 | 6.0–7.0 (2022–25) | AOT, GraalVM hints, Virtual Threads, Observability | 4–6 weeks |

**Total: ~6–8 months** at evening/weekend pace. Phases 1–4 are the essential core.

---

## Key Reference Links

- Spring Framework source: https://github.com/spring-projects/spring-framework
- Spring MVC reference: https://docs.spring.io/spring-framework/reference/web/webmvc.html
- Spring AOP reference: https://docs.spring.io/spring-framework/reference/core/aop.html
- Spring TX reference: https://docs.spring.io/spring-framework/reference/data-access/transaction.html
- Spring WebFlux reference: https://docs.spring.io/spring-framework/reference/web/webflux.html
- Spring AOT reference: https://docs.spring.io/spring-framework/reference/core/aot.html
- Reactive Streams spec: https://www.reactive-streams.org/
- Spring 6.x what's new: https://github.com/spring-projects/spring-framework/wiki/What%27s-New-in-Spring-Framework-6.x
