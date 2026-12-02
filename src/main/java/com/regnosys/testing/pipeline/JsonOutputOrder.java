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

import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.finos.rune.mapper.RuneJsonObjectMapper;

/**
 * The property order of a function's {@code JSON} output. Output the model's default writer writes is
 * {@link #ALPHABETICAL} unless set with {@link PipelineTreeConfig#withDefaultJsonOutputOrder(JsonOutputOrder)} or
 * {@code TransformTestExtension.withJsonOutputOrder(JsonOutputOrder)}; a {@code JSON} projection is {@link #NATURAL}
 * unless its link sets one with {@link PipelineLink#withJsonOutputOrder(JsonOutputOrder)} or
 * {@code TransformTestExtension.withJsonOutputOrder(Class, JsonOutputOrder)}.
 */
public enum JsonOutputOrder {
    /** Properties sorted alphabetically. */
    ALPHABETICAL,
    /**
     * A Rune type's properties in the order the type declares its attributes, inherited attributes first. Other
     * classes, and Rune types whose generated {@code process} does not name every property as JSON does, keep the order
     * Jackson gives them.
     */
    NATURAL;

    /**
     * Sets {@code mapper} to write properties in this order, and returns it. Call it before the mapper writes anything:
     * a mapper caches each type's property order the first time it writes that type, and keeps it.
     *
     * @throws IllegalArgumentException if {@code mapper} is a rune-json mapper, which keeps its own order
     */
    public ObjectMapper applyTo(ObjectMapper mapper) {
        if (mapper instanceof RuneJsonObjectMapper) {
            throw new IllegalArgumentException("A rune-json mapper keeps its own property order: " + this + " cannot be applied to it");
        }
        mapper.setConfig(mapper.getSerializationConfig().with(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, this == ALPHABETICAL));
        if (this == NATURAL) {
            mapper.registerModule(new RuneDeclarationOrderModule());
        }
        return mapper;
    }
}
