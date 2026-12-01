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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.regnosys.rosetta.common.transform.FunctionNameHelper;
import org.finos.rune.mapper.RuneJsonObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/**
 * Verifies {@link PipelineTestPackWriter} resolves its default JSON mapper through
 * {@link com.regnosys.testing.serialisation.DefaultModelSerialisation}, as
 * {@link com.regnosys.testing.transform.TransformTestExtension} does.
 * <p>
 * This module's own test classpath carries no {@code rune-config.yml}/{@code rosetta-config.yml}, so it
 * guards the legacy leg: a model that does not opt in keeps the legacy mapper. The {@code RUNE_JSON} leg is
 * covered against the resolver in {@code DefaultModelSerialisationTest}, which controls the classloader; a
 * test here could cover it by overriding {@link PipelineTestPackWriter#defaultSerialisation()}.
 */
class PipelineTestPackWriterDefaultSerialisationTest {

    private final PipelineTestPackWriter writer = new PipelineTestPackWriter(
            Mockito.mock(PipelineTreeBuilder.class),
            Mockito.mock(PipelineFunctionRunnerProvider.class),
            Mockito.mock(PipelineModelBuilder.class),
            Mockito.mock(FunctionNameHelper.class));

    @Test
    void defaultsToLegacyMapperWhenNoModelConfigIsOnTheClasspath() {
        ObjectMapper defaultJsonObjectMapper = writer.defaultSerialisation().getObjectMapper();

        assertFalse(defaultJsonObjectMapper instanceof RuneJsonObjectMapper);
    }

    @Test
    void resolvesANewMapperForEachRun() {
        // Each run configures the mapper from its own config (e.g. sortJsonPropertiesAlphabetically), so two runs
        // of one writer must not share a mapper
        assertNotSame(writer.defaultSerialisation().getObjectMapper(), writer.defaultSerialisation().getObjectMapper());
    }
}
