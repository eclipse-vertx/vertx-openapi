# Agent Guidelines - vertx-openapi

Instructions for AI coding agents working in this repository.
Read the relevant `.agents/skills/` guidance when performing specialized tasks.

## Build & Verify Commands

```bash
mvn test-compile         # compile code and tests
mvn test                 # run all tests
mvn spotless:check       # verify formatting
mvn spotless:apply       # auto-fix formatting
```

Use Java 11-compatible source code. The 5.x CI matrix tests JDK 11 and 25.
This checkout depends on Vert.x snapshot artifacts; sibling repositories are not part of a Maven reactor here.
If dependency resolution fails, check Maven settings and snapshot availability rather than changing dependency versions.

## Project Structure

This is a **single-module** Maven project implementing [OpenAPI 3](https://www.openapis.org/) support for Eclipse Vert.x.
It supports OpenAPI **3.0 and 3.1**, loads JSON or YAML contracts, and parses and validates HTTP requests and responses.
It uses **vertx-json-schema** for schema validation and reference resolution, and **SnakeYAML** for YAML parsing.
HTTP router integration belongs to `vertx-web-openapi-router` in the sibling `vertx-web` repository, not this module.

### Source Layout

- `src/main/java/io/vertx/openapi/`:
  - `contract/`: Public contract model interfaces, enums, exceptions, and `OpenAPIContractBuilder`
  - `contract/impl/`: Contract parsing, model implementations, and path lookup
  - `validation/`: Request/response validation APIs, parameter containers, and exceptions
  - `validation/impl/`: Validators, request/response containers, and shared body validation
  - `validation/transformer/`: Public parameter transformers for serialization styles
  - `mediatype/`: Media-type registry, registrations, predicates, and content analyser APIs
  - `mediatype/impl/`: JSON, multipart, form-urlencoded, and no-op analysers and registry implementations
  - `impl/`: Shared utilities, YAML construction, and OpenAPI format validation
- `src/main/java/examples/`: Compilable examples referenced by the documentation
- `src/main/asciidoc/index.adoc`: Main user documentation
- `src/main/resources/spec.openapis.org/`: Bundled OpenAPI 3.0/3.1 schemas, dialect, and vocabulary resources
- `src/test/java/io/vertx/tests/`: Tests organized by API area, plus shared helpers
- `src/test/resources/`: JSON/YAML contracts, split-reference fixtures, and HTTP body samples
- `src/main/java/module-info.java`: Production module exports and dependencies
- `src/test/java/module-info.java`: Test module dependencies
- `maven/spotless/eclipse-formatter.xml`: Java formatter configuration

Code generation and documentation processing are configured through Maven annotation processors.
Do not edit generated build output under `target/`; change the source APIs or documentation instead.

### Key API Types

- `OpenAPIContract`, `OpenAPIContractBuilder` - Load, validate, and resolve contracts
- `OpenAPIVersion` - Select version-specific schemas and JSON Schema drafts
- `Path`, `Operation`, `Parameter`, `RequestBody`, `Response`, `MediaType` - Navigate the contract model
- `RequestValidator`, `ResponseValidator` - Validate requests and responses asynchronously
- `ValidatableRequest`, `ValidatableResponse` - Hold input for validation
- `ValidatedRequest`, `ValidatedResponse` - Hold parsed, validated values; validated responses can be sent to clients
- `RequestParameter`, `ResponseParameter` - Access parsed parameter/body values
- `MediaTypeRegistry`, `MediaTypeRegistration`, `ContentAnalyser` - Extend media-type handling
- `OpenAPIContractException`, `ValidatorException`, `SchemaValidationException` - Report contract and validation failures

### Validation Flow and Boundaries

- Contract loading validates the document, resolves explicitly supplied references, and builds the contract model.
- `OpenAPIVersion.V3_0` uses JSON Schema draft 4; `V3_1` uses draft 2020-12 with bundled OpenAPI resources.
- **Do not automatically download external references.** Additional contract parts must be supplied explicitly by the caller.
- Request validation extracts raw parameters, transforms their serialization, and validates values against schemas.
- Body validation uses the media-type registration to check syntax and transform content before schema validation.
- Preserve the distinction between syntax/format errors (`ValidatorException`) and schema errors (`SchemaValidationException`, with an `OutputUnit`).
- Parameter serialization depends on `Location`, `Style`, and `explode`. Consult validator JavaDoc, transformers, and tests together before changing parsing behavior.
- Simple, label, matrix, form, and exploded object `deepObject` styles have implementations. Space-delimited and pipe-delimited styles are rejected as unsupported.
- Default media types are defined by `MediaTypeRegistry.createDefault()` and `MediaTypeRegistration`; unsupported types require an explicit registration.
- Some README TODOs and documentation descriptions lag behind the implementation. Verify support against source code and tests rather than copying those lists.

## General Coding Rules

These rules apply when **writing or modifying code**. Code review is the checkpoint where compliance is verified.

### Code Style

- **Indentation**: 2 spaces (see `.editorconfig`)
- **Line endings**: LF
- **Charset**: UTF-8
- **Line length**: 120 characters; documentation examples use 84 characters
- Formatting is enforced by **Spotless**, configured explicitly in this repository's `pom.xml` using the Eclipse formatter
- Spotless also orders imports, removes unused imports, trims trailing whitespace, and ensures a final newline
- The Spotless check runs in Maven's **validate** phase, so even `mvn test-compile` checks formatting first
- Run `mvn spotless:check` before submitting; use `mvn spotless:apply` to fix formatting, then review the diff for unrelated changes
- Examples, module descriptors, and `target/` are excluded from Java formatting; keep their formatting consistent manually
- The Windows profile skips Spotless checking; this does not exempt changes from the formatting rules

### Logging

In production code, use the Vert.x internal logger, never SLF4J, Log4j, or `java.util.logging` directly.

```java
import io.vertx.core.internal.logging.Logger;
import io.vertx.core.internal.logging.LoggerFactory;

private static final Logger LOG = LoggerFactory.getLogger(MyClass.class);
```

### API Design

- Public contracts live in the `contract`, `validation`, and `mediatype` packages; implementations go in the corresponding `impl` packages
- Follow existing `@VertxGen` annotations on code-generated API types and `@GenIgnore` for Java-only APIs
- Do not indiscriminately add codegen annotations: `OpenAPIContractBuilder` is a concrete Java-only class annotated with `@GenIgnore`, and transformers are public classes
- Prefer existing factory conventions, such as `OpenAPIContract.from(...)`, `RequestValidator.create(...)`, and `MediaTypeRegistry.createDefault()`
- Preserve the public constructor and fluent setters of `OpenAPIContractBuilder`; not every public type is factory-only
- Keep asynchronous contracts expressed as Vert.x `Future` values; compose operations and propagate failures
- Do not block the event loop. Follow existing `vertx.executeBlocking(...)` patterns for schema loading, validation, and resolution where applicable
- Update JavaDoc and the AsciiDoc/examples when changing public behavior or parameter serialization requirements

### Module Boundaries

`src/main/java/module-info.java` governs exports for module `io.vertx.openapi`.
The contract, validation, transformer, and media-type API packages are exported publicly.
Internal packages have qualified exports to `io.vertx.tests`; `contract.impl` is also exported to `io.vertx.web.openapi.router.tests`.
Do not widen production exports without discussion.
Update `src/test/java/module-info.java` when adding dependencies used by tests.

### Copyright Header

New Java files must include an EPL-2.0/Apache-2.0 dual-license header, as described in [CONTRIBUTING.md](CONTRIBUTING.md).
The general-purpose form is:

```java
/*
 * Copyright (c) 2011-2026 Contributors to the Eclipse Foundation
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0, or the Apache License, Version 2.0
 * which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
```

Use the current year for new files. Existing files also use explicitly named contributors (e.g. SAP SE or individual authors);
preserve those notices rather than replacing them with a blanket copyright range.

## Testing Guidelines

For comprehensive testing patterns and examples, see [.agents/skills/writing-tests/SKILL.md](.agents/skills/writing-tests/SKILL.md).

### Test Framework

- Use **JUnit 5** (Jupiter), including parameterized tests with `@MethodSource`, `@EnumSource`, or `@CsvSource`
- Use **Google Truth** for fluent assertions: `import static com.google.common.truth.Truth.assertThat;`
- Do not introduce AssertJ; use Google Truth for assertions
- JUnit Jupiter's `assertThrows` is appropriate for synchronous exceptions; assert exception details with Truth
- Use **Mockito** (5.x) and the configured `mockito-junit-jupiter` dependency for mocking
- Tests needing Vert.x use **VertxExtension** (`@ExtendWith(VertxExtension.class)`) with injected `Vertx` and, for asynchronous work, `VertxTestContext`

### Test Patterns

Synchronous unit tests are appropriate for transformers, model parsing, and media-type helpers.
Contract loading, request/response validation, and HTTP integration tests are **asynchronous**.

```java
package io.vertx.tests.contract;

import static com.google.common.truth.Truth.assertThat;

import io.vertx.core.Vertx;
import io.vertx.junit5.Timeout;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import io.vertx.openapi.contract.OpenAPIContract;
import io.vertx.tests.ResourceHelper;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(VertxExtension.class)
class MyContractTest {

  @Test
  @Timeout(value = 10, timeUnit = TimeUnit.SECONDS)
  void testLoadContract(Vertx vertx, VertxTestContext testContext) {
    Path path = ResourceHelper.TEST_RESOURCE_PATH.resolve("io/vertx/tests/petstore.json");
    OpenAPIContract.from(vertx, path.toString())
        .onComplete(testContext.succeeding(contract -> testContext.verify(() -> {
          assertThat(contract.getPaths()).isNotEmpty();
          testContext.completeNow();
        })));
  }
}
```

- Wrap asynchronous assertions in `testContext.verify(...)`
- Use `testContext.succeeding(...)` when expecting success and `testContext.failing(...)` when expecting failure; either wrapper automatically fails the test on the opposite result. Use `failNow` to report unexpected failures in other callbacks
- Complete the context only after the final assertions, using `completeNow()`, `succeedingThenComplete()`, or checkpoints
- Add `io.vertx.junit5.Timeout` to asynchronous tests that could hang; 10 seconds is the common timeout
- Use Truth's `hasMessageThat()` and `hasCauseThat()` for exception details, not AssertJ's exception assertion API

### Test Location and Helpers

- API tests: `io.vertx.tests.contract`, `io.vertx.tests.validation`, and `io.vertx.tests.mediatype`
- Implementation tests: matching `io.vertx.tests.<area>.impl` packages; shared utility tests use `io.vertx.tests.impl`
- Transformer tests: `io.vertx.tests.validation.transformer`
- End-to-end tests: `io.vertx.tests.test`
- `ResourceHelper`: Locate package-related fixtures and load JSON resources
- `MockHelper.mockParameter(...)`: Build mocked contract parameters for focused tests
- `SchemaSupport`: Shared schema fixtures for transformer tests
- `HttpServerTestBase`: HTTP server/client setup with an ephemeral port and asynchronous cleanup
- `ContractTestBase`: Contract loading and request/response validation for end-to-end tests; preserve its sequential execution requirement

Place fixtures under the matching package path in `src/test/resources/io/vertx/tests/` where practical.
Use existing `v3.0` and `v3.1` fixtures when testing version-specific behavior.

### Running Tests

```bash
mvn test                         # run all tests
mvn test -Dtest=MyTest            # run a specific test class
mvn test -Dtest=MyTest#testMethod # run a specific test method
```

### Test Requirements

- All new features must include tests
- All bug fixes should include a regression test
- Cover applicable OpenAPI versions, parameter locations/styles, explode settings, and both valid and invalid input when changing parsing or validation
- For media-type changes, test contract registration as well as syntax checking, transformation, and schema validation as applicable
- Do not use JUnit 4 annotations for new tests, even though legacy JUnit dependencies/assertions appear in the checkout

## Development Workflow

### Incremental Development

When making changes:
1. Compile frequently: `mvn test-compile`
2. Run affected tests: `mvn test -Dtest=<TestClass>`
3. Verify formatting: `mvn spotless:check`
4. Run the full build before a PR: `mvn clean verify`
5. For CI parity, run `mvn clean verify -Pcheckstyle` (CI also supplies `.github/maven-ci-settings.xml`)

Keep changes scoped to this repository unless cross-repository work was requested.
For changes affecting schema semantics or router integration, inspect the corresponding sibling APIs/tests before proposing compatibility changes.

## Specialized Skills

When creating or modifying tests, read [.agents/skills/writing-tests/SKILL.md](.agents/skills/writing-tests/SKILL.md).
It covers Google Truth assertions, synchronous unit tests, asynchronous validation, fixtures, and HTTP integration helpers.

## Reference Material

- User documentation: [src/main/asciidoc/index.adoc](src/main/asciidoc/index.adoc)
- Contract-loading examples: [src/main/java/examples/ContractExamples.java](src/main/java/examples/ContractExamples.java)
- Validation examples: [src/main/java/examples/ValidationExamples.java](src/main/java/examples/ValidationExamples.java)
- Asynchronous test patterns: [src/test/java/io/vertx/tests/contract/OpenAPIContractTest.java](src/test/java/io/vertx/tests/contract/OpenAPIContractTest.java)
- HTTP integration helpers: [src/test/java/io/vertx/tests/test/base/](src/test/java/io/vertx/tests/test/base/)

## Contribution Process

- All commits must be signed off: `git commit -s` (DCO)
- Commit messages should end with: `Assisted-by: [Provider] [Model-Family] ([Version/ID])` (replace placeholders)
- Contributors must have signed the [Eclipse Contributor Agreement (ECA)](https://www.eclipse.org/legal/ECA.php)
- Non-trivial contributions require a reviewed pull request

See [CONTRIBUTING.md](CONTRIBUTING.md) for the full contribution workflow.

## Code Review Guidelines

### Verify

- General coding rules above are followed
- Test coverage is present; tests use JUnit 5 and Google Truth
- Asynchronous tests propagate failures, verify callback assertions, and complete their test contexts
- No breaking changes to public interfaces or qualified module exports without prior discussion
- External references remain explicitly supplied, and schema-version/serialization behavior is preserved
- Documentation and examples match changed public behavior

### Do Not Comment On

- Patterns already used consistently throughout the codebase
