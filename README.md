# Winter Framework

A Spring Framework rebuilt from scratch — one phase at a time, facing the same design decisions the original team faced.

> See [`docs/spring-from-scratch-roadmap.md`](docs/spring-from-scratch-roadmap.md) for the full implementation roadmap.

---

## Requirements

| Tool | Version |
|------|---------|
| JDK  | 17+     |
| Gradle (via wrapper) | 9.3.0 |

No global Gradle installation is required — all commands use the `./gradlew` wrapper.

---

## Build

```bash
# Compile all sources
./gradlew build

# Compile without running tests
./gradlew assemble

# Run tests only
./gradlew test

# Clean build outputs
./gradlew clean

# Clean then build
./gradlew clean build
```

---

## Test

```bash
# Run all tests
./gradlew test

# Run a specific test class
./gradlew test --tests "com.winter.beans.factory.BeanFactoryTest"

# Run tests matching a pattern
./gradlew test --tests "com.winter.beans.*"

# Re-run tests even if up-to-date
./gradlew test --rerun
```

Test reports are written to `build/reports/tests/test/index.html`.

---

## Package Structure

```
com.winter
├── core          io · lang · util · convert · env
├── beans         factory · definition · property · support
├── context       annotation · event · support · config
├── aop           framework · proxy · aspectj · support
├── web           servlet · bind · method · view · reactive
└── data          jdbc · tx · support · exception
```

---

## Development Phases

| Phase | Focus | Packages |
|-------|-------|----------|
| 1 | IoC Core — BeanFactory, XML config, scopes | `beans`, `core` |
| 2 | ApplicationContext — events, i18n, resources | `context`, `core` |
| 3 | AOP — JDK proxy, CGLIB, pointcuts, @AspectJ | `aop` |
| 4 | Annotation config — scanning, @Autowired, @Bean | `context.annotation`, `context.config` |
| 5 | Web MVC — DispatcherServlet, binding, REST | `web` |
| 6 | Data access — JdbcTemplate, @Transactional | `data` |
| 7 | Reactive — Reactor Core, WebFlux | `web.reactive` |
| 8 | AOT, GraalVM, Virtual Threads, Observability | all |
