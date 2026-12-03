package com.regnosys.testing.pipeline;

/*-
 * ===============
 * Rune Testing
 * ===============
 * Copyright (C) 2022 - 2026 REGnosys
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

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.regnosys.rosetta.common.serialisation.RosettaObjectMapper;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.RosettaModelObject;
import com.rosetta.model.lib.functions.RosettaFunction;
import com.rosetta.model.lib.transform.Projection;
import com.rosetta.model.lib.transform.SerializationFormat;
import org.junit.jupiter.api.Test;

import javax.xml.validation.Validator;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineFunctionRunnerProviderImplTest {

    @Projection(format = SerializationFormat.JSON)
    private static class JsonProjectionFunction implements RosettaFunction {
    }

    @Projection(format = SerializationFormat.XML)
    private static class XmlProjectionFunction implements RosettaFunction {
    }

    private static class UnannotatedFunction implements RosettaFunction {
    }

    // Declared out of alphabetical order, so only a sorting writer is sure to put apple first
    @JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
    private static class FieldsOutOfAlphabeticalOrder {
        private final String zebra = "z";
        private final String apple = "a";
    }

    private final PipelineFunctionRunnerProviderImpl provider = new PipelineFunctionRunnerProviderImpl();
    private final ObjectWriter defaultWriter = RosettaObjectMapper.getNewRosettaObjectMapper().writer();

    @Test
    void jsonProjectionOutputIsSortedWhenSortingIsRequested() throws Exception {
        ObjectWriter writer = provider.createOutputWriter(JsonProjectionFunction.class, null, defaultWriter, JsonOutputOrder.ALPHABETICAL);

        String json = writer.writeValueAsString(new FieldsOutOfAlphabeticalOrder());

        assertTrue(writer.getConfig().isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertTrue(json.indexOf("apple") < json.indexOf("zebra"), json);
        assertTrue(json.contains("\n"), "pretty-printed: " + json);
    }

    @Test
    @SuppressWarnings("deprecation") // the pipeline serialisation is a deprecated fallback for pre-annotation models
    void jsonPipelineSerialisationOutputIsSortedWhenSortingIsRequested() {
        PipelineModel.Serialisation json = new PipelineModel.Serialisation(PipelineModel.Serialisation.Format.JSON, null);

        ObjectWriter writer = provider.createOutputWriter(UnannotatedFunction.class, json, defaultWriter, JsonOutputOrder.ALPHABETICAL);

        assertTrue(writer.getConfig().isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
    }

    @Test
    void jsonProjectionOutputIsNotSortedWhenSortingIsNotRequested() {
        ObjectWriter writer = provider.createOutputWriter(JsonProjectionFunction.class, null, defaultWriter, JsonOutputOrder.NATURAL);

        assertFalse(writer.getConfig().isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
    }

    @Test
    void implSignatureWithoutAnOrderPassesNatural() {
        List<JsonOutputOrder> orders = new ArrayList<>();
        PipelineFunctionRunnerProviderImpl recording = new PipelineFunctionRunnerProviderImpl() {
            @Override
            public PipelineFunctionRunner create(TransformType transformType, Class<? extends RosettaModelObject> inputType, Class<?> functionType,
                                                 PipelineModel.Serialisation inputSerialisation, PipelineModel.Serialisation outputSerialisation,
                                                 ObjectMapper defaultJsonObjectMapper, ObjectWriter defaultJsonObjectWriter,
                                                 JsonOutputOrder jsonOutputOrder, Validator outputXsdValidator) {
                orders.add(jsonOutputOrder);
                return null;
            }
        };

        recording.create(null, null, JsonProjectionFunction.class, null, null, null, defaultWriter, null);

        assertEquals(List.of(JsonOutputOrder.NATURAL), orders);
    }

    @Test
    void xmlProjectionOutputIsNotSortedWhenSortingIsRequested() {
        ObjectWriter writer = provider.createOutputWriter(XmlProjectionFunction.class, null, defaultWriter, JsonOutputOrder.ALPHABETICAL);

        assertNotSame(defaultWriter, writer);
        assertFalse(writer.getConfig().isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
    }
}
