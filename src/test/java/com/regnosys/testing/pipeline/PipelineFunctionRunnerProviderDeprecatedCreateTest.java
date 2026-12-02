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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The released {@code create} signatures still compile against the provider and pass on a {@link JsonOutputOrder}. */
@SuppressWarnings("deprecation")
class PipelineFunctionRunnerProviderDeprecatedCreateTest {

    private final List<JsonOutputOrder> orders = new ArrayList<>();
    private final PipelineFunctionRunnerProvider recordingProvider = (transformType, inputType, functionType, inputSerialisation,
                                                                      outputSerialisation, jsonObjectMapper, jsonObjectWriter,
                                                                      jsonOutputOrder, outputXsdValidator) -> {
        orders.add(jsonOutputOrder);
        return null;
    };

    @Test
    void signatureWithoutAnOrderUsesAlphabetical() {
        recordingProvider.create(null, null, Object.class, null, null, null, null, null);

        assertEquals(List.of(JsonOutputOrder.ALPHABETICAL), orders);
    }

    @Test
    void signatureWithASortFlagMapsItToAnOrder() {
        recordingProvider.create(null, null, Object.class, null, null, null, null, true, null);
        recordingProvider.create(null, null, Object.class, null, null, null, null, false, null);

        assertEquals(List.of(JsonOutputOrder.ALPHABETICAL, JsonOutputOrder.NATURAL), orders);
    }
}
