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
import com.fasterxml.jackson.databind.ObjectWriter;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.RosettaModelObject;

import javax.xml.validation.Validator;

/** A {@link PipelineFunctionRunnerProvider} from a lambda over the {@code create} that takes a {@link JsonOutputOrder}. */
final class OrderedPipelineFunctionRunnerProvider implements PipelineFunctionRunnerProvider {

    @FunctionalInterface
    interface OrderedCreate {
        PipelineFunctionRunner create(TransformType transformType, Class<? extends RosettaModelObject> inputType, Class<?> functionType,
                                      PipelineModel.Serialisation inputSerialisation, PipelineModel.Serialisation outputSerialisation,
                                      ObjectMapper defaultJsonObjectMapper, ObjectWriter defaultJsonObjectWriter,
                                      JsonOutputOrder jsonOutputOrder, Validator outputXsdValidator);
    }

    private final OrderedCreate orderedCreate;

    OrderedPipelineFunctionRunnerProvider(OrderedCreate orderedCreate) {
        this.orderedCreate = orderedCreate;
    }

    @Override
    public PipelineFunctionRunner create(TransformType transformType, Class<? extends RosettaModelObject> inputType, Class<?> functionType,
                                         PipelineModel.Serialisation inputSerialisation, PipelineModel.Serialisation outputSerialisation,
                                         ObjectMapper defaultJsonObjectMapper, ObjectWriter defaultJsonObjectWriter,
                                         Validator outputXsdValidator) {
        return create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                defaultJsonObjectMapper, defaultJsonObjectWriter, JsonOutputOrder.NATURAL, outputXsdValidator);
    }

    @Override
    public PipelineFunctionRunner create(TransformType transformType, Class<? extends RosettaModelObject> inputType, Class<?> functionType,
                                         PipelineModel.Serialisation inputSerialisation, PipelineModel.Serialisation outputSerialisation,
                                         ObjectMapper defaultJsonObjectMapper, ObjectWriter defaultJsonObjectWriter,
                                         JsonOutputOrder jsonOutputOrder, Validator outputXsdValidator) {
        return orderedCreate.create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                defaultJsonObjectMapper, defaultJsonObjectWriter, jsonOutputOrder, outputXsdValidator);
    }
}
