package com.regnosys.testing.pipeline;

/*-
 * ===============
 * Rosetta Testing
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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.google.inject.ImplementedBy;
import com.regnosys.rosetta.common.serialisation.TransformSerializationResolver;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.RosettaModelObject;
import com.rosetta.model.lib.transform.SerializationFormat;

import javax.xml.validation.Validator;
import java.util.Objects;

@ImplementedBy(PipelineFunctionRunnerProviderImpl.class)
public interface PipelineFunctionRunnerProvider {

    /**
     * Creates the runner that runs {@code functionType} on a sample and serialises its output, with {@code JSON}
     * projection output in {@link JsonOutputOrder#NATURAL} order. Callers use
     * {@link #create(TransformType, Class, Class, PipelineModel.Serialisation, PipelineModel.Serialisation, ObjectMapper,
     * ObjectWriter, JsonOutputOrder, Validator)}, which an implementation of this signature alone serves for every
     * order but an {@link JsonOutputOrder#ALPHABETICAL} {@code JSON} projection.
     *
     * @param defaultJsonObjectWriter the output writer when neither the function's {@code @Projection} nor
     *                                {@code outputSerialisation} names a format; the provider does not change it
     */
    PipelineFunctionRunner create(TransformType transformType,
                                  Class<? extends RosettaModelObject> inputType,
                                  Class<?> functionType,
                                  PipelineModel.Serialisation inputSerialisation,
                                  PipelineModel.Serialisation outputSerialisation,
                                  ObjectMapper defaultJsonObjectMapper,
                                  ObjectWriter defaultJsonObjectWriter,
                                  Validator outputXsdValidator);

    /**
     * Creates the runner that runs {@code functionType} on a sample and serialises its output.
     *
     * @param defaultJsonObjectWriter the output writer when neither the function's {@code @Projection} nor
     *                                {@code outputSerialisation} names a format; the provider does not change it
     * @param jsonOutputOrder the property order of the {@code JSON} output writer the provider builds from the
     *                        function's {@code @Projection} or {@code outputSerialisation}; writers for other formats
     *                        keep their own order
     * <p>
     * A provider that implements only the signature without an order builds its own {@code JSON} projection writer,
     * so for {@link JsonOutputOrder#NATURAL} its output is in that writer's order, which need not be declaration order.
     *
     * @throws UnsupportedOperationException if this provider implements only the signature without an order and the
     *                                       output is a {@code JSON} projection asked for in another order than
     *                                       {@link JsonOutputOrder#NATURAL}
     */
    @SuppressWarnings("deprecation") // the pipeline serialisation is a deprecated fallback for pre-annotation models
    default PipelineFunctionRunner create(TransformType transformType,
                                          Class<? extends RosettaModelObject> inputType,
                                          Class<?> functionType,
                                          PipelineModel.Serialisation inputSerialisation,
                                          PipelineModel.Serialisation outputSerialisation,
                                          ObjectMapper defaultJsonObjectMapper,
                                          ObjectWriter defaultJsonObjectWriter,
                                          JsonOutputOrder jsonOutputOrder,
                                          Validator outputXsdValidator) {
        Objects.requireNonNull(jsonOutputOrder, "jsonOutputOrder");
        boolean jsonProjection = TransformSerializationResolver.output(functionType, outputSerialisation)
                .map(serialization -> serialization.getFormat() == SerializationFormat.JSON)
                .orElse(false);
        if (jsonProjection && jsonOutputOrder != JsonOutputOrder.NATURAL) {
            throw new UnsupportedOperationException(getClass().getName() + " implements only create without a JsonOutputOrder,"
                    + " so it cannot write " + functionType.getName() + "'s JSON projection output in " + jsonOutputOrder + " order");
        }
        return create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                defaultJsonObjectMapper, defaultJsonObjectWriter, outputXsdValidator);
    }

    /**
     * The signature with a sort flag in place of a {@link JsonOutputOrder}.
     *
     * @deprecated Use {@link #create(TransformType, Class, Class, PipelineModel.Serialisation, PipelineModel.Serialisation,
     * ObjectMapper, ObjectWriter, JsonOutputOrder, Validator)}.
     */
    @Deprecated
    default PipelineFunctionRunner create(TransformType transformType,
                                          Class<? extends RosettaModelObject> inputType,
                                          Class<?> functionType,
                                          PipelineModel.Serialisation inputSerialisation,
                                          PipelineModel.Serialisation outputSerialisation,
                                          ObjectMapper defaultJsonObjectMapper,
                                          ObjectWriter defaultJsonObjectWriter,
                                          boolean sortJsonPropertiesAlphabetically,
                                          Validator outputXsdValidator) {
        return create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                defaultJsonObjectMapper, defaultJsonObjectWriter,
                sortJsonPropertiesAlphabetically ? JsonOutputOrder.ALPHABETICAL : JsonOutputOrder.NATURAL, outputXsdValidator);
    }
}
