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

/**
 * The property order of a function's {@code JSON} output. Output the model's default writer writes is
 * {@link #ALPHABETICAL} unless set with {@link PipelineTreeConfig#withDefaultJsonOutputOrder(JsonOutputOrder)} or
 * {@code TransformTestExtension.withJsonOutputOrder(JsonOutputOrder)}; a {@code JSON} projection is {@link #NATURAL}
 * unless its link sets one with {@link PipelineTreeConfig#withJsonOutputOrder(JsonOutputOrder)} or
 * {@code TransformTestExtension.withJsonOutputOrder(Class, JsonOutputOrder)}.
 */
public enum JsonOutputOrder {
    /** Properties sorted alphabetically. */
    ALPHABETICAL,
    /**
     * Properties left unsorted, in the order Jackson discovers them on the model class. Generated model classes
     * declare no {@code @JsonPropertyOrder}, so that order comes from Java reflection, which the JDK does not
     * specify: it may differ between JDK versions or vendors. Prefer {@link #ALPHABETICAL} for expectation files
     * compared as text.
     */
    NATURAL;

    /**
     * Sets {@code mapper} to write properties in this order, and returns it. Call it before the mapper writes anything:
     * a mapper caches each type's property order the first time it writes that type, and keeps it.
     */
    public ObjectMapper applyTo(ObjectMapper mapper) {
        mapper.setConfig(mapper.getSerializationConfig().with(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, this == ALPHABETICAL));
        return mapper;
    }
}
