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

    private static class Start implements RosettaFunction {
    }

    private static class MiddleA implements RosettaFunction {
    }

    @Projection(format = SerializationFormat.JSON)
    private static class JsonProjection implements RosettaFunction {
    }

    @Projection(format = SerializationFormat.XML)
    private static class XmlProjection implements RosettaFunction {
    }

    private static class Unannotated implements RosettaFunction {
    }

    private static final PipelineModel START = pipeline("start", Start.class, null);
    private static final PipelineModel MIDDLE_A = pipeline("middle-a", MiddleA.class, "start");

    @Test
    void eachPipelineGetsTheOrderOfItsLink() {
        // The function runs under two upstreams, and only its link from Start is alphabetical, as a tree can set it
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");
        PipelineModel fromMiddleA = pipeline("json-from-middle-a", JsonProjection.class, "middle-a");
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(Start.class, JsonOutputOrder.ALPHABETICAL);

        Map<String, JsonOutputOrder> orders = extension.resolveJsonOutputOrders(List.of(START, MIDDLE_A, fromStart, fromMiddleA), List.of(fromStart, fromMiddleA));

        assertEquals(Map.of("json-from-start", JsonOutputOrder.ALPHABETICAL, "json-from-middle-a", JsonOutputOrder.NATURAL), orders);
    }

    @Test
    void jsonProjectionWithoutALinkOrderIsNatural() {
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");

        assertEquals(Map.of("json-from-start", JsonOutputOrder.NATURAL),
                extension(JsonProjection.class).resolveJsonOutputOrders(List.of(START, fromStart), List.of(fromStart)));
    }

    @Test
    void orderOnAJsonProjectionFails() {
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> extension.resolveJsonOutputOrders(List.of(START, fromStart), List.of(fromStart)));
        assertTrue(e.getMessage().contains("JSON projection"), e.getMessage());
    }

    @Test
    void linkOrderFromAFunctionNoPipelineHasUpstreamFails() {
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(MiddleA.class, JsonOutputOrder.NATURAL);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> extension.resolveJsonOutputOrders(List.of(START, fromStart), List.of(fromStart)));
        assertTrue(e.getMessage().contains(MiddleA.class.getName()), e.getMessage());
    }

    @Test
    void linkOrderOnAProjectionInAnotherFormatFails() {
        PipelineModel fromStart = pipeline("xml-from-start", XmlProjection.class, "start");
        TransformTestExtension<XmlProjection> extension = extension(XmlProjection.class)
                .withJsonOutputOrder(Start.class, JsonOutputOrder.NATURAL);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> extension.resolveJsonOutputOrders(List.of(START, fromStart), List.of(fromStart)));
        assertTrue(e.getMessage().contains("neither a JSON projection"), e.getMessage());
    }

    @Test
    void linkOrderOnTheDefaultWriterOverridesTheExtensionOrder() {
        // The function runs under two upstreams on the legacy default writer, and only its link from Start is natural
        PipelineModel fromStart = pipeline("unannotated-from-start", Unannotated.class, "start");
        PipelineModel fromMiddleA = pipeline("unannotated-from-middle-a", Unannotated.class, "middle-a");
        TransformTestExtension<Unannotated> extension = extension(Unannotated.class)
                .withJsonOutputOrder(Start.class, JsonOutputOrder.NATURAL);

        Map<String, JsonOutputOrder> orders = extension.resolveJsonOutputOrders(List.of(START, MIDDLE_A, fromStart, fromMiddleA), List.of(fromStart, fromMiddleA));

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.NATURAL, "unannotated-from-middle-a", JsonOutputOrder.ALPHABETICAL), orders);
    }

    @Test
    void orderOnAProjectionInAnotherFormatFails() {
        PipelineModel xml = pipeline("xml-from-start", XmlProjection.class, "start");
        TransformTestExtension<XmlProjection> extension = extension(XmlProjection.class)
                .withJsonOutputOrder(JsonOutputOrder.NATURAL);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> extension.resolveJsonOutputOrders(List.of(START, xml), List.of(xml)));
        assertTrue(e.getMessage().contains("XML"), e.getMessage());
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingOnAProjectionInAnotherFormatStillDoesNotFail() {
        PipelineModel xml = pipeline("xml-from-start", XmlProjection.class, "start");
        TransformTestExtension<XmlProjection> extension = extension(XmlProjection.class)
                .withSortJsonPropertiesAlphabetically(false);

        assertDoesNotThrow(() -> extension.resolveJsonOutputOrders(List.of(START, xml), List.of(xml)));
    }

    @Test
    void orderOnTheDefaultWriterApplies() {
        PipelineModel unannotated = pipeline("unannotated-from-start", Unannotated.class, "start");
        TransformTestExtension<Unannotated> extension = extension(Unannotated.class)
                .withJsonOutputOrder(JsonOutputOrder.NATURAL);

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.NATURAL),
                extension.resolveJsonOutputOrders(List.of(START, unannotated), List.of(unannotated)));
    }

    @Test
    void startingJsonProjectionTakesTheStartingLinkOrder() {
        // As a tree sets it with starting(PROJECTION, JsonProjection.class).withJsonOutputOrder(ALPHABETICAL)
        PipelineModel starting = pipeline("json-starting", JsonProjection.class, null);
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withStartingJsonOutputOrder(JsonOutputOrder.ALPHABETICAL);

        assertEquals(Map.of("json-starting", JsonOutputOrder.ALPHABETICAL),
                extension.resolveJsonOutputOrders(List.of(starting), List.of(starting)));
    }

    @Test
    void orderOnAJsonProjectionFailsEvenWhenItsLinkHasAnOrder() {
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                .withJsonOutputOrder(Start.class, JsonOutputOrder.NATURAL);

        assertThrows(IllegalArgumentException.class,
                () -> extension.resolveJsonOutputOrders(List.of(START, fromStart), List.of(fromStart)));
    }

    @Test
    void linkOrderForAPipelineNotUnderTestIsAccepted() {
        // Only the pipeline from Start is under test, but the function also runs from MiddleA, as in the tree
        PipelineModel fromStart = pipeline("json-from-start", JsonProjection.class, "start");
        PipelineModel fromMiddleA = pipeline("json-from-middle-a", JsonProjection.class, "middle-a");
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(Start.class, JsonOutputOrder.ALPHABETICAL)
                .withJsonOutputOrder(MiddleA.class, JsonOutputOrder.NATURAL);

        assertEquals(Map.of("json-from-start", JsonOutputOrder.ALPHABETICAL),
                extension.resolveJsonOutputOrders(List.of(START, MIDDLE_A, fromStart, fromMiddleA), List.of(fromStart)));
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingSetsTheDefaultWriterOrder() {
        PipelineModel unannotated = pipeline("unannotated-from-start", Unannotated.class, "start");
        TransformTestExtension<Unannotated> extension = extension(Unannotated.class)
                .withSortJsonPropertiesAlphabetically(false);

        assertEquals(Map.of("unannotated-from-start", JsonOutputOrder.NATURAL),
                extension.resolveJsonOutputOrders(List.of(START, unannotated), List.of(unannotated)));
    }

    @Test
    void givingALinkTwoDifferentOrdersFails() {
        TransformTestExtension<JsonProjection> extension = extension(JsonProjection.class)
                .withJsonOutputOrder(Start.class, JsonOutputOrder.NATURAL);

        assertThrows(IllegalArgumentException.class, () -> extension.withJsonOutputOrder(Start.class, JsonOutputOrder.ALPHABETICAL));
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
