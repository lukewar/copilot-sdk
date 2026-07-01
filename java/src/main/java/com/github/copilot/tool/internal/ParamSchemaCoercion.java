/*---------------------------------------------------------------------------------------------
 *  Copyright (c) Microsoft Corporation. All rights reserved.
 *--------------------------------------------------------------------------------------------*/

package com.github.copilot.tool.internal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.copilot.rpc.ToolInvocation;
import com.github.copilot.tool.Param;

/**
 * Internal runtime mapping between {@link Param} metadata and invocation
 * payloads for tool-as-lambda APIs.
 */
public final class ParamSchemaCoercion {

    private ParamSchemaCoercion() {
    }

    /**
     * Builds a JSON Schema map from zero or more {@link Param} descriptors.
     */
    public static Map<String, Object> buildSchemaFromParams(ObjectMapper mapper, Param<?>... params) {
        if (params.length == 0) {
            return Map.of("type", "object", "properties", Map.of(), "required", List.of());
        }

        List<String> requiredNames = new ArrayList<>();
        Map<String, Object> properties = new LinkedHashMap<>();

        for (Param<?> param : params) {
            Map<String, Object> propSchema = schemaForClass(param.type());

            Map<String, Object> enriched = new LinkedHashMap<>(propSchema);
            enriched.put("description", param.description());
            if (param.hasDefaultValue()) {
                enriched.put("default", coerceDefaultValue(param, mapper));
            }

            properties.put(param.name(), Collections.unmodifiableMap(enriched));
            if (param.required()) {
                requiredNames.add(param.name());
            }
        }

        return Map.of("type", "object", "properties", Collections.unmodifiableMap(properties), "required",
                Collections.unmodifiableList(requiredNames));
    }

    /**
     * Coerces a single invocation argument into the target type from
     * {@link Param#type()}.
     */
    @SuppressWarnings("unchecked")
    public static <T> T coerceArg(ToolInvocation invocation, Param<T> param, ObjectMapper mapper) {
        Map<String, Object> args = invocation.getArguments();
        Object raw = (args != null) ? args.get(param.name()) : null;

        if (raw == null) {
            if (param.hasDefaultValue()) {
                return coerceDefaultValue(param, mapper);
            } else if (!param.required()) {
                return (T) emptyOptionalOrNull(param.type());
            } else {
                throw new IllegalArgumentException(
                        "Required parameter '" + param.name() + "' is missing from tool invocation");
            }
        }

        Class<T> type = param.type();
        if (type == java.util.OptionalInt.class) {
            try {
                return (T) java.util.OptionalInt.of(((Number) raw).intValue());
            } catch (ClassCastException ex) {
                throw new IllegalArgumentException("Parameter '" + param.name()
                        + "' expected a numeric value for OptionalInt, got: " + raw.getClass().getSimpleName(), ex);
            }
        }
        if (type == java.util.OptionalLong.class) {
            try {
                return (T) java.util.OptionalLong.of(((Number) raw).longValue());
            } catch (ClassCastException ex) {
                throw new IllegalArgumentException("Parameter '" + param.name()
                        + "' expected a numeric value for OptionalLong, got: " + raw.getClass().getSimpleName(), ex);
            }
        }
        if (type == java.util.OptionalDouble.class) {
            try {
                return (T) java.util.OptionalDouble.of(((Number) raw).doubleValue());
            } catch (ClassCastException ex) {
                throw new IllegalArgumentException("Parameter '" + param.name()
                        + "' expected a numeric value for OptionalDouble, got: " + raw.getClass().getSimpleName(), ex);
            }
        }

        try {
            return mapper.convertValue(raw, type);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Failed to coerce parameter '" + param.name() + "' to type " + type.getSimpleName(), ex);
        }
    }

    /**
     * Coerces a parameter default value string into the target type.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T> T coerceDefaultValue(Param<T> param, ObjectMapper mapper) {
        String defaultValue = param.defaultValue();
        Class<T> type = param.type();
        try {
            if (type == String.class) {
                return type.cast(defaultValue);
            }
            if (type == Integer.class || type == int.class) {
                T result = (T) Integer.valueOf(defaultValue);
                return result;
            }
            if (type == Long.class || type == long.class) {
                T result = (T) Long.valueOf(defaultValue);
                return result;
            }
            if (type == Double.class || type == double.class) {
                T result = (T) Double.valueOf(defaultValue);
                return result;
            }
            if (type == Float.class || type == float.class) {
                T result = (T) Float.valueOf(defaultValue);
                return result;
            }
            if (type == Short.class || type == short.class) {
                T result = (T) Short.valueOf(defaultValue);
                return result;
            }
            if (type == Byte.class || type == byte.class) {
                T result = (T) Byte.valueOf(defaultValue);
                return result;
            }
            if (type == Boolean.class || type == boolean.class) {
                T result = (T) Boolean.valueOf(defaultValue);
                return result;
            }
            if (type.isEnum()) {
                Class<? extends Enum> enumType = (Class<? extends Enum>) type;
                return type.cast(Enum.valueOf(enumType, defaultValue));
            }
            return mapper.readValue(defaultValue, type);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to apply default value '" + defaultValue + "' for parameter '"
                    + param.name() + "' of type " + type.getSimpleName(), ex);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Map<String, Object> schemaForClass(Class<?> type) {
        if (type == int.class || type == Integer.class || type == long.class || type == Long.class || type == byte.class
                || type == Byte.class || type == short.class || type == Short.class) {
            return Map.of("type", "integer");
        }
        if (type == double.class || type == Double.class || type == float.class || type == Float.class) {
            return Map.of("type", "number");
        }
        if (type == boolean.class || type == Boolean.class) {
            return Map.of("type", "boolean");
        }
        if (type == char.class || type == Character.class) {
            return Map.of("type", "string");
        }
        if (type == String.class) {
            return Map.of("type", "string");
        }
        if (type == java.util.UUID.class) {
            return Map.of("type", "string", "format", "uuid");
        }
        if (type == java.util.OptionalInt.class || type == java.util.OptionalLong.class) {
            return Map.of("type", "integer");
        }
        if (type == java.util.OptionalDouble.class) {
            return Map.of("type", "number");
        }
        if (type == java.time.OffsetDateTime.class || type == java.time.LocalDateTime.class
                || type == java.time.Instant.class || type == java.time.ZonedDateTime.class) {
            return Map.of("type", "string", "format", "date-time");
        }
        if (type == java.time.LocalDate.class) {
            return Map.of("type", "string", "format", "date");
        }
        if (type == java.time.LocalTime.class) {
            return Map.of("type", "string", "format", "time");
        }
        if (type == com.fasterxml.jackson.databind.JsonNode.class || type == Object.class) {
            return Map.of();
        }
        if (type.isEnum()) {
            Class<? extends Enum> enumType = (Class<? extends Enum>) type;
            List<String> constants = Arrays.stream(enumType.getEnumConstants()).map(Enum::name)
                    .collect(Collectors.toList());
            return Map.of("type", "string", "enum", Collections.unmodifiableList(constants));
        }
        if (java.util.List.class.isAssignableFrom(type) || java.util.Collection.class.isAssignableFrom(type)
                || java.util.Set.class.isAssignableFrom(type)) {
            return Map.of("type", "array");
        }
        if (type.isArray()) {
            Map<String, Object> itemsSchema = schemaForClass(type.getComponentType());
            return Map.of("type", "array", "items", itemsSchema);
        }
        if (java.util.Map.class.isAssignableFrom(type)) {
            return Map.of("type", "object");
        }
        return Map.of("type", "object");
    }

    private static Object emptyOptionalOrNull(Class<?> type) {
        if (type == java.util.OptionalInt.class) {
            return java.util.OptionalInt.empty();
        }
        if (type == java.util.OptionalLong.class) {
            return java.util.OptionalLong.empty();
        }
        if (type == java.util.OptionalDouble.class) {
            return java.util.OptionalDouble.empty();
        }
        return null;
    }
}
