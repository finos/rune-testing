package com.regnosys.testing.transform;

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

import com.google.inject.AbstractModule;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.regnosys.testing.pipeline.JsonOutputOrder;
import com.rosetta.model.lib.functions.RosettaFunction;
import com.rosetta.model.lib.transform.Projection;
import com.rosetta.model.lib.transform.SerializationFormat;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransformTestExtensionJsonOutputOrderTest {

    @Projection(format = SerializationFormat.JSON)
    private static class JsonProjection implements RosettaFunction {
    }

    @Projection(format = SerializationFormat.XML)
    private static class XmlProjection implements RosettaFunction {
    }

    private static class Unannotated implements RosettaFunction {
    }

    @Test
    void jsonProjectionWithoutAnOrderIsNatural() {
        PipelineModel json = pipeline("json-from-start", JsonProjection.class, "start");

        assertEquals(Map.of("json-from-start", JsonOutputOrder.NATURAL),
                extension(JsonProjection.class).resolveJsonOutputOrders(List.of(json)));
    }

    @Test
    void defaultWriterWithoutAnOrderIsAlphabetical() {
        PipelineModel unannotated = pipeline("unannotated-from-start", Unannotated.class, "start");

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.ALPHABETICAL),
                extension(Unannotated.class).resolveJsonOutputOrders(List.of(unannotated)));
    }

    @Test
    void orderAppliesToTheDefaultWriter() {
        PipelineModel unannotated = pipeline("unannotated-from-start", Unannotated.class, "start");
        TransformTestExtension<Unannotated> extension = extension(Unannotated.class)
                .withJsonOutputOrder(JsonOutputOrder.NATURAL);

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.NATURAL), extension.resolveJsonOutputOrders(List.of(unannotated)));
    }

    @Test
    void orderAppliesToEveryPipelineUnderTest() {
        // As with withIncludeAllPipelinesForFunction(true), where the function runs under two upstreams
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");
        PipelineModel fromMiddle = pipeline("json-from-middle", JsonProjection.class, "middle");
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL);

        assertEquals(Map.of("json-from-start", JsonOutputOrder.ALPHABETICAL, "json-from-middle", JsonOutputOrder.ALPHABETICAL),
                extension.resolveJsonOutputOrders(List.of(fromStart, fromMiddle)));
    }

    @Test
    void orderOnAProjectionInAnotherFormatFails() {
        PipelineModel xml = pipeline("xml-from-start", XmlProjection.class, "start");
        TransformTestExtension<XmlProjection> extension = extension(XmlProjection.class)
                .withJsonOutputOrder(JsonOutputOrder.NATURAL);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> extension.resolveJsonOutputOrders(List.of(xml)));
        assertTrue(e.getMessage().contains("XML"), e.getMessage());
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingOnAProjectionInAnotherFormatStillDoesNotFail() {
        PipelineModel xml = pipeline("xml-from-start", XmlProjection.class, "start");
        TransformTestExtension<XmlProjection> extension = extension(XmlProjection.class)
                .withSortJsonPropertiesAlphabetically(false);

        assertDoesNotThrow(() -> extension.resolveJsonOutputOrders(List.of(xml)));
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingAfterAnOrderReachesOnlyTheDefaultWriter() {
        PipelineModel unannotated = pipeline("unannotated-from-start", Unannotated.class, "start");
        PipelineModel json = pipeline("json-from-start", JsonProjection.class, "start");

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.ALPHABETICAL),
                extension(Unannotated.class).withJsonOutputOrder(JsonOutputOrder.NATURAL).withSortJsonPropertiesAlphabetically(true)
                        .resolveJsonOutputOrders(List.of(unannotated)));
        assertEquals(Map.of("json-from-start", JsonOutputOrder.NATURAL),
                extension(JsonProjection.class).withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL).withSortJsonPropertiesAlphabetically(true)
                        .resolveJsonOutputOrders(List.of(json)));
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingSetsOnlyTheDefaultWriterOrder() {
        PipelineModel unannotated = pipeline("unannotated-from-start", Unannotated.class, "start");
        PipelineModel json = pipeline("json-from-start", JsonProjection.class, "start");

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.NATURAL),
                extension(Unannotated.class).withSortJsonPropertiesAlphabetically(false).resolveJsonOutputOrders(List.of(unannotated)));
        assertEquals(Map.of("json-from-start", JsonOutputOrder.NATURAL),
                extension(JsonProjection.class).withSortJsonPropertiesAlphabetically(true).resolveJsonOutputOrders(List.of(json)));
    }

    private static <T> TransformTestExtension<T> extension(Class<T> funcType) {
        return new TransformTestExtension<>(new AbstractModule() {
        }, Path.of("unused"), funcType);
    }

    private static PipelineModel pipeline(String id, Class<?> function, String upstreamPipelineId) {
        PipelineModel.Transform transform = new PipelineModel.Transform(TransformType.PROJECTION, function.getName(), "Input", "Output");
        return new PipelineModel(id, id, transform, upstreamPipelineId, null, null, null);
    }
}
