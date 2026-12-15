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
package io.vertx.tests.test;

import static com.google.common.truth.Truth.assertThat;
import static io.vertx.core.http.HttpMethod.GET;
import static io.vertx.tests.ResourceHelper.getRelatedTestResourcePath;

import io.vertx.core.http.HttpClientResponse;
import io.vertx.core.json.JsonObject;
import io.vertx.junit5.Timeout;
import io.vertx.junit5.VertxTestContext;
import io.vertx.openapi.validation.ValidatableResponse;
import io.vertx.openapi.validation.ValidatedRequest;
import io.vertx.tests.test.base.ContractTestBase;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DeepObjectTest extends ContractTestBase {
  private static final Path CONTRACT_FILE = getRelatedTestResourcePath(DeepObjectTest.class)
      .resolve("contract_various_scenarios.yaml");

  @Timeout(value = 10, timeUnit = TimeUnit.SECONDS)
  @Test
  @DisplayName("Test that a query parameter of style deepObject is transformed into a typed object")
  void testDeepObjectInQuery(VertxTestContext testContext) {
    String operationId = "deepObject";
    JsonObject expected = new JsonObject().put("name", "R&D").put("size", 3);

    Function<ValidatedRequest, ValidatableResponse> requestProcessor = req -> {
      assertThat(req.getQuery().get("filter").getJsonObject()).isEqualTo(expected);
      return ValidatableResponse.create(200);
    };

    Consumer<HttpClientResponse> responseVerifier = resp -> testContext.verify(() -> {
      assertThat(resp.statusCode()).isEqualTo(200);
      testContext.completeNow();
    });

    loadContract(CONTRACT_FILE, testContext)
        .compose(v -> createServerWithRequestProcessor(requestProcessor, operationId, testContext))
        .compose(v -> sendAndVerifyRequest(createRequest(GET, "/deepObject?filter[name]=R%26D&filter[size]=3"),
            responseVerifier, testContext))
        .onFailure(testContext::failNow);
  }
}
