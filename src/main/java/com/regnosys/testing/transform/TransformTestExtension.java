package com.regnosys.testing.transform;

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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.google.common.io.Resources;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Module;
import com.regnosys.rosetta.common.serialisation.RosettaObjectMapper;
import com.regnosys.rosetta.common.serialisation.TransformSerialization;
import com.regnosys.rosetta.common.serialisation.TransformSerializationResolver;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TestPackModel;
import com.regnosys.rosetta.common.util.LineEndings;
import com.regnosys.rosetta.common.transform.TestPackUtils;
import com.regnosys.rosetta.common.util.UrlUtils;
import com.regnosys.testing.TestingExpectationUtil;
import com.regnosys.testing.pipeline.JsonOutputOrder;
import com.regnosys.testing.pipeline.PipelineFunctionResult;
import com.regnosys.testing.pipeline.PipelineFunctionRunner;
import com.regnosys.testing.pipeline.PipelineFunctionRunnerProvider;
import com.regnosys.testing.serialisation.DefaultModelSerialisation;
import com.rosetta.model.lib.RosettaModelObject;
import com.rosetta.model.lib.functions.RosettaFunction;
import com.rosetta.model.lib.transform.SerializationFormat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.provider.Arguments;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.SAXException;

import jakarta.inject.Inject;

import javax.xml.XMLConstants;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.regnosys.rosetta.common.transform.TestPackUtils.*;
import static com.regnosys.rosetta.common.transform.TestPackUtils.getPipelineModel;
import static com.regnosys.testing.TestingExpectationUtil.readStringFromResources;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class TransformTestExtension<T> implements BeforeAllCallback, AfterAllCallback {

    // use empty string as error value for function output as it gets serialised
    public static final String EMPTY_OUTPUT = "";
    private static final Logger LOGGER = LoggerFactory.getLogger(TransformTestExtension.class);
    // Reads the pipeline/test-pack config JSON itself (infrastructure metadata, not domain data), so this
    // always stays on the legacy mapper regardless of the model's configured default.
    private static final ObjectMapper JSON_OBJECT_MAPPER = RosettaObjectMapper.getNewRosettaObjectMapper();
    private final String modelId;
    private final Module runtimeModule;
    private final Path configPath;
    private final Class<T> funcType;
    @Inject
    PipelineFunctionRunnerProvider functionRunnerProvider;
    // The default JSON mapper/writer for a transform side with no explicit format: the model's configured
    // defaultSerialisationFormat (rune-json or legacy), read from its rune-config.yml/rosetta-config.yml.
    private final DefaultModelSerialisation defaultSerialisation = DefaultModelSerialisation.resolve(this.getClass().getClassLoader());
    private final ObjectMapper defaultJsonObjectMapper = defaultSerialisation.getObjectMapper();
    // Set with withJsonOutputOrder: reaches any JSON output, and beforeAll checks it applies
    private JsonOutputOrder jsonOutputOrder;
    // Set with the deprecated withSortJsonPropertiesAlphabetically: reaches only the default writer, as released
    private JsonOutputOrder defaultWriterJsonOutputOrder = JsonOutputOrder.ALPHABETICAL;
    private Validator outputXsdValidator;
    private boolean includeAllPipelinesForFunction;

    private List<PipelineModel> functionPipelineModels;
    private Multimap<String, TransformTestResult> actualExpectation;
    private final Map<String, PipelineFunctionRunner> pipelineIdFunctionRunnerMap = new HashMap<>();

    public TransformTestExtension(Module runtimeModule, Path configPath, Class<T> funcType) {
        this.runtimeModule = runtimeModule;
        this.configPath = configPath;
        this.funcType = funcType;
        this.modelId = null;
        this.includeAllPipelinesForFunction = false;
    }

    public TransformTestExtension(String modelId, Module runtimeModule, Path configPath, Class<T> funcType) {
        this.modelId = modelId;
        this.runtimeModule = runtimeModule;
        this.configPath = configPath;
        this.funcType = funcType;
        this.includeAllPipelinesForFunction = false;
    }

    /**
     * Sets the property order of the {@code JSON} output under test, whether a {@code JSON} projection or the model's
     * default writer writes it. Unless set, a {@code JSON} projection is {@link JsonOutputOrder#NATURAL}, and output the
     * default writer writes is {@link JsonOutputOrder#ALPHABETICAL}, or the order the deprecated
     * {@link #withSortJsonPropertiesAlphabetically(boolean)} gives. The tree's default order does not apply here: set
     * this where the tree writes the link under test in another order.
     * <p>
     * {@link #beforeAll} fails if the output is a projection in another format, or the model's default writer is
     * rune-json, which keeps its own order.
     */
    public TransformTestExtension<T> withJsonOutputOrder(JsonOutputOrder jsonOutputOrder) {
        this.jsonOutputOrder = Objects.requireNonNull(jsonOutputOrder, "jsonOutputOrder");
        return this;
    }

    /** @deprecated Use {@link #withJsonOutputOrder(JsonOutputOrder)}. */
    @Deprecated
    public TransformTestExtension<T> withSortJsonPropertiesAlphabetically(boolean sortJsonPropertiesAlphabetically) {
        jsonOutputOrder = null;
        defaultWriterJsonOutputOrder = sortJsonPropertiesAlphabetically ? JsonOutputOrder.ALPHABETICAL : JsonOutputOrder.NATURAL;
        return this;
    }

    public TransformTestExtension<T> withSchemaValidation(URL outputXsdSchema) {
        try {
            SchemaFactory schemaFactory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            // required to process xml elements with an maxOccurs greater than 5000 (rather than unbounded)
            schemaFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, false);
            Schema schema = schemaFactory.newSchema(outputXsdSchema);
            this.outputXsdValidator = schema.newValidator();
        } catch (SAXException e) {
            throw new RuntimeException(e);
        }
        return this;
    }

    public TransformTestExtension<T> withIncludeAllPipelinesForFunction(boolean includeAllPipelinesForFunction) {
        this.includeAllPipelinesForFunction = includeAllPipelinesForFunction;
        return this;
    }

    @BeforeAll
    public void beforeAll(ExtensionContext context) {
        Injector injector = Guice.createInjector(runtimeModule);
        injector.injectMembers(this);
        ClassLoader classLoader = this.getClass().getClassLoader();
        List<PipelineModel> allPipelineModels = getPipelineModels(configPath, classLoader, JSON_OBJECT_MAPPER);
        this.functionPipelineModels = includeAllPipelinesForFunction ?
                getPipelineModels(allPipelineModels, funcType.getName()) :
                Collections.singletonList(getPipelineModel(allPipelineModels, funcType.getName(), modelId));
        Map<String, JsonOutputOrder> pipelineIdJsonOutputOrders = resolveJsonOutputOrders(functionPipelineModels);
        functionPipelineModels.forEach(m -> {
            JsonOutputOrder pipelineJsonOutputOrder = pipelineIdJsonOutputOrders.get(m.getId());
            @SuppressWarnings("unchecked")
            Class<? extends RosettaModelObject> inputType = (Class<? extends RosettaModelObject>) toClass(classLoader, m.getTransform().getInputType());
            ObjectWriter defaultJsonObjectWriter = defaultSerialisation.createWriter(pipelineJsonOutputOrder);
            // NATURAL goes through the released create, so a provider that overrides or stubs only that one is still used
            PipelineFunctionRunner pipelineFunctionRunner = pipelineJsonOutputOrder == JsonOutputOrder.NATURAL
                    ? functionRunnerProvider.create(m.getTransform().getType(), inputType, funcType, m.getInputSerialisation(),
                            m.getOutputSerialisation(), defaultJsonObjectMapper, defaultJsonObjectWriter, outputXsdValidator)
                    : functionRunnerProvider.create(m.getTransform().getType(), inputType, funcType, m.getInputSerialisation(),
                            m.getOutputSerialisation(), defaultJsonObjectMapper, defaultJsonObjectWriter, pipelineJsonOutputOrder,
                            outputXsdValidator);
            pipelineIdFunctionRunnerMap.put(m.getId(), pipelineFunctionRunner);
        });
        this.actualExpectation = ArrayListMultimap.create();
    }

    /**
     * Resolves the {@code JSON} output order of each of the function's pipelines under test, by pipeline id, as
     * {@link #withJsonOutputOrder(JsonOutputOrder)} describes.
     *
     * @throws IllegalArgumentException if the order was set for output whose writer does not honour one
     */
    @SuppressWarnings("deprecation") // the pipeline serialisation is a deprecated fallback for pre-annotation models
    Map<String, JsonOutputOrder> resolveJsonOutputOrders(List<PipelineModel> functionPipelineModels) {
        Map<String, JsonOutputOrder> orders = new HashMap<>();
        for (PipelineModel m : functionPipelineModels) {
            Optional<SerializationFormat> outputFormat = TransformSerializationResolver.output(funcType, m.getOutputSerialisation())
                    .map(TransformSerialization::getFormat);
            if (jsonOutputOrder != null && !defaultSerialisation.honoursJsonOutputOrder(outputFormat)) {
                throw new IllegalArgumentException("JSON output order given for " + funcType.getName() + ", but its output is "
                        + outputFormat.map(format -> "a " + format + " projection").orElse("written by the model's rune-json default writer")
                        + ", which keeps its own order");
            }
            orders.put(m.getId(), jsonOutputOrder != null ? jsonOutputOrder
                    : outputFormat.isEmpty() ? defaultWriterJsonOutputOrder : JsonOutputOrder.NATURAL);
        }
        return orders;
    }

    private Class<?> toClass(ClassLoader classLoader, String type) {
        try {
            return classLoader.loadClass(type);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Failed to load class " + type, e);
        }
    }

    @AfterAll
    public void afterAll(ExtensionContext context) throws Exception {
        writeExpectations(actualExpectation);
    }

    public void runTransformAndAssert(String testPackId, TestPackModel.SampleModel sampleModel) {
        if (includeAllPipelinesForFunction) {
            throw new IllegalArgumentException("To test with option includeAllPipelinesForFunction, use method runTransformAndAssert(pipelineId, testPackId, sampleModel)");
        }
        PipelineFunctionRunner pipelineFunctionRunner = pipelineIdFunctionRunnerMap.values().iterator().next();
        runTransformAndAssert(testPackId, sampleModel, pipelineFunctionRunner);
    }

    public void runTransformAndAssert(String pipelineId, String testPackId, TestPackModel.SampleModel sampleModel) {
        PipelineFunctionRunner pipelineFunctionRunner = pipelineIdFunctionRunnerMap.get(pipelineId);
        runTransformAndAssert(testPackId, sampleModel, pipelineFunctionRunner);
    }

    private void runTransformAndAssert(String testPackId, TestPackModel.SampleModel sampleModel, PipelineFunctionRunner pipelineFunctionRunner) {
        URL inputPath = getInputFileUrl(sampleModel.getInputPath());
        assertNotNull(inputPath);

        PipelineFunctionResult result = pipelineFunctionRunner.run(UrlUtils.toPath(inputPath));

        String actualOutput = result.getSerialisedOutput();
        TestPackModel.SampleModel.Assertions actualAssertions = result.getAssertions();

        if (TestingExpectationUtil.WRITE_EXPECTATIONS) {
            actualExpectation.put(testPackId, new TransformTestResult(actualOutput, updateSampleModel(sampleModel, actualAssertions)));
        }

        String expectedOutput = readStringFromResources(Path.of(sampleModel.getOutputPath()));
        assertEquals(LineEndings.normalise(expectedOutput), LineEndings.normalise(actualOutput));

        TestPackModel.SampleModel.Assertions expectedAssertions = sampleModel.getAssertions();
        assertEquals(expectedAssertions, actualAssertions);
    }
    
    private URL getInputFileUrl(String inputFile) {
        try {
            return Resources.getResource(inputFile);
        } catch (IllegalArgumentException e) {
            LOGGER.error("Failed to load input file {}", inputFile);
            return null;
        }
    }

    public Stream<Arguments> getArguments() {
        ClassLoader classLoader = this.getClass().getClassLoader();
        List<TestPackModel> testPackModels = functionPipelineModels.stream()
                .map(p -> getTestPackModels(TestPackUtils.getTestPackModels(configPath, classLoader, JSON_OBJECT_MAPPER), p.getId()))
                .flatMap(Collection::stream).toList();
        return testPackModels.stream()
                .flatMap(testPackModel -> testPackModel.getSamples().stream()
                        .map(sampleModel ->
                                Arguments.of(String.format("%s | %s", testPackModel.getName(), sampleModel.getId()),
                                        testPackModel.getId(),
                                        sampleModel,
                                        testPackModel.getPipelineId())));
    }

    
    protected void writeExpectations(Multimap<String, TransformTestResult> actualExpectation) throws Exception {
        TransformExpectationUtil.writeExpectations(actualExpectation, configPath);
    }

    private TestPackModel.SampleModel updateSampleModel(TestPackModel.SampleModel sampleModel, TestPackModel.SampleModel.Assertions assertions) {
        return new TestPackModel.SampleModel(sampleModel.getId(), sampleModel.getName(), sampleModel.getInputPath(), sampleModel.getOutputPath(), assertions);
    }
}
