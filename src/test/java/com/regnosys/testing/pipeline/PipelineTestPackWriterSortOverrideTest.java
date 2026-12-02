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
import com.rosetta.model.lib.functions.RosettaFunction;
import com.rosetta.model.lib.transform.Projection;
import com.rosetta.model.lib.transform.SerializationFormat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineTestPackWriterSortOverrideTest {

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
    void functionSettingOverridesTheTreeSettingForThatFunctionOnly() {
        PipelineTreeConfig config = new PipelineTreeConfig()
                .withSortJsonPropertiesAlphabetically(true)
                .withSortJsonPropertiesAlphabetically(JsonProjectionFunction.class, false);

        assertFalse(config.isSortJsonPropertiesAlphabetically(JsonProjectionFunction.class));
        assertTrue(config.isSortJsonPropertiesAlphabetically(XmlProjectionFunction.class));
    }

    @Test
    void functionWithoutASettingUsesTheTreeSetting() {
        PipelineTreeConfig config = new PipelineTreeConfig().withSortJsonPropertiesAlphabetically(false);

        assertFalse(config.isSortJsonPropertiesAlphabetically(UnannotatedFunction.class));
    }
}
