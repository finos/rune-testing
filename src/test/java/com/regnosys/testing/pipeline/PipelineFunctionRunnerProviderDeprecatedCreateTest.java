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

import com.rosetta.model.lib.functions.RosettaFunction;
import com.rosetta.model.lib.transform.Projection;
import com.rosetta.model.lib.transform.SerializationFormat;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The released {@code create} signatures still compile against the provider, and pass on a {@link JsonOutputOrder}. */
@SuppressWarnings("deprecation")
class PipelineFunctionRunnerProviderDeprecatedCreateTest {

    @Projection(format = SerializationFormat.JSON)
    private static class JsonProjectionFunction implements RosettaFunction {
    }

    @Projection(format = SerializationFormat.XML)
    private static class XmlProjectionFunction implements RosettaFunction {
    }

    private final PipelineFunctionRunner runner = inputPath -> null;
    private final List<JsonOutputOrder> orders = new ArrayList<>();
    private final PipelineFunctionRunnerProvider recordingProvider = new OrderedPipelineFunctionRunnerProvider(
            (transformType, inputType, functionType, inputSerialisation, outputSerialisation, jsonObjectMapper,
             jsonObjectWriter, jsonOutputOrder, outputXsdValidator) -> {
                orders.add(jsonOutputOrder);
                return runner;
            });
    // Implements only the signature without an order, as a provider written against a released version does
    private final PipelineFunctionRunnerProvider releasedProvider =
            (transformType, inputType, functionType, inputSerialisation, outputSerialisation, jsonObjectMapper,
             jsonObjectWriter, outputXsdValidator) -> runner;

    @Test
    void signatureWithoutAnOrderUsesNatural() {
        assertSame(runner, recordingProvider.create(null, null, Object.class, null, null, null, null, null));

        assertEquals(List.of(JsonOutputOrder.NATURAL), orders);
    }

    @Test
    void signatureWithASortFlagMapsItToAnOrder() {
        assertSame(runner, recordingProvider.create(null, null, Object.class, null, null, null, null, true, null));
        assertSame(runner, recordingProvider.create(null, null, Object.class, null, null, null, null, false, null));

        assertEquals(List.of(JsonOutputOrder.ALPHABETICAL, JsonOutputOrder.NATURAL), orders);
    }

    @Test
    void providerOfTheReleasedSignatureServesANaturalJsonProjection() {
        assertSame(runner, releasedProvider.create(null, null, JsonProjectionFunction.class, null, null, null, null, JsonOutputOrder.NATURAL, null));
    }

    @Test
    void providerOfTheReleasedSignatureServesDefaultWriterOutputInAnyOrder() {
        assertSame(runner, releasedProvider.create(null, null, Object.class, null, null, null, null, JsonOutputOrder.ALPHABETICAL, null));
    }

    @Test
    void providerOfTheReleasedSignatureServesAProjectionInAnotherFormatInAnyOrder() {
        assertSame(runner, releasedProvider.create(null, null, XmlProjectionFunction.class, null, null, null, null, JsonOutputOrder.ALPHABETICAL, null));
    }

    @Test
    void providerOfTheReleasedSignatureCannotSortAJsonProjection() {
        assertThrows(UnsupportedOperationException.class,
                () -> releasedProvider.create(null, null, JsonProjectionFunction.class, null, null, null, null, JsonOutputOrder.ALPHABETICAL, null));
    }
}
