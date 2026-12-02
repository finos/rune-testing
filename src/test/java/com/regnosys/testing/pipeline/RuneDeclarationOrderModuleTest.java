package com.regnosys.testing.pipeline;

/*-
 * ===============
 * Rune Testing
 * ===============
 * Copyright (C) 2022 - 2024 REGnosys
 * ===============
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * 
 *      http://www.apache.org/licenses/LICENSE-2.0
 * 
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ===============
 */

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.regnosys.rosetta.common.serialisation.RosettaObjectMapper;
import com.regnosys.testing.CompiledCode;
import com.regnosys.testing.ModelHelper;
import com.rosetta.model.metafields.MetaFields;
import jakarta.inject.Inject;
import org.finos.rune.mapper.RuneJsonObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RuneDeclarationOrderModuleTest {

    // Upper-case names, so a generated field (zETA) does not match its property (ZETA) and Jackson cannot take the
    // field order: without the module the order would come from reflection on the getters.
    private static final String MODEL = """
            namespace order.test

            type Parent:
                ZETA string (0..1)
                ALPHA string (0..1)

            type Child extends Parent:
                MID string (0..*)
                BETA Parent (0..1)
                AARDVARK int (0..1)
            """;

    private static final String CHILD_JSON = """
            {"AARDVARK": 1, "ALPHA": "a", "BETA": {"ALPHA": "a", "ZETA": "z"}, "MID": ["m"], "ZETA": "z"}
            """;

    @Inject
    private ModelHelper modelHelper;

    private Class<?> childClass;

    @BeforeEach
    void setUp() throws Exception {
        PipelineTestHelper.setupInjector(this);
        CompiledCode compiledCode = modelHelper.generateAndCompileJava(MODEL);
        childClass = compiledCode.loadClass("order.test.Child");
    }

    @Test
    void naturalWritesInheritedThenOwnAttributesInDeclarationOrder() throws Exception {
        JsonNode written = write(JsonOutputOrder.NATURAL.applyTo(RosettaObjectMapper.getNewRosettaObjectMapper()));

        assertEquals(List.of("ZETA", "ALPHA", "MID", "BETA", "AARDVARK"), fieldNames(written));
        assertEquals(List.of("ZETA", "ALPHA"), fieldNames(written.get("BETA")));
    }

    @Test
    void alphabeticalAppliedAfterNaturalSortsAlphabetically() throws Exception {
        ObjectMapper mapper = JsonOutputOrder.ALPHABETICAL.applyTo(JsonOutputOrder.NATURAL.applyTo(RosettaObjectMapper.getNewRosettaObjectMapper()));

        assertEquals(List.of("AARDVARK", "ALPHA", "BETA", "MID", "ZETA"), fieldNames(write(mapper)));
    }

    @Test
    void naturalKeepsJacksonsOrderForATypeWhoseProcessDoesNotNameEveryProperty() throws Exception {
        // MetaFields.process visits "location" for the property JSON calls "scopedLocation", and never visits "address"
        MetaFields meta = MetaFields.builder().setScheme("s").setAddress("a").setScopedKey("k").setGlobalKey("g").build();

        assertEquals(RosettaObjectMapper.getNewRosettaObjectMapper().writeValueAsString(meta),
                JsonOutputOrder.NATURAL.applyTo(RosettaObjectMapper.getNewRosettaObjectMapper()).writeValueAsString(meta));
    }

    @Test
    void naturalKeepsAnExplicitPropertyOrder() throws Exception {
        ObjectMapper mapper = RosettaObjectMapper.getNewRosettaObjectMapper().addMixIn(childClass, ExplicitOrder.class);

        assertEquals(List.of("AARDVARK", "BETA", "MID", "ZETA", "ALPHA"), fieldNames(write(JsonOutputOrder.NATURAL.applyTo(mapper))));
    }

    @JsonPropertyOrder({"AARDVARK", "BETA", "MID", "ZETA", "ALPHA"})
    private interface ExplicitOrder {
    }

    @Test
    void applyingAnOrderToARuneJsonMapperFails() {
        assertThrows(IllegalArgumentException.class, () -> JsonOutputOrder.NATURAL.applyTo(new RuneJsonObjectMapper()));
    }

    private JsonNode write(ObjectMapper mapper) throws Exception {
        Object child = RosettaObjectMapper.getNewRosettaObjectMapper().readValue(CHILD_JSON, childClass);
        return new ObjectMapper().readTree(mapper.writeValueAsString(child));
    }

    private static List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        for (Iterator<String> it = node.fieldNames(); it.hasNext(); ) {
            names.add(it.next());
        }
        return names;
    }
}
