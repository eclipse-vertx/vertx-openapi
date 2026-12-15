/*
 * Copyright (c) 2011-2025 Contributors to the Eclipse Foundation
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0, or the Apache License, Version 2.0
 * which is available at https://www.apache.org/licenses/LICENSE-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
 */
package io.vertx.openapi.validation.transformer;

import static io.vertx.openapi.validation.ValidatorException.createUnsupportedTransformation;

import io.vertx.openapi.contract.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * <p>
 * +------------+---------+--------+----------+-----------+-------------------------------------------+
 * | style      | explode | empty  | string   | array     | object                                    |
 * +------------+---------+--------+----------+-----------+-------------------------------------------+
 * | deepObject | true    | n/a    | n/a      | n/a       | dummy[role]=admin&dummy[firstName]=Alex   |
 * +------------+---------+--------+----------+-----------+-------------------------------------------+
 */
public class DeepObjectTransformer extends ParameterTransformer {

  /**
   * Matches only an &amp; that is followed by the next name[key]=, because the values are already decoded and can
   * contain an &amp; as well.
   */
  private static final Pattern PATTERN = Pattern.compile("&(?=[^&=\\[\\]]+\\[[^&=]*]=)");

  @Override
  protected String[] getObjectKeysAndValues(Parameter parameter, String rawValue) {
    String prefix = parameter.getName() + "[";

    List<String> keysAndValues = new ArrayList<>();
    for (String entry : PATTERN.split(rawValue)) {
      int keyEnd = entry.indexOf(']');
      if (entry.startsWith(prefix) && entry.startsWith("]=", keyEnd)) {
        keysAndValues.add(entry.substring(prefix.length(), keyEnd));
        keysAndValues.add(entry.substring(keyEnd + 2));
      }
    }

    return keysAndValues.toArray(new String[0]);
  }

  @Override
  public Object transformArray(Parameter parameter, String rawValue) {
    throw createUnsupportedTransformation(parameter.getStyle(), parameter.getSchemaType());
  }

  @Override
  protected String[] getArrayValues(Parameter parameter, String rawValue) {
    // this is never called due to transformArray overridden and throwing an exception.
    return null;
  }

}
