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

import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.functions.RosettaFunction;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A link in a pipeline tree, with its settings, added with {@link PipelineTreeConfig#add(PipelineLink)}:
 * <pre>{@code
 * .add(PipelineLink.of(SomeReportFunction.class, TransformType.PROJECTION, Project_SomeJsonReport.class)
 *         .withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
 *         .withTestPackIdFilter(testPackId -> testPackId.startsWith("some-")))
 * }</pre>
 * Each {@code with} method returns a new link, so a link can be shared and varied.
 */
public final class PipelineLink {

    private final Class<? extends RosettaFunction> upstreamFunction;
    private final TransformType transformType;
    private final Class<? extends RosettaFunction> function;
    private final Predicate<String> testPackIdFilter;
    private final JsonOutputOrder jsonOutputOrder;

    private PipelineLink(Class<? extends RosettaFunction> upstreamFunction, TransformType transformType, Class<? extends RosettaFunction> function,
                         Predicate<String> testPackIdFilter, JsonOutputOrder jsonOutputOrder) {
        this.upstreamFunction = upstreamFunction;
        this.transformType = Objects.requireNonNull(transformType, "transformType");
        this.function = Objects.requireNonNull(function, "function");
        this.testPackIdFilter = testPackIdFilter;
        this.jsonOutputOrder = jsonOutputOrder;
    }

    /** A starting function: a node with no upstream function, which reads its samples from its transform type's input folder. */
    public static PipelineLink starting(TransformType transformType, Class<? extends RosettaFunction> function) {
        return new PipelineLink(null, transformType, function, null, null);
    }

    /** A function that reads the output of {@code upstreamFunction}. */
    public static PipelineLink of(Class<? extends RosettaFunction> upstreamFunction, TransformType transformType, Class<? extends RosettaFunction> function) {
        return new PipelineLink(Objects.requireNonNull(upstreamFunction, "upstreamFunction"), transformType, function, null, null);
    }

    /**
     * Generates only the test packs whose id matches {@code testPackIdFilter}; every test pack unless set.
     * <p>
     * The filter cascades: a function's effective filter is the intersection of the filters on the path from its
     * starting function. It belongs to this link rather than the function, so the same function can be given a different
     * filter under a different upstream function. Adding the same link more than once unions the filters, and adding it
     * without a filter accepts all test packs, so merging trees never narrows a link that was unfiltered.
     */
    public PipelineLink withTestPackIdFilter(Predicate<String> testPackIdFilter) {
        return new PipelineLink(upstreamFunction, transformType, function, Objects.requireNonNull(testPackIdFilter, "testPackIdFilter"), jsonOutputOrder);
    }

    /**
     * Sets the property order of the link's {@code JSON} output, whatever its transform type; {@link JsonOutputOrder}
     * says which order applies unless set. Writing the test packs fails if the link's output is a projection in
     * another format, or is not a projection and the model's default writer is rune-json, which keeps its own order.
     * <p>
     * The order is not written to the pipeline files, so the link's {@code TransformTestExtension} needs the same
     * {@code withJsonOutputOrder} to compare against these expectations.
     */
    public PipelineLink withJsonOutputOrder(JsonOutputOrder jsonOutputOrder) {
        return new PipelineLink(upstreamFunction, transformType, function, testPackIdFilter, Objects.requireNonNull(jsonOutputOrder, "jsonOutputOrder"));
    }

    Class<? extends RosettaFunction> getUpstreamFunction() {
        return upstreamFunction;
    }

    TransformType getTransformType() {
        return transformType;
    }

    Class<? extends RosettaFunction> getFunction() {
        return function;
    }

    Optional<Predicate<String>> getTestPackIdFilter() {
        return Optional.ofNullable(testPackIdFilter);
    }

    Optional<JsonOutputOrder> getJsonOutputOrder() {
        return Optional.ofNullable(jsonOutputOrder);
    }
}
