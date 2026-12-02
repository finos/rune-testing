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
import com.regnosys.testing.serialisation.DefaultModelSerialisation;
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

    // This module's test classpath has no model config, so its default writer is the legacy one
    private final DefaultModelSerialisation legacy = DefaultModelSerialisation.resolve(getClass().getClassLoader());

    @Test
    void jsonProjectionAnnotationHonoursAnOrder() {
        assertTrue(legacy.honoursJsonOutputOrder(JsonProjectionFunction.class, null));
    }

    @Test
    void otherProjectionFormatDoesNotHonourAnOrder() {
        assertFalse(legacy.honoursJsonOutputOrder(XmlProjectionFunction.class, null));
    }

    @Test
    void functionOnTheLegacyDefaultWriterHonoursAnOrder() {
        assertTrue(legacy.honoursJsonOutputOrder(UnannotatedFunction.class, null));
    }

    @Test
    @SuppressWarnings("deprecation")
    void xmlPipelineSerialisationDoesNotHonourAnOrder() {
        PipelineModel.Serialisation xml = new PipelineModel.Serialisation(PipelineModel.Serialisation.Format.XML, null);
        assertFalse(legacy.honoursJsonOutputOrder(UnannotatedFunction.class, xml));
    }

    @Test
    void defaultWriterOrderIsTheLinksElseTheTrees() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withDefaultJsonOutputOrder(JsonOutputOrder.NATURAL)
                .starting(TransformType.ENRICH, UnannotatedFunction.class)
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.ENRICH, XmlProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL));

        assertEquals(JsonOutputOrder.ALPHABETICAL, config.getDefaultWriterJsonOutputOrder(UnannotatedFunction.class, XmlProjectionFunction.class));
        assertEquals(JsonOutputOrder.NATURAL, config.getDefaultWriterJsonOutputOrder(null, UnannotatedFunction.class));
    }

    @Test
    void linkWithoutAnOrderIsNaturalWhateverTheTreeDefault() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withDefaultJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                .add(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class);

        assertEquals(JsonOutputOrder.NATURAL, config.getProjectionJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void addingALinkAgainWithTheSameOrderIsAllowed() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL))
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL));

        assertEquals(JsonOutputOrder.NATURAL, config.getProjectionJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void addingALinkAgainWithADifferentOrderLeavesItsFilterUnchanged() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class)
                        .withJsonOutputOrder(JsonOutputOrder.NATURAL)
                        .withTestPackIdFilter(id -> id.equals("a")));

        assertThrows(IllegalArgumentException.class, () ->
                config.add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class)
                        .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                        .withTestPackIdFilter(id -> id.equals("b"))));

        assertFalse(config.getEdgeTestPackIdFilter(UnannotatedFunction.class, JsonProjectionFunction.class).test("b"));
    }

    @Test
    void addingALinkAgainWithADifferentOrderFails() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.NATURAL));

        assertThrows(IllegalArgumentException.class, () ->
                config.add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class).withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)));
    }

    @Test
    void orderAppliesOnlyToItsLink() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withDefaultJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class)
                        .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL))
                .add(XmlProjectionFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class);

        assertEquals(JsonOutputOrder.ALPHABETICAL, config.getProjectionJsonOutputOrder(UnannotatedFunction.class, JsonProjectionFunction.class));
        assertEquals(JsonOutputOrder.NATURAL, config.getProjectionJsonOutputOrder(XmlProjectionFunction.class, JsonProjectionFunction.class));
    }

    @Test
    void startingLinkTakesItsOrder() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(PipelineLink.starting(TransformType.PROJECTION, JsonProjectionFunction.class)
                        .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL));

        assertEquals(1, config.getStarting().size());
        assertEquals(JsonOutputOrder.ALPHABETICAL, config.getProjectionJsonOutputOrder(null, JsonProjectionFunction.class));
    }

    @Test
    void linkTakesItsTestPackIdFilter() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(PipelineLink.starting(TransformType.ENRICH, UnannotatedFunction.class)
                        .withTestPackIdFilter(id -> id.startsWith("a")))
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class)
                        .withTestPackIdFilter(id -> id.endsWith("z")));

        assertTrue(config.getEdgeTestPackIdFilter(null, UnannotatedFunction.class).test("ab"));
        assertFalse(config.getEdgeTestPackIdFilter(null, UnannotatedFunction.class).test("ba"));
        assertTrue(config.getEdgeTestPackIdFilter(UnannotatedFunction.class, JsonProjectionFunction.class).test("az"));
        assertFalse(config.getEdgeTestPackIdFilter(UnannotatedFunction.class, JsonProjectionFunction.class).test("za"));
    }

    @Test
    void linkWithoutAFilterTakesEveryTestPack() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .add(PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class));

        assertTrue(config.getEdgeTestPackIdFilter(UnannotatedFunction.class, JsonProjectionFunction.class).test("anything"));
    }

    @Test
    void withMethodsLeaveTheOriginalLinkUnchanged() {
        PipelineLink link = PipelineLink.of(UnannotatedFunction.class, TransformType.PROJECTION, JsonProjectionFunction.class);
        PipelineLink ordered = link.withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL).withTestPackIdFilter(id -> false);

        assertTrue(link.getJsonOutputOrder().isEmpty());
        assertTrue(link.getTestPackIdFilter().isEmpty());
        assertEquals(JsonOutputOrder.ALPHABETICAL, ordered.getJsonOutputOrder().orElseThrow());
        assertTrue(ordered.getTestPackIdFilter().isPresent());
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedSortSettingSetsTheDefaultOrder() {
        PipelineTreeConfig sorted = new PipelineTreeConfig().withSortJsonPropertiesAlphabetically(true);
        PipelineTreeConfig unsorted = new PipelineTreeConfig().withSortJsonPropertiesAlphabetically(false);

        assertEquals(JsonOutputOrder.ALPHABETICAL, sorted.getDefaultJsonOutputOrder());
        assertEquals(JsonOutputOrder.NATURAL, unsorted.getDefaultJsonOutputOrder());
        assertTrue(sorted.isSortJsonPropertiesAlphabetically());
        assertFalse(unsorted.isSortJsonPropertiesAlphabetically());
    }
}
