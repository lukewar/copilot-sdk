/*---------------------------------------------------------------------------------------------
 *  Copyright (c) Microsoft Corporation. All rights reserved.
 *--------------------------------------------------------------------------------------------*/

package com.github.copilot.tool.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.github.copilot.rpc.ToolInvocation;
import com.github.copilot.tool.Param;

class ParamSchemaCoercionTest {

    private static final ObjectMapper MAPPER = configuredMapper();

    @Test
    void buildSchemaFromParams_enrichesDescriptionDefaultAndRequired() {
        Param<String> query = Param.of(String.class, "query", "Search query");
        Param<Integer> limit = Param.of(Integer.class, "limit", "Maximum results", false, "10");

        Map<String, Object> schema = ParamSchemaCoercion.buildSchemaFromParams(MAPPER, query, limit);

        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
        @SuppressWarnings("unchecked")
        Map<String, Object> querySchema = (Map<String, Object>) properties.get("query");
        @SuppressWarnings("unchecked")
        Map<String, Object> limitSchema = (Map<String, Object>) properties.get("limit");

        assertEquals("Search query", querySchema.get("description"));
        assertEquals("Maximum results", limitSchema.get("description"));
        assertEquals(10, limitSchema.get("default"));
        assertEquals(java.util.List.of("query"), schema.get("required"));
    }

    @Test
    void coerceArg_throwsWhenRequiredParameterMissing() {
        Param<String> required = Param.of(String.class, "query", "Search query");

        ToolInvocation invocation = new ToolInvocation().setArguments(MAPPER.valueToTree(Map.of()));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ParamSchemaCoercion.coerceArg(invocation, required, MAPPER));
        assertTrue(ex.getMessage().contains("Required parameter 'query' is missing"));
    }

    @Test
    void coerceArg_returnsDefaultAndOptionalEmptyWhenMissing() {
        Param<Integer> limit = Param.of(Integer.class, "limit", "Maximum results", false, "10");
        Param<OptionalInt> count = Param.of(OptionalInt.class, "count", "Optional count", false, "");
        ToolInvocation invocation = new ToolInvocation().setArguments(MAPPER.valueToTree(Map.of()));

        Integer coercedLimit = ParamSchemaCoercion.coerceArg(invocation, limit, MAPPER);
        OptionalInt coercedCount = ParamSchemaCoercion.coerceArg(invocation, count, MAPPER);

        assertEquals(10, coercedLimit);
        assertTrue(coercedCount.isEmpty());
    }

    private static ObjectMapper configuredMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        mapper.setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);
        return mapper;
    }
}
