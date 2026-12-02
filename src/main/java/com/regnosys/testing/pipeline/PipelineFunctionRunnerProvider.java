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
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.RosettaModelObject;

import javax.xml.validation.Validator;

@ImplementedBy(PipelineFunctionRunnerProviderImpl.class)
public interface PipelineFunctionRunnerProvider {

    /**
     * Creates the runner that runs {@code functionType} on a sample and serialises its output.
     *
     * @param defaultJsonObjectWriter the output writer when neither the function's {@code @Projection} nor
     *                                {@code outputSerialisation} names a format; the provider does not change it
     * @param jsonOutputOrder the property order of the {@code JSON} output writer the provider builds from the
     *                        function's {@code @Projection} or {@code outputSerialisation}; writers for other formats
     *                        keep their own order
     */
    PipelineFunctionRunner create(TransformType transformType,
                                  Class<? extends RosettaModelObject> inputType,
                                  Class<?> functionType,
                                  PipelineModel.Serialisation inputSerialisation,
                                  PipelineModel.Serialisation outputSerialisation,
                                  ObjectMapper defaultJsonObjectMapper,
                                  ObjectWriter defaultJsonObjectWriter,
                                  JsonOutputOrder jsonOutputOrder,
                                  Validator outputXsdValidator);

    /**
     * The signature released up to 11.147.0 and in 11.148.1. Its {@code JSON} projection output is now
     * {@link JsonOutputOrder#ALPHABETICAL}, the default everywhere else.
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
                                          Validator outputXsdValidator) {
        return create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                defaultJsonObjectMapper, defaultJsonObjectWriter, JsonOutputOrder.ALPHABETICAL, outputXsdValidator);
    }

    /**
     * The signature released in 11.147.1 and 11.148.0.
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
