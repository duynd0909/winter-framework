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
  ```

---

### Sprint 1.2 — XML parsing and BeanFactory

- [ ] **Parse `beans.xml` using DOM**

  Read `<bean id="..." class="..." scope="...">` with `javax.xml.parsers.DocumentBuilder`.

  ```java
  Document doc = DocumentBuilderFactory.newInstance()
      .newDocumentBuilder().parse(inputStream);
  NodeList beans = doc.getElementsByTagName("bean");
  for (int i = 0; i < beans.getLength(); i++) {
      Element el = (Element) beans.item(i);
      String id    = el.getAttribute("id");
      String clazz = el.getAttribute("class");
      // register BeanDefinition
  }
  ```

- [ ] **Implement `BeanFactory` with singleton cache**

  `getBean(name)` checks `singletonObjects` map first; creates and caches on miss.

  ```java
  private final Map<String, Object> singletonObjects = new ConcurrentHashMap<>();

  public Object getBean(String name) {
      BeanDefinition bd = getBeanDefinition(name);
      if ("singleton".equals(bd.getScope())) {
          return singletonObjects.computeIfAbsent(name, k -> createBean(bd));
      }
      return createBean(bd); // prototype: new instance every time
  }
  ```

- [ ] **Instantiate beans via reflection**

  Use `Class.forName(className).getDeclaredConstructor().newInstance()` initially.

  ```java
  private Object instantiate(BeanDefinition bd) throws Exception {
      Class<?> clazz = Class.forName(bd.getBeanClassName());
      return clazz.getDeclaredConstructor().newInstance();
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

  ```java
  private Constructor<?> resolveConstructor(Class<?> clazz, List<Object> args) {
      Constructor<?>[] ctors = clazz.getConstructors();
      // score: exact type match = 2pts, assignable = 1pt, mismatch = -1pt
      return Arrays.stream(ctors)
          .filter(c -> c.getParameterCount() == args.size())
          .max(Comparator.comparingInt(c -> scoreConstructor(c, args)))
          .orElseThrow(() -> new NoSuchBeanDefinitionException(...));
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
  if (bean instanceof InitializingBean ib) {
      ib.afterPropertiesSet();
  }
  if (bd.getInitMethodName() != null) {
      bean.getClass().getMethod(bd.getInitMethodName()).invoke(bean);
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
      List<String> names = new ArrayList<>(singletonObjects.keySet());
      Collections.reverse(names);
      for (String name : names) {
          destroySingleton(name);
      }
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

  ```java
  public ClassPathXmlApplicationContext(String... configLocations) {
      this.configLocations = configLocations;
      refresh();
  }
  protected void refresh() {
      loadBeanDefinitions();   // parse XML
      registerBeanPostProcessors();
      finishBeanFactoryInit(); // pre-instantiate singletons
      publishEvent(new ContextRefreshedEvent(this));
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

  `ApplicationEvent` base class. `ApplicationListener<E>` interface. Context publishes to all matching listeners.

  ```java
  public abstract class ApplicationEvent extends EventObject {
      private final long timestamp = System.currentTimeMillis();
      public ApplicationEvent(Object source) { super(source); }
  }

  public interface ApplicationListener<E extends ApplicationEvent> extends EventListener {
      void onApplicationEvent(E event);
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
  public interface MethodMatcher {
      boolean matches(Method method, Class<?> targetClass);
  }
  public interface Advisor {
      Pointcut getPointcut();
      Advice  getAdvice();
  }
  public interface MethodInterceptor extends Interceptor {
      Object invoke(MethodInvocation invocation) throws Throwable;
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

  ```java
  @Override
  public Object postProcessAfterInitialization(Object bean, String beanName) {
      List<Advisor> advisors = findEligibleAdvisors(bean.getClass());
      if (!advisors.isEmpty()) {
          return createProxy(bean, beanName, advisors);
      }
      return bean;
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

  ```java
  for (Method beanMethod : configClass.getMethods()) {
      if (beanMethod.isAnnotationPresent(Bean.class)) {
          BeanDefinition bd = new BeanDefinition();
          bd.setFactoryBeanName(configClassName);
          bd.setFactoryMethodName(beanMethod.getName());
          bd.setBeanClassName(beanMethod.getReturnType().getName());
          registry.registerBeanDefinition(beanMethod.getName(), bd);
      }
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

  ```java
  @Override
  protected void service(HttpServletRequest req, HttpServletResponse res)
          throws ServletException, IOException {
      Object handler = handlerMapping.getHandler(req);
      if (handler == null) { res.sendError(404); return; }
      ModelAndView mv = handlerAdapter.handle(req, res, handler);
      if (mv != null) viewResolver.resolve(mv.getViewName()).render(mv.getModel(), req, res);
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

  ```java
  case REQUIRES_NEW:
      SuspendedResourcesHolder suspended = suspend(existingTx);
      try {
          return startNewTransaction(def);
      } catch (Exception ex) {
          resume(suspended);
          throw ex;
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
