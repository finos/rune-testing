package com.regnosys.testing.pipeline;

/*-
 * ===============
 * Rune Testing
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

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimap;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.regnosys.testing.validation.ValidationSummariser;
import com.rosetta.model.lib.functions.RosettaFunction;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class PipelineTreeConfig {

    // Links added without a filter store this, so a filter added for the same link elsewhere unions to all test packs
    private static final Predicate<String> ALL_TEST_PACKS = testPackId -> true;

    private final List<TransformFunction> starting = new ArrayList<>();
    private final String modelId;
    private final Multimap<Class<? extends RosettaFunction>, TransformFunction> conf = ArrayListMultimap.create();
    private final Map<Edge, Predicate<String>> edgeTestPackIdFilters = new HashMap<>();
    private final Map<Edge, JsonOutputOrder> edgeJsonOutputOrders = new HashMap<>();

    private ImmutableMap<Class<?>, String> xmlConfigMap;
    private ImmutableMap<Class<?>, String> xmlSchemaMap;
    private ImmutableMap<Class<?>, PipelineModel.Serialisation.Format> inputSerialisationFormatMap;
    private ImmutableMap<Class<?>, PipelineModel.Serialisation.Format> outputSerialisationFormatMap;
    private JsonOutputOrder defaultJsonOutputOrder = JsonOutputOrder.ALPHABETICAL;
    // Whether withDefaultJsonOutputOrder set it, so writing the test packs checks it applies; the deprecated
    // withSortJsonPropertiesAlphabetically never failed and still does not
    private boolean defaultJsonOutputOrderSet;
    private PipelineTestPackFilter pipelineTestPackFilter;
    private boolean strictUniqueIds;
    private Path writePath;
    private Predicate<String> testPackIdFilter = testPackId -> true;
    private ImmutableSet<Path> csvTestPackSourceFiles;
    private ValidationSummariser validationSummariser;

    /**
     * Use this constructor when the Transform functions used in the tree config are unique to a model.
     * When re-using functions that are shared between models, use the constructor with the modelId.
     */
    public PipelineTreeConfig() {
        this(null);
    }

    public PipelineTreeConfig(String modelId) {
        this.modelId = modelId;
    }

    public String getModelId() {
        return modelId;
    }

    public PipelineTreeConfig strictUniqueIds() {
        strictUniqueIds = true;
        return this;
    }

    public boolean isStrictUniqueIds() {
        return strictUniqueIds;
    }

    /**
     * Adds a starting function: a node with no upstream function, which reads its samples from its transform type's
     * input folder. It generates every test pack found there, subject only to the tree-wide filter.
     */
    public PipelineTreeConfig starting(TransformType transformType, Class<? extends RosettaFunction> function) {
        return addStarting(transformType, function, ALL_TEST_PACKS);
    }

    /**
     * Adds a starting function that only generates test packs whose id matches the given filter.
     *
     * @deprecated Use {@link #add(PipelineLink)} with {@link PipelineLink#withTestPackIdFilter(Predicate)}.
     */
    @Deprecated
    public PipelineTreeConfig starting(TransformType transformType, Class<? extends RosettaFunction> function, Predicate<String> testPackIdFilter) {
        return addStarting(transformType, function, testPackIdFilter);
    }

    private PipelineTreeConfig addStarting(TransformType transformType, Class<? extends RosettaFunction> function, Predicate<String> testPackIdFilter) {
        starting.add(new TransformFunction(function, transformType));
        addEdgeTestPackIdFilter(new Edge(null, function), testPackIdFilter);
        return this;
    }

    List<TransformFunction> getStarting() {
        return starting;
    }

    /**
     * Adds a function that reads the output of the upstream function, with no filter on that link: it generates every
     * test pack its upstream function generated.
     */
    public PipelineTreeConfig add(Class<? extends RosettaFunction> upstreamFunction, TransformType transformType, Class<? extends RosettaFunction> function) {
        return addLink(upstreamFunction, transformType, function, ALL_TEST_PACKS);
    }

    /**
     * Adds a downstream function that, when fed by the given upstream function, only generates test packs whose id matches
     * the given filter.
     *
     * @deprecated Use {@link #add(PipelineLink)} with {@link PipelineLink#withTestPackIdFilter(Predicate)}.
     */
    @Deprecated
    public PipelineTreeConfig add(Class<? extends RosettaFunction> upstreamFunction, TransformType transformType, Class<? extends RosettaFunction> function, Predicate<String> testPackIdFilter) {
        return addLink(upstreamFunction, transformType, function, testPackIdFilter);
    }

    private PipelineTreeConfig addLink(Class<? extends RosettaFunction> upstreamFunction, TransformType transformType, Class<? extends RosettaFunction> function, Predicate<String> testPackIdFilter) {
        conf.put(upstreamFunction, new TransformFunction(function, transformType));
        addEdgeTestPackIdFilter(new Edge(upstreamFunction, function), testPackIdFilter);
        return this;
    }

    /**
     * Adds a link with its settings: a starting function for {@link PipelineLink#starting}, else a function reading
     * its upstream function's output, as {@code starting} and {@code add} do.
     *
     * @throws IllegalArgumentException if the link was already added with a different {@link JsonOutputOrder}
     */
    public PipelineTreeConfig add(PipelineLink link) {
        Objects.requireNonNull(link, "link");
        Edge edge = new Edge(link.getUpstreamFunction(), link.getFunction());
        link.getJsonOutputOrder().ifPresent(jsonOutputOrder -> {
            JsonOutputOrder existing = edgeJsonOutputOrders.get(edge);
            if (existing != null && existing != jsonOutputOrder) {
                throw new IllegalArgumentException("Link " + edge + " given JSON output order " + existing + " and " + jsonOutputOrder);
            }
        });
        Predicate<String> testPackIdFilter = link.getTestPackIdFilter().orElse(ALL_TEST_PACKS);
        if (link.getUpstreamFunction() == null) {
            addStarting(link.getTransformType(), link.getFunction(), testPackIdFilter);
        } else {
            addLink(link.getUpstreamFunction(), link.getTransformType(), link.getFunction(), testPackIdFilter);
        }
        link.getJsonOutputOrder().ifPresent(jsonOutputOrder -> edgeJsonOutputOrders.put(edge, jsonOutputOrder));
        return this;
    }

    /** The {@code JSON} projection order of the link from {@code upstreamFunction} (null for a starting function) to {@code function}. */
    JsonOutputOrder getProjectionJsonOutputOrder(Class<?> upstreamFunction, Class<?> function) {
        return edgeJsonOutputOrders.getOrDefault(new Edge(upstreamFunction, function), JsonOutputOrder.NATURAL);
    }

    /** The order of the link's output when the model's default writer writes it: the link's own, else the tree's. */
    JsonOutputOrder getDefaultWriterJsonOutputOrder(Class<?> upstreamFunction, Class<?> function) {
        return edgeJsonOutputOrders.getOrDefault(new Edge(upstreamFunction, function), defaultJsonOutputOrder);
    }

    /** The links added with their own {@link JsonOutputOrder}. */
    Set<Edge> getJsonOutputOrderLinks() {
        return Collections.unmodifiableSet(edgeJsonOutputOrders.keySet());
    }

    /**
     * Records the test pack filter for a link. A link added more than once keeps the union (OR) of its filters, so
     * adding it again with a different filter widens it, and adding it with {@code ALL_TEST_PACKS} leaves it unfiltered.
     */
    private void addEdgeTestPackIdFilter(Edge edge, Predicate<String> testPackIdFilter) {
        edgeTestPackIdFilters.merge(edge, testPackIdFilter, Predicate::or);
    }

    /**
     * Returns the test pack filter for the link from the upstream function (null for a starting function) to the function.
     * Links without a filter accept all test packs.
     */
    Predicate<String> getEdgeTestPackIdFilter(Class<? extends RosettaFunction> upstreamFunction, Class<? extends RosettaFunction> function) {
        return edgeTestPackIdFilters.getOrDefault(new Edge(upstreamFunction, function), ALL_TEST_PACKS);
    }

    public PipelineTreeConfig withWritePath(Path writePath) {
        this.writePath = writePath;
        return this;
    }

    public Path getWritePath() {
        return writePath;
    }

    public PipelineTreeConfig withXmlConfigMap(ImmutableMap<Class<?>, String> xmlConfigMap) {
        this.xmlConfigMap = xmlConfigMap;
        return this;
    }

    public ImmutableMap<Class<?>, String> getXmlConfigMap() {
        return Optional.ofNullable(xmlConfigMap).orElse(ImmutableMap.of());
    }

    public PipelineTreeConfig withXmlSchemaMap(ImmutableMap<Class<?>, String> xmlSchemaMap) {
        this.xmlSchemaMap = xmlSchemaMap;
        return this;
    }

    public ImmutableMap<Class<?>, String> getXmlSchemaMap() {
        return xmlSchemaMap;
    }

    public PipelineTreeConfig withInputSerialisationFormatMap(ImmutableMap<Class<?>, PipelineModel.Serialisation.Format> inputSerialisationFormatMap) {
        this.inputSerialisationFormatMap = inputSerialisationFormatMap;
        return this;
    }

    public ImmutableMap<Class<?>, PipelineModel.Serialisation.Format> getInputSerialisationFormatMap() {
        return inputSerialisationFormatMap;
    }

    public PipelineTreeConfig withOutputSerialisationFormatMap(ImmutableMap<Class<?>, PipelineModel.Serialisation.Format> outputSerialisationFormatMap) {
        this.outputSerialisationFormatMap = outputSerialisationFormatMap;
        return this;
    }

    public ImmutableMap<Class<?>, PipelineModel.Serialisation.Format> getOutputSerialisationFormatMap() {
        return outputSerialisationFormatMap;
    }

    public PipelineTreeConfig withValidationSummariser(ValidationSummariser validationSummariser) {
        this.validationSummariser = validationSummariser;
        return this;
    }

    public ValidationSummariser getValidationSummariser() {
        return validationSummariser;
    }

    public PipelineTreeConfig withTestPackIdFilter(Predicate<String> testPackIdFilter) {
        this.testPackIdFilter = testPackIdFilter;
        return this;
    }

    public Predicate<String> getTestPackIdFilter() {
        return testPackIdFilter;
    }

    public PipelineTreeConfig withCsvTestPackSourceFiles(Collection<Path> csvTestPackSourceFiles) {
        this.csvTestPackSourceFiles = ImmutableSet.copyOf(csvTestPackSourceFiles);
        return this;
    }

    public ImmutableSet<Path> getCsvTestPackSourceFiles() {
        return Optional.ofNullable(csvTestPackSourceFiles).orElse(ImmutableSet.of());
    }

    public PipelineTreeConfig withTestPackFilter(PipelineTestPackFilter pipelineTestPackFilter) {
        this.pipelineTestPackFilter = pipelineTestPackFilter;
        return this;
    }

    PipelineTestPackFilter getTestPackFilter() {
        return pipelineTestPackFilter;
    }

    public List<Class<? extends RosettaFunction>> getDownstreamFunctions(Class<? extends RosettaFunction> function) {
        Collection<TransformFunction> transformFunctions = conf.get(function);
        return transformFunctions.stream().map(TransformFunction::getFunction).collect(Collectors.toList());
    }

    public TransformType getDownstreamTransformType(Class<? extends RosettaFunction> function) {
        Collection<TransformFunction> transformFunctions = conf.get(function);
        return transformFunctions.stream().map(TransformFunction::getTransformType).findFirst().orElse(null);
    }

    /**
     * Sets the property order of the {@code JSON} output the model's default writer writes, for functions with no
     * {@code @Projection} format, {@link JsonOutputOrder#ALPHABETICAL} unless set, except on links given their own with
     * {@link PipelineLink#withJsonOutputOrder(JsonOutputOrder)}. It does not reach a {@code JSON} projection. Writing the test
     * packs fails if the model's default writer is rune-json, which keeps its own order.
     */
    public PipelineTreeConfig withDefaultJsonOutputOrder(JsonOutputOrder defaultJsonOutputOrder) {
        this.defaultJsonOutputOrder = Objects.requireNonNull(defaultJsonOutputOrder, "defaultJsonOutputOrder");
        this.defaultJsonOutputOrderSet = true;
        return this;
    }

    boolean isDefaultJsonOutputOrderSet() {
        return defaultJsonOutputOrderSet;
    }

    public JsonOutputOrder getDefaultJsonOutputOrder() {
        return defaultJsonOutputOrder;
    }

    /** @deprecated Use {@link #withDefaultJsonOutputOrder(JsonOutputOrder)}. */
    @Deprecated
    public PipelineTreeConfig withSortJsonPropertiesAlphabetically(boolean sortJsonPropertiesAlphabetically) {
        this.defaultJsonOutputOrder = sortJsonPropertiesAlphabetically ? JsonOutputOrder.ALPHABETICAL : JsonOutputOrder.NATURAL;
        return this;
    }

    /** @deprecated Use {@link #getDefaultJsonOutputOrder()}. */
    @Deprecated
    public boolean isSortJsonPropertiesAlphabetically() {
        return defaultJsonOutputOrder == JsonOutputOrder.ALPHABETICAL;
    }

    /**
     * A link in the tree: the upstream function (null for a starting function) and the function that reads its output.
     * Test pack filters and JSON output orders are keyed by link, so two links are equal when both functions are.
     */
    record Edge(Class<?> upstreamFunction, Class<?> function) {

        @Override
        public String toString() {
            return (upstreamFunction == null ? "(start)" : upstreamFunction.getName()) + " -> " + function.getName();
        }
    }

    static class TransformFunction {

        private final Class<? extends RosettaFunction> function;
        private final TransformType transformType;

        private TransformFunction(Class<? extends RosettaFunction> function, TransformType transformType) {
            this.function = function;
            this.transformType = transformType;
        }

        public Class<? extends RosettaFunction> getFunction() {
            return function;
        }

        public TransformType getTransformType() {
            return transformType;
        }
    }
}
