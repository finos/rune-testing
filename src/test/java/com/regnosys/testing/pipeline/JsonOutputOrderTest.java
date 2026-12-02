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

import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.functions.RosettaFunction;
import com.rosetta.model.lib.transform.Projection;
import com.rosetta.model.lib.transform.SerializationFormat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonOutputOrderTest {

    @Projection(format = SerializationFormat.JSON)
    private static class JsonProjectionFunction implements RosettaFunction {
    }

    @Projection(format = SerializationFormat.XML)
    private static class XmlProjectionFunction implements RosettaFunction {
    }

    private static class UnannotatedFunction implements RosettaFunction {
    }

    @Test
    void jsonProjectionAnnotationWritesJsonProjection() {
        assertTrue(PipelineTestPackWriter.writesJsonProjection(JsonProjectionFunction.class, null));
    }

    @Test
    void otherProjectionFormatDoesNotWriteJsonProjection() {
        assertFalse(PipelineTestPackWriter.writesJsonProjection(XmlProjectionFunction.class, null));
    }

    @Test
    void functionOnTheDefaultWriterDoesNotWriteJsonProjection() {
        assertFalse(PipelineTestPackWriter.writesJsonProjection(UnannotatedFunction.class, null));
    }

    @Test
    @SuppressWarnings("deprecation")
    void jsonPipelineSerialisationWritesJsonProjection() {
        PipelineModel.Serialisation json = new PipelineModel.Serialisation(PipelineModel.Serialisation.Format.JSON, null);
        assertTrue(PipelineTestPackWriter.writesJsonProjection(UnannotatedFunction.class, json));
    }

    @Test
    void linkOrderOverridesTheTreeSettingForThatLinkOnly() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withDefaultJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                .starting(TransformType.REPORT, UnannotatedFunction.class)
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL)
                .add(XmlProjectionFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class);

        assertEquals(JsonOutputOrder.NATURAL, config.getJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
        assertEquals(JsonOutputOrder.ALPHABETICAL, config.getJsonOutputOrder(XmlProjectionFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void linkWithoutAnOrderUsesTheTreeSetting() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withDefaultJsonOutputOrder(JsonOutputOrder.NATURAL)
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class);

        assertEquals(JsonOutputOrder.NATURAL, config.getJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void addingALinkAgainWithTheSameOrderIsAllowed() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL)
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL);

        assertEquals(JsonOutputOrder.NATURAL, config.getJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void addingALinkAgainWithADifferentOrderFails() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL);

        assertThrows(IllegalArgumentException.class, () ->
                config.add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL));
    }

    @Test
    void orderAppliesOnlyToTheLinkAddedJustBeforeIt() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withDefaultJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class)
                .withJsonOutputOrder(JsonOutputOrder.NATURAL)
                .add(XmlProjectionFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class);

        assertEquals(JsonOutputOrder.NATURAL, config.getJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
        assertEquals(JsonOutputOrder.ALPHABETICAL, config.getJsonOutputOrder(XmlProjectionFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void orderAfterStartingAppliesToTheStartingLink() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .starting(TransformType.PROJECTION, JsonProjectionFunction.class)
                .withJsonOutputOrder(JsonOutputOrder.NATURAL);

        assertEquals(JsonOutputOrder.NATURAL, config.getJsonOutputOrder(null, JsonProjectionFunction.class));
    }

    @Test
    void orderBeforeAnyLinkFails() {
        PipelineTreeConfig config = new PipelineTreeConfig();

        assertThrows(IllegalStateException.class, () -> config.withJsonOutputOrder(JsonOutputOrder.NATURAL));
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingSetsTheDefaultOrder() {
        PipelineTreeConfig sorted = new PipelineTreeConfig().withSortJsonPropertiesAlphabetically(true);
        PipelineTreeConfig unsorted = new PipelineTreeConfig().withSortJsonPropertiesAlphabetically(false);

        assertEquals(JsonOutputOrder.ALPHABETICAL, sorted.getDefaultJsonOutputOrder());
        assertEquals(JsonOutputOrder.NATURAL, unsorted.getDefaultJsonOutputOrder());
        assertFalse(unsorted.isSortJsonPropertiesAlphabetically());
    }
}
