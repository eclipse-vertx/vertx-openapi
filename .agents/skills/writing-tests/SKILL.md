---
name: writing-tests
description: Patterns and conventions for creating or modifying tests in vertx-openapi, including Google Truth assertions, asynchronous Vert.x validation, parameter transformers, media types, and HTTP integration tests.
---

# Writing Tests - vertx-openapi

Use this skill when creating or modifying tests in this repository.
Read `AGENTS.md` first. All paths below are relative to the repository root unless stated otherwise.
Examples omit copyright headers; add the dual-license header required by `AGENTS.md` to new Java files.

## Test Framework

- **JUnit 5** (Jupiter) - version managed by the Vert.x parent/dependency configuration
- **Google Truth** - fluent assertions, imported from `com.google.common.truth.Truth`
- **Mockito** (5.x) - mocks and spies; `mockito-junit-jupiter` is configured in `pom.xml`
- **vertx-junit5** - `VertxExtension`, `VertxTestContext`, checkpoints, and `io.vertx.junit5.Timeout`
- Keep examples and new tests compatible with **Java 11**

Use Google Truth for assertions; do not introduce AssertJ.
This module has both synchronous unit tests and asynchronous contract/validation/HTTP tests.

## Workflow

1. Read the implementation and the closest existing tests before choosing a test pattern.
2. For a bug fix, reproduce the failure with a focused regression test where practical.
3. Choose the smallest test layer that exercises the behavior. Use HTTP integration tests when wire-level extraction, encoding, or sending is part of the bug.
4. Add fixtures under the matching test package path where practical.
5. Run affected tests and formatting checks; run the full build before submitting.
6. Keep unrelated fixtures, tests, dependencies, and sibling repositories unchanged.

## Test Location

| What you are testing | Package | Existing reference |
|---|---|---|
| Contract loading and public contract APIs | `io.vertx.tests.contract` | `OpenAPIContractTest.java`, `OpenAPIContractBuilderTest.java` |
| Contract model internals | `io.vertx.tests.contract.impl` | `ParameterImplTest.java`, `OperationImplTest.java` |
| Public validation APIs | `io.vertx.tests.validation` | `ValidatableResponseTest.java` |
| Validator/container internals | `io.vertx.tests.validation.impl` | `RequestValidatorImplTest.java`, `ResponseValidatorImplTest.java` |
| Parameter serialization | `io.vertx.tests.validation.transformer` | `SimpleTransformerTest.java`, `DeepObjectTransformerTest.java` |
| Media-type APIs | `io.vertx.tests.mediatype` | `MediaTypeRegistryTest.java` |
| Content analysers and registry internals | `io.vertx.tests.mediatype.impl` | `ApplicationJsonAnalyserTest.java`, `MultipartFormAnalyserTest.java` |
| Shared implementation utilities | `io.vertx.tests.impl` | `UtilsTest.java` |
| HTTP end-to-end behavior | `io.vertx.tests.test` | `E2ETest.java`, `PhoneNumberTest.java` |

Do not place tests in production `io.vertx.openapi.*` packages.
Update `src/test/java/module-info.java` if a new test dependency requires a module declaration.
Do not widen production exports merely to simplify a test.

## Test Patterns

### Pattern 1: Synchronous Unit Test

Use for model parsing, parameter transformers, content analysers, and other helpers without asynchronous work.
No `VertxExtension` or `VertxTestContext` is needed when the test does not use Vert.x services.

```java
package io.vertx.tests.mediatype.impl;

import static com.google.common.truth.Truth.assertThat;
import static io.vertx.openapi.validation.ValidationContext.REQUEST;
import static io.vertx.openapi.validation.ValidatorErrorType.ILLEGAL_VALUE;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonObject;
import io.vertx.openapi.mediatype.impl.ApplicationJsonAnalyser;
import io.vertx.openapi.validation.ValidatorException;
import org.junit.jupiter.api.Test;

class JsonBodyTest {

  @Test
  void testTransform() {
    JsonObject expected = new JsonObject().put("name", "pet");
    ApplicationJsonAnalyser analyser =
        new ApplicationJsonAnalyser("application/json", expected.toBuffer(), REQUEST);

    analyser.checkSyntacticalCorrectness();
    assertThat(analyser.transform()).isEqualTo(expected);
  }

  @Test
  void testMalformedJson() {
    ApplicationJsonAnalyser analyser =
        new ApplicationJsonAnalyser("application/json", Buffer.buffer("{"), REQUEST);

    ValidatorException exception = assertThrows(ValidatorException.class, analyser::checkSyntacticalCorrectness);
    assertThat(exception.type()).isEqualTo(ILLEGAL_VALUE);
    assertThat(exception).hasMessageThat().isEqualTo("The request body can't be decoded");
  }
}
```

**Always call `checkSyntacticalCorrectness()` before `transform()`** when testing a content analyser's normal lifecycle.
Syntax checking and schema validation are separate stages; an analyser test alone does not prove schema enforcement.

### Pattern 2: Asynchronous Success and Failure

Use `@ExtendWith(VertxExtension.class)` and inject `Vertx` and `VertxTestContext`.
Compose futures instead of blocking, sleeping, or polling for results.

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
class ContractLoadingTest {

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

  @Test
  @Timeout(value = 10, timeUnit = TimeUnit.SECONDS)
  void testMissingContractFile(Vertx vertx, VertxTestContext testContext) {
    Path path = ResourceHelper.TEST_RESOURCE_PATH.resolve("io/vertx/tests/missing-contract.json");

    OpenAPIContract.from(vertx, path.toString())
        .onComplete(testContext.failing(error -> testContext.verify(() -> {
          assertThat(error).isNotNull();
          testContext.completeNow();
        })));
  }
}
```

- Use `testContext.succeeding(...)` when expecting success. It runs your callback on success and automatically fails the test if the future fails unexpectedly.
- Use `testContext.failing(...)` when expecting failure. It runs your callback with the error and automatically fails the test if the future succeeds unexpectedly. Assert the error class, error type, and relevant details where the API defines them.
- Put callback assertions in `testContext.verify(...)` so assertion failures reach JUnit.
- Complete the test only after all required work and assertions have finished.
- Use `succeedingThenComplete()` when expecting success and no result assertions remain. It completes the test on success and automatically fails it on an unexpected failure.
- Attach `.onFailure(testContext::failNow)` to composed chains that otherwise lack a terminal failure handler.
- Use checkpoints for several independent callbacks; flag them only after the corresponding assertions. Do not call `completeNow()` before every checkpoint is satisfied.
- For a synchronous throw, use `assertThrows`; for a failed future, use `testContext.failing(...)`. Inspect the actual method boundary instead of assuming every error is asynchronous.
- Use `io.vertx.junit5.Timeout` with a 10-second timeout for asynchronous tests that could hang.

### Pattern 3: Parameterized Transformer Test with Mockito

Use `@MethodSource` for combinations of schemas, raw serialized values, and expected JSON values.
Give scenarios readable names. `@EnumSource`, `@ValueSource`, and `@CsvSource` also appear in existing tests.

```java
package io.vertx.tests.validation.transformer;

import static com.google.common.truth.Truth.assertThat;
import static io.vertx.json.schema.common.dsl.Schemas.stringSchema;
import static io.vertx.openapi.contract.Location.PATH;
import static io.vertx.openapi.contract.Style.SIMPLE;
import static io.vertx.tests.MockHelper.mockParameter;

import io.vertx.json.schema.JsonSchema;
import io.vertx.openapi.contract.Parameter;
import io.vertx.openapi.validation.transformer.SimpleTransformer;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StringParameterTest {

  static Stream<Arguments> stringValues() {
    return Stream.of(
        Arguments.of("empty", ""),
        Arguments.of("numeric-looking string", "42"),
        Arguments.of("phone number", "+39 334 192 1829"));
  }

  @ParameterizedTest(name = "{index} Preserve {0}")
  @MethodSource("stringValues")
  void testStringValue(String scenario, String rawValue) {
    Parameter parameter = mockParameter("value", PATH, SIMPLE, false, JsonSchema.of(stringSchema().toJson()));

    Object result = new SimpleTransformer().transform(parameter, rawValue);
    assertThat(result).isEqualTo(rawValue);
  }
}
```

- Prefer `MockHelper.mockParameter(...)` to repeating parameter stubs. Its final optional argument controls `required`.
- Use JSON Schema DSL builders (`stringSchema()`, `arraySchema()`, etc.) and `JsonSchema.of(...)` for focused schema fixtures.
- `SchemaSupport` is package-private in `io.vertx.tests.validation.transformer`; reuse it there, not from other packages.
- Use Mockito `mock`, `when`, `spy`, and `verify` for focused unit tests; use `MockitoExtension` when opting into `@Mock` field injection.
- Keep real contract loading and real schema validation in tests whose purpose is to prove those behaviors; do not mock away the regression.

### Pattern 4: HTTP Integration Tests

Read `src/test/java/io/vertx/tests/test/PhoneNumberTest.java` and the base classes before adding wire-level tests.

This example reuses `src/test/resources/io/vertx/tests/test/contract_various_scenarios.yaml`:
its `phoneNumberInQuery` operation is `GET /phoneNumber` and permits a body-less `200` response.
`ContractTestBase` inherits `VertxExtension`, setup, and teardown from `HttpServerTestBase`,
and enforces sequential execution.

```java
package io.vertx.tests.test;

import static com.google.common.truth.Truth.assertThat;
import static io.vertx.core.http.HttpMethod.GET;
import static io.vertx.tests.ResourceHelper.getRelatedTestResourcePath;

import io.vertx.junit5.Timeout;
import io.vertx.junit5.VertxTestContext;
import io.vertx.openapi.validation.ValidatableResponse;
import io.vertx.openapi.validation.ValidatedRequest;
import io.vertx.tests.test.base.ContractTestBase;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class PhoneNumberHttpTest extends ContractTestBase {

  @Test
  @Timeout(value = 10, timeUnit = TimeUnit.SECONDS)
  void testEncodedQueryParameter(VertxTestContext testContext) {
    Path contractFile = getRelatedTestResourcePath(PhoneNumberHttpTest.class)
        .resolve("contract_various_scenarios.yaml");
    String phoneNumber = "+39 334 192 1829";
    String encoded = URLEncoder.encode(phoneNumber, StandardCharsets.UTF_8);

    Function<ValidatedRequest, ValidatableResponse> processor = request -> {
      testContext.verify(() -> {
        assertThat(request.getQuery().get("phoneNumber").getString())
            .isEqualTo(phoneNumber);
      });
      return ValidatableResponse.create(200);
    };

    loadContract(contractFile, testContext)
        .compose(v -> createServerWithRequestProcessor(
            processor, "phoneNumberInQuery", testContext))
        .compose(v -> sendAndVerifyRequest(
            createRequest(GET, "/phoneNumber?phoneNumber=" + encoded),
            response -> {
              assertThat(response.statusCode()).isEqualTo(200);
              testContext.completeNow();
            }, testContext))
        .onFailure(testContext::failNow);
  }
}
```

The response assertions above are already wrapped in `testContext.verify(...)`
by `sendAndVerifyRequest(...)`; request-processor assertions need their own wrapper.

- Extend `HttpServerTestBase` for server/client tests without contract setup. It creates a client, listens on port `0`, records the actual port, and closes Vert.x asynchronously.
- Extend `ContractTestBase` when testing request and response validation together.
- Use `loadContract(...)`, then compose `createServerWithRequestProcessor(...)`, then send the request using `createRequest(...)` and `sendAndVerifyRequest(...)`.
- `ContractTestBase.loadContract(...)` accesses the first `servers` entry; supply a suitable server in new fixtures.
- Choose an operation ID, method, URI, and response that match the fixture. A body-less `ValidatableResponse.create(200)` is suitable only if the contract permits it.
- For request-processor assertions, wrap them with `testContext.verify(...)`; do not rely on assertion exceptions escaping an event-loop callback.
- `sendAndVerifyRequest(...)` verifies the response callback but does not complete the test automatically. Complete after the final response assertions.
- If checking response body content, wait for `response.body()` before completing; checking just the status does not wait for the body.
- Preserve `ContractTestBase`'s `@Execution(ExecutionMode.SAME_THREAD)` requirement: its tests mutate instance fields.
- Use the existing teardown rather than adding sleeps, fixed ports, or unmanaged Vert.x instances.

## Assertions

Use **Google Truth** for value, collection, and exception-detail assertions:

```java
import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

assertThat(valid).isTrue();
assertThat(value).isEqualTo(expected);
assertThat(parameters).hasSize(3);
assertThat(parameters).containsKey("id");
assertThat(operations).isNotEmpty();
assertThat(error).isInstanceOf(ValidatorException.class);
assertThat(error).hasMessageThat().contains("parameter");
assertThat(error).hasCauseThat().isInstanceOf(JsonSchemaValidationException.class);

// Compare JSON values directly or inspect their typed fields.
JsonObject jsonObject = new JsonObject("{\"id\":42,\"name\":\"pet\"}");
assertThat(jsonObject).isEqualTo(new JsonObject().put("id", 42).put("name", "pet"));
assertThat(jsonObject.getInteger("id")).isEqualTo(42);
assertThat(jsonObject.getString("name")).isEqualTo("pet");

JsonArray jsonArray = new JsonArray("[\"cat\",\"dog\"]");
assertThat(jsonArray).isEqualTo(new JsonArray().add("cat").add("dog"));
assertThat(jsonArray.getString(0)).isEqualTo("cat");

// JsonObject/JsonArray are not Java collections: assert on size() instead.
assertThat(jsonObject.size()).isEqualTo(2);
assertThat(jsonArray.size()).isEqualTo(2);
```

Truth is not AssertJ: use `hasMessageThat().isEqualTo(...)`, not `hasMessage(...)`, and do not use AssertJ's `assertThatThrownBy(...)`.

## Fixtures and Coverage

- **Package-related fixtures**: `src/test/resources/io/vertx/tests/<area>/`; resolve with `ResourceHelper.getRelatedTestResourcePath(...)`.
- **JSON loading**: `ResourceHelper.loadJson(vertx, path)` is a synchronous fixture helper. Keep blocking fixture access out of production event-loop code.
- **Version fixtures**: `src/test/resources/v3.0/` and `v3.1/` contain contracts and dereferenced expectations.
- **Split contracts**: Reuse the contract reference fixtures. Supply additional files explicitly; do not add network downloads for `$ref` resolution.
- **Multipart/form fixtures**: Reuse body samples under the media-type and end-to-end resource directories, preserving boundaries and line endings needed by the parser.
- **Mutable input**: Use fresh `JsonObject`/`JsonArray` values or `.copy()` when cases modify or resolve a contract; do not let test order affect shared fixtures.

Choose applicable coverage rather than expanding every test into a full cross-product:

- Contract changes: JSON/YAML, OpenAPI 3.0/3.1, split references, invalid/unsupported contracts.
- Parameter changes: location, style, explode, required/optional, empty/missing, primitive/array/object, malformed serialization, schema-invalid values.
- URL decoding: encoded delimiters, `%` escapes, `+`, and the header/cookie URL-decoding extension. Use an HTTP test when extraction or double decoding is involved.
- Body/media-type changes: default/custom registration, content-type parameters, malformed syntax, transformed content, schema errors, binary/no-schema cases, and request/response context.
- Response changes: status-specific/default responses, headers, content types, body validation, and sending when relevant.
- Error assertions: distinguish `OpenAPIContractException`, `ValidatorException`, and `SchemaValidationException`; assert error enums and `OutputUnit` details when relevant.
- Unsupported styles: space-delimited and pipe-delimited remain rejected; `deepObject` support is for exploded object parameters. Keep rejection tests unless implementing support explicitly.

## Running and Verifying Tests

```bash
mvn test-compile
mvn test -Dtest=MyTest
mvn test -Dtest=MyTest#testMethod
mvn spotless:check
mvn clean verify
mvn clean verify -Pcheckstyle
```

Spotless runs during `validate`; if formatting blocks compilation, run `mvn spotless:apply` and inspect the diff for unrelated edits.
Report what was run and any build/dependency blocker honestly. Snapshot resolution failures are not a reason to change dependency versions.

## Common Pitfalls

- Do not introduce JUnit 4 annotations or AssertJ.
- Do not use `assertThrows` to assert a failed future.
- Do not leave asynchronous assertion failures or future failures unreported.
- Do not finish the context before the last callback/body read/assertion.
- Do not block the event loop with `join()`, `get()`, sleeps, or polling loops.
- Do not transform an analyser's body before checking syntax.
- Do not confuse raw serialized request parameters with already-transformed JSON values; follow validator JavaDoc.
- Do not assume the README's older TODO list accurately describes current media-type or transformer support.
- Do not edit generated sources or create router-specific tests in this module; router integration belongs to `vertx-web-openapi-router`.
