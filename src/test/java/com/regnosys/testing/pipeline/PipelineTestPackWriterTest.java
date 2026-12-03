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

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.google.common.collect.ImmutableMap;
import com.regnosys.rosetta.common.transform.FunctionNameHelper;
import com.regnosys.rosetta.common.transform.PipelineModel;
import com.regnosys.rosetta.common.transform.TestPackModel;
import com.regnosys.rosetta.common.transform.TransformType;
import com.rosetta.model.lib.RosettaModelObject;
import com.regnosys.rosetta.common.validation.ValidationReport;
import com.regnosys.testing.validation.ValidationSummariser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import jakarta.inject.Inject;
import org.slf4j.LoggerFactory;
import javax.xml.validation.Validator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.function.Predicate;

import static com.regnosys.testing.pipeline.PipelineFilter.equalsTo;
import static com.regnosys.testing.pipeline.PipelineFilter.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PipelineTestPackWriterTest {


    @Inject
    private PipelineTestPackWriter pipelineTestPackWriter;

    @Inject
    PipelineTestHelper helper;

    @Inject
    PipelineTreeBuilder pipelineTreeBuilder;

    @Inject
    PipelineModelBuilder pipelineModelBuilder;

    @Inject
    FunctionNameHelper functionNameHelper;

    @Inject
    PipelineFunctionRunnerProvider functionRunnerProvider;

    // Declared out of alphabetical order, so only a sorting writer is sure to put apple first
    @JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
    private static class FieldsOutOfAlphabeticalOrder {
        private final String zebra = "z";
        private final String apple = "a";
    }

    @BeforeEach
    void setUp() {
        PipelineTestHelper.setupInjector(this);
    }

    @Test
    void createCsvSampleFiles(@TempDir Path tempDir) throws IOException {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.TRANSLATE.getResourcePath()).resolve("input"));

        Path testPackPath = Files.createDirectories(inputPath.resolve("csv-test-pack"));
        Path csvTestPackSourceFile = testPackPath.resolve("csv-samples.csv");
        Files.write(csvTestPackSourceFile, "name,age\nname1,age1\nname2,age2\nname3,age3".getBytes());

        PipelineTreeConfig chain = helper.createCsvConfig(Path.of("ingest/input/csv-test-pack/csv-samples.csv")).strictUniqueIds().withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "ingest/config/test-pack-translate-start-csv-test-pack.json");
        assertFileExists(tempDir, "ingest/input/csv-test-pack/csv-samples_1.csv");
        assertFileExists(tempDir, "ingest/input/csv-test-pack/csv-samples_2.csv");
        assertFileExists(tempDir, "ingest/input/csv-test-pack/csv-samples_3.csv");
        assertFileExists(tempDir, "ingest/input/csv-test-pack/csv-samples.csv");
        assertFileExists(tempDir, "ingest/output/start/csv-test-pack/csv-samples_1.json");
        assertFileExists(tempDir, "ingest/output/start/csv-test-pack/csv-samples_2.json");
        assertFileExists(tempDir, "ingest/output/start/csv-test-pack/csv-samples_3.json");
        assertFileDoesNotExist(tempDir, "ingest/output/start/csv-test-pack/csv-samples.json");

    }

    @Test
    void writeTestPacksLogsHowManyFunctionsReadEachStepsOutput(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input").resolve("test-pack-1"));
        Files.write(inputPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());

        Logger logger = (Logger) LoggerFactory.getLogger(PipelineTestPackWriter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            pipelineTestPackWriter.writeTestPacks(helper.createNestedTreeConfig().strictUniqueIds().withWritePath(tempDir));
        } finally {
            logger.detachAppender(appender);
        }
        List<String> messages = appender.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.toList());

        assertTrue(messages.stream().anyMatch(m -> m.startsWith("Generated 1 ENRICH test packs for " + PipelineTestHelper.StartClass + ",") && m.endsWith("; output read by 2 downstream functions")), messages::toString);
        assertTrue(messages.stream().anyMatch(m -> m.startsWith("Generated 1 REPORT test packs for " + PipelineTestHelper.MiddleAClass + ",") && m.endsWith("; output read by 2 downstream functions")), messages::toString);
        assertTrue(messages.stream().anyMatch(m -> m.startsWith("Generated 1 PROJECTION test packs for " + PipelineTestHelper.EndAClass + ",") && m.endsWith("; output read by 0 downstream functions")), messages::toString);
    }

    @Test
    void writeTestPacksForNestedTreeConfig(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input"));

        Path testPack1Path = Files.createDirectories(inputPath.resolve("test-pack-1"));
        Path testPack2Path = Files.createDirectories(inputPath.resolve("test-pack-2"));

        Files.write(testPack1Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPack1Path.resolve("sample-1-2.json"), "{\"name\": \"1-2\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-1.json"), "{\"name\": \"2-1\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-2.json"), "{\"name\": \"2-2\"}".getBytes());

        PipelineTreeConfig chain = helper.createNestedTreeConfig().strictUniqueIds().withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-a-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-b-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-b-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-a-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-test-pack-1.json");
        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-test-pack-2.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-a-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-b-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-b-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-a-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-a-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-b-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-b-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-a-test-pack-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack-1/sample-1-2.json");
    }

    @Test
    void writeTestPacksOnlyForEachNodesCascadedTestPackFilter(@TempDir Path tempDir) throws Exception {
        writeEnrichInputSamples(tempDir);
        // Stale output from an earlier run: middle-a's filter excludes test-pack-2, so end-a must not pick it up either
        Path staleOutputPath = Files.createDirectories(tempDir.resolve("regulatory-reporting/output/start/middle-a/test-pack-2"));
        Files.write(staleOutputPath.resolve("sample-2-1.json"), "{\"name\": \"2-1\"}".getBytes());

        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .add(PipelineLink.of(helper.startClass(), TransformType.REPORT, helper.middleAClass()).withTestPackIdFilter(equalsTo("test-pack-1")))
                .add(helper.startClass(), TransformType.REPORT, helper.middleBClass())
                .add(helper.middleAClass(), TransformType.PROJECTION, helper.endAClass())
                .strictUniqueIds()
                .withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "enrich/output/start/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-2/sample-2-1.json");

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-a-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack-1/sample-1-1.json");
        assertFileDoesNotExist(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-a-test-pack-2.json");

        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack-2/sample-2-1.json");

        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-a-test-pack-1.json");
        assertFileDoesNotExist(tempDir, "projection/config/test-pack-projection-start-middle-a-end-a-test-pack-2.json");
        assertFileDoesNotExist(tempDir, "projection/output/start/middle-a/end-a/test-pack-2/sample-2-1.json");
    }

    @Test
    void writeTestPacksRunsEachNodeAfterItsUpstreamEvenAgainstTransformTypeOrder(@TempDir Path tempDir) throws Exception {
        // REPORT feeding ENRICH: sorting nodes by transform type would run the ENRICH node before its input exists
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.REPORT.getResourcePath()).resolve("input").resolve("test-pack-1"));
        Files.write(inputPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());

        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.REPORT, helper.startClass())
                .add(helper.startClass(), TransformType.ENRICH, helper.middleClass())
                .strictUniqueIds()
                .withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "regulatory-reporting/output/start/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "enrich/output/start/middle/test-pack-1/sample-1-1.json");
    }

    @Test
    void writeTestPacksGivesEachLinkItsOwnJsonOutputOrder(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input").resolve("test-pack-1"));
        Files.write(inputPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());

        List<String> orderByFunction = Collections.synchronizedList(new ArrayList<>());
        PipelineFunctionRunnerProvider recordingProvider = new OrderedPipelineFunctionRunnerProvider((transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                                                            jsonObjectMapper, jsonObjectWriter, jsonOutputOrder, outputXsdValidator) -> {
            orderByFunction.add(functionType.getSimpleName() + "=" + jsonOutputOrder);
            return functionRunnerProvider.create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                    jsonObjectMapper, jsonObjectWriter, jsonOutputOrder, outputXsdValidator);
        });
        PipelineTestPackWriter writer = new PipelineTestPackWriter(pipelineTreeBuilder, recordingProvider, pipelineModelBuilder, functionNameHelper);

        // Middle runs under two upstreams; only its link from Start is alphabetical, and the tree default does not
        // reach projections. Mapping the output type to JSON makes every function a JSON projection.
        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .add(PipelineLink.of(helper.startClass(), TransformType.ENRICH, helper.middleClass()).withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL))
                .add(helper.startClass(), TransformType.ENRICH, helper.middleAClass())
                .add(helper.middleAClass(), TransformType.ENRICH, helper.middleClass())
                .withOutputSerialisationFormatMap(ImmutableMap.of(helper.someTypeClass(), PipelineModel.Serialisation.Format.JSON))
                .withDefaultJsonOutputOrder(JsonOutputOrder.ALPHABETICAL)
                .strictUniqueIds()
                .withWritePath(tempDir);
        writer.writeTestPacks(chain);

        assertEquals(List.of("Middle=ALPHABETICAL", "Middle=NATURAL", "MiddleA=NATURAL", "Start=NATURAL"),
                orderByFunction.stream().sorted().collect(Collectors.toList()));
    }

    @Test
    void writeTestPacksCallsTheReleasedCreateForANaturalLink(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input").resolve("test-pack-1"));
        Files.write(inputPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());

        List<String> createByFunction = Collections.synchronizedList(new ArrayList<>());
        PipelineFunctionRunnerProvider recordingProvider = new PipelineFunctionRunnerProvider() {
            @Override
            public PipelineFunctionRunner create(TransformType transformType, Class<? extends RosettaModelObject> inputType, Class<?> functionType,
                                                 PipelineModel.Serialisation inputSerialisation, PipelineModel.Serialisation outputSerialisation,
                                                 ObjectMapper jsonObjectMapper, ObjectWriter jsonObjectWriter, Validator outputXsdValidator) {
                createByFunction.add(functionType.getSimpleName() + "=released");
                return functionRunnerProvider.create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                        jsonObjectMapper, jsonObjectWriter, outputXsdValidator);
            }

            @Override
            public PipelineFunctionRunner create(TransformType transformType, Class<? extends RosettaModelObject> inputType, Class<?> functionType,
                                                 PipelineModel.Serialisation inputSerialisation, PipelineModel.Serialisation outputSerialisation,
                                                 ObjectMapper jsonObjectMapper, ObjectWriter jsonObjectWriter, JsonOutputOrder jsonOutputOrder,
                                                 Validator outputXsdValidator) {
                createByFunction.add(functionType.getSimpleName() + "=" + jsonOutputOrder);
                return functionRunnerProvider.create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                        jsonObjectMapper, jsonObjectWriter, jsonOutputOrder, outputXsdValidator);
            }
        };
        PipelineTestPackWriter writer = new PipelineTestPackWriter(pipelineTreeBuilder, recordingProvider, pipelineModelBuilder, functionNameHelper);

        writer.writeTestPacks(new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .add(PipelineLink.of(helper.startClass(), TransformType.ENRICH, helper.middleClass()).withJsonOutputOrder(JsonOutputOrder.ALPHABETICAL))
                .withOutputSerialisationFormatMap(ImmutableMap.of(helper.someTypeClass(), PipelineModel.Serialisation.Format.JSON))
                .strictUniqueIds()
                .withWritePath(tempDir));

        assertEquals(List.of("Middle=ALPHABETICAL", "Start=released"), createByFunction.stream().sorted().collect(Collectors.toList()));
    }

    @Test
    void writeTestPacksFailsWhenAJsonOutputOrderNamesALinkNotInTheTree(@TempDir Path tempDir) {
        // Middle is never added, so its link to End never becomes a node
        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .add(PipelineLink.of(helper.middleClass(), TransformType.ENRICH, helper.endClass()).withJsonOutputOrder(JsonOutputOrder.NATURAL))
                .strictUniqueIds()
                .withWritePath(tempDir);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> pipelineTestPackWriter.writeTestPacks(chain));
        assertTrue(e.getMessage().contains("not in the pipeline tree"), e.getMessage());
        assertTrue(e.getMessage().contains(helper.endClass().getName()), e.getMessage());
    }

    @Test
    void writeTestPacksFailsWhenAJsonOutputOrderNamesALinkWithAnotherProjectionFormat(@TempDir Path tempDir) {
        // Mapping the output type to XML makes every function an XML projection
        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .add(PipelineLink.of(helper.startClass(), TransformType.ENRICH, helper.middleClass()).withJsonOutputOrder(JsonOutputOrder.NATURAL))
                .withOutputSerialisationFormatMap(ImmutableMap.of(helper.someTypeClass(), PipelineModel.Serialisation.Format.XML))
                .strictUniqueIds()
                .withWritePath(tempDir);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> pipelineTestPackWriter.writeTestPacks(chain));
        assertTrue(e.getMessage().contains("neither a JSON projection"), e.getMessage());
    }

    @Test
    void writeTestPacksGivesEachLinkOnTheDefaultWriterItsOwnJsonOutputOrder(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input").resolve("test-pack-1"));
        Files.write(inputPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());

        List<String> sortingByFunction = Collections.synchronizedList(new ArrayList<>());
        PipelineFunctionRunnerProvider recordingProvider = new OrderedPipelineFunctionRunnerProvider((transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                                                            jsonObjectMapper, jsonObjectWriter, jsonOutputOrder, outputXsdValidator) -> {
            sortingByFunction.add(functionType.getSimpleName() + "=" + jsonObjectWriter.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
            return functionRunnerProvider.create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                    jsonObjectMapper, jsonObjectWriter, jsonOutputOrder, outputXsdValidator);
        });
        PipelineTestPackWriter writer = new PipelineTestPackWriter(pipelineTreeBuilder, recordingProvider, pipelineModelBuilder, functionNameHelper);

        // No function has a projection format, so each is written by the default writer; Middle runs under two
        // upstreams and only its link from Start is natural
        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .add(PipelineLink.of(helper.startClass(), TransformType.ENRICH, helper.middleClass()).withJsonOutputOrder(JsonOutputOrder.NATURAL))
                .add(helper.startClass(), TransformType.ENRICH, helper.middleAClass())
                .add(helper.middleAClass(), TransformType.ENRICH, helper.middleClass())
                .strictUniqueIds()
                .withWritePath(tempDir);
        writer.writeTestPacks(chain);

        assertEquals(List.of("Middle=false", "Middle=true", "MiddleA=true", "Start=true"),
                sortingByFunction.stream().sorted().collect(Collectors.toList()));
    }

    @Test
    void writeTestPacksAddsValidationReportsOnTheCallingThreadInInputOrder(@TempDir Path tempDir) throws Exception {
        List<String> sequential = validationReportOrder(tempDir.resolve("sequential"), 1);
        List<String> concurrent = validationReportOrder(tempDir.resolve("concurrent"), 4);

        assertEquals(20, sequential.size());
        assertEquals(sequential, concurrent);
    }

    /**
     * Generates 20 samples on the given number of workers and returns the sample ids in the order their validation
     * reports were added, failing if any was added from a worker thread.
     */
    private List<String> validationReportOrder(Path writePath, int parallelism) throws IOException {
        Path inputPath = Files.createDirectories(writePath.resolve(TransformType.ENRICH.getResourcePath()).resolve("input").resolve("test-pack-1"));
        for (int i = 1; i <= 20; i++) {
            Files.write(inputPath.resolve("sample-" + i + ".json"), ("{\"name\": \"" + i + "\"}").getBytes());
        }
        Thread callingThread = Thread.currentThread();
        List<String> sampleIds = new ArrayList<>();
        ValidationSummariser summariser = new ValidationSummariser() {
            @Override
            public void addValidationReport(PipelineModel pipeline, String testPackName, TestPackModel.SampleModel sampleModel, ValidationReport report) {
                assertEquals(callingThread, Thread.currentThread());
                sampleIds.add(sampleModel.getId());
            }

            @Override
            public void summerize() {
            }
        };
        PipelineTreeConfig chain = new PipelineTreeConfig("testPrefix")
                .starting(TransformType.ENRICH, helper.startClass())
                .strictUniqueIds()
                .withValidationSummariser(summariser)
                .withWritePath(writePath);

        String previous = System.getProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY);
        System.setProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY, String.valueOf(parallelism));
        try {
            pipelineTestPackWriter.writeTestPacks(chain);
        } finally {
            if (previous == null) {
                System.clearProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY);
            } else {
                System.setProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY, previous);
            }
        }
        return sampleIds;
    }

    @Test
    void parallelismIsAvailableProcessorsUnlessConfigured() {
        String previous = System.getProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY);
        try {
            System.clearProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY);
            assertEquals(Runtime.getRuntime().availableProcessors(), PipelineTestPackWriter.parallelism());

            System.setProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY, "3");
            assertEquals(3, PipelineTestPackWriter.parallelism());
        } finally {
            if (previous == null) {
                System.clearProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY);
            } else {
                System.setProperty(PipelineTestPackWriter.PARALLELISM_PROPERTY, previous);
            }
        }
    }

    private static void writeEnrichInputSamples(Path tempDir) throws IOException {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input"));
        Path testPack1Path = Files.createDirectories(inputPath.resolve("test-pack-1"));
        Path testPack2Path = Files.createDirectories(inputPath.resolve("test-pack-2"));
        Files.write(testPack1Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-1.json"), "{\"name\": \"2-1\"}".getBytes());
    }

    @Test
    void writeTestPacksForTreeConfig(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input"));

        Path testPack1Path = Files.createDirectories(inputPath.resolve("test-pack-1"));
        Path testPack2Path = Files.createDirectories(inputPath.resolve("test-pack-2"));

        Files.write(testPack1Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPack1Path.resolve("sample-1-2.json"), "{\"name\": \"1-2\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-1.json"), "{\"name\": \"2-1\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-2.json"), "{\"name\": \"2-2\"}".getBytes());

        PipelineTreeConfig chain = helper.createTreeConfig().strictUniqueIds().withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);


        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-test-pack-1.json");
        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-end-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-end-test-pack-2.json");

        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack-1/sample-1-2.json");

        assertFileExists(tempDir, "projection/output/start/middle/end/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle/end/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle/end/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle/end/test-pack-1/sample-1-2.json");

    }

    @Test
    void writeTestPacksForTreeConfigWithMultipleStartNodes(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.REPORT.getResourcePath()).resolve("input"));

        Path testPack1Path = Files.createDirectories(inputPath.resolve("test-pack-1"));
        Path testPack2Path = Files.createDirectories(inputPath.resolve("test-pack-2"));

        Files.write(testPack1Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPack1Path.resolve("sample-1-2.json"), "{\"name\": \"1-2\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-1.json"), "{\"name\": \"2-1\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-2.json"), "{\"name\": \"2-2\"}".getBytes());

        PipelineTreeConfig chain = helper.createNestedTreeConfigMultipleStartingNodes().strictUniqueIds().withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-b-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-b-test-pack-2.json");

        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-a-end-a-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-b-end-b-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-a-end-b-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-b-end-a-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-b-end-a-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-a-end-b-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-b-end-b-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-a-end-a-test-pack-2.json");

        assertFileExists(tempDir, "regulatory-reporting/output/middle-a/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-a/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-a/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-a/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-a/test-pack-2/sample-2-2.json");

        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/test-pack-1/sample-1-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/test-pack-2/sample-2-2.json");


        assertFileExists(tempDir, "projection/output/middle-a/end-a/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/middle-a/end-a/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/middle-a/end-a/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/middle-a/end-a/test-pack-1/sample-1-2.json");

        assertFileExists(tempDir, "projection/output/middle-a/end-b/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/middle-a/end-b/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/middle-a/end-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/middle-a/end-b/test-pack-1/sample-1-2.json");

        assertFileExists(tempDir, "projection/output/middle-b/end-a/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-a/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-a/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-a/test-pack-1/sample-1-2.json");

        assertFileExists(tempDir, "projection/output/middle-b/end-b/test-pack-2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-b/test-pack-2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-b/test-pack-1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-b/test-pack-1/sample-1-2.json");
    }

    @Test
    void writeTestPacksForTreeConfigWithFilter(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.REPORT.getResourcePath()).resolve("input"));

        Path testPack1Path = Files.createDirectories(inputPath.resolve("test-pack-1"));
        Path testPack2Path = Files.createDirectories(inputPath.resolve("test-pack-2"));
        Path testPackAPath = Files.createDirectories(inputPath.resolve("test-pack-a"));
        Path testPackBPath = Files.createDirectories(inputPath.resolve("test-pack-b"));
        Path testPackCPath = Files.createDirectories(inputPath.resolve("test-pack-only-c"));

        Files.write(testPack1Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPackAPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPackBPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPackCPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());

        PipelineTreeConfig chain = new PipelineTreeConfig()
                .withTestPackIdFilter(startsWith("test-pack-a", "test-pack-1", "test-pack-2").
                        and(Predicate.not(startsWith("test-pack-b", "test-pack-only-c"))))
                .starting(TransformType.REPORT, helper.middleAClass())
                .add(helper.middleAClass(), TransformType.PROJECTION, helper.endAClass())
                .strictUniqueIds()
                .withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-a.json");

        assertFileDoesNotExist(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-b.json");
        assertFileDoesNotExist(tempDir, "regulatory-reporting/config/test-pack-report-middle-a-test-pack-only-c.json");
    }


    @Test
    void writeSegregatedTestPacksWithFilter(@TempDir Path tempDir) throws Exception {
        // Trade Report Pipeline, startClass == TradeInstruction, middleClass == TradeReport, endClass == TradeProject
        PipelineTreeConfig tradeReportConf = new PipelineTreeConfig()
                .withTestPackIdFilter(startsWith("trade"))
                .starting(TransformType.ENRICH, helper.startClass())
                .add(helper.startClass(), TransformType.REPORT, helper.middleClass())
                .add(helper.middleClass(), TransformType.PROJECTION, helper.endClass())
                .strictUniqueIds().withWritePath(tempDir);

        Path enrichInputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input"));

        Path tradeTestPack1Path = Files.createDirectories(enrichInputPath.resolve("trade").resolve("t-pack-1"));
        Files.write(tradeTestPack1Path.resolve("t-1-1.json"), "{\"name\": \"1-1t\"}".getBytes());
        Files.write(tradeTestPack1Path.resolve("t-1-2.json"), "{\"name\": \"1-2t\"}".getBytes());
        
        // Valuation Report Pipeline, middleBClass == ValuationReport. endBClass == ValuationProject
        PipelineTreeConfig valuationReportConf = new PipelineTreeConfig()
                .withTestPackIdFilter(startsWith("valuation"))
                .starting(TransformType.REPORT, helper.middleBClass())
                .add(helper.middleBClass(), TransformType.PROJECTION, helper.endBClass())
                .strictUniqueIds().withWritePath(tempDir);

        Path reportInputPath = Files.createDirectories(tempDir.resolve(TransformType.REPORT.getResourcePath()).resolve("input"));
        Path valuationTestPack1Path = Files.createDirectories(reportInputPath.resolve("valuation").resolve("v-pack-1"));

        Files.write(valuationTestPack1Path.resolve("v-1-1.json"), "{\"name\": \"1-1v\"}".getBytes());
        Files.write(valuationTestPack1Path.resolve("v-1-2.json"), "{\"name\": \"1-2v\"}".getBytes());
        
        pipelineTestPackWriter.writeTestPacks(tradeReportConf);
        pipelineTestPackWriter.writeTestPacks(valuationReportConf);
        
        assertFileExists(tempDir, "enrich/input/trade/t-pack-1/t-1-1.json");
        assertFileExists(tempDir, "enrich/input/trade/t-pack-1/t-1-2.json");

        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-trade-t-pack-1.json");
        assertFileExists(tempDir, "enrich/output/start/trade/t-pack-1/t-1-1.json");
        assertFileExists(tempDir, "enrich/output/start/trade/t-pack-1/t-1-2.json");

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-trade-t-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/trade/t-pack-1/t-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle/trade/t-pack-1/t-1-2.json");

        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-end-trade-t-pack-1.json");
        assertFileExists(tempDir, "projection/output/start/middle/end/trade/t-pack-1/t-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle/end/trade/t-pack-1/t-1-2.json");

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-middle-b-valuation-v-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/valuation/v-pack-1/v-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/middle-b/valuation/v-pack-1/v-1-2.json");
        
        assertFileExists(tempDir, "projection/config/test-pack-projection-middle-b-end-b-valuation-v-pack-1.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-b/valuation/v-pack-1/v-1-1.json");
        assertFileExists(tempDir, "projection/output/middle-b/end-b/valuation/v-pack-1/v-1-2.json");
    }
    
    @Test
    void writeTestPacksForNestedTreeConfigNestedFolders(@TempDir Path tempDir) throws Exception {
        Path inputPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input"));

        Path testPack1Path = Files.createDirectories(inputPath.resolve("test-pack").resolve("1"));
        Path testPack2Path = Files.createDirectories(inputPath.resolve("test-pack").resolve("2"));

        Files.write(testPack1Path.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
        Files.write(testPack1Path.resolve("sample-1-2.json"), "{\"name\": \"1-2\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-1.json"), "{\"name\": \"2-1\"}".getBytes());
        Files.write(testPack2Path.resolve("sample-2-2.json"), "{\"name\": \"2-2\"}".getBytes());

        PipelineTreeConfig chain = helper.createNestedTreeConfig().strictUniqueIds().withWritePath(tempDir);
        pipelineTestPackWriter.writeTestPacks(chain);

        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-a-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-b-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-b-test-pack-2.json");
        assertFileExists(tempDir, "regulatory-reporting/config/test-pack-report-start-middle-a-test-pack-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-b/test-pack/1/sample-1-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "regulatory-reporting/output/start/middle-a/test-pack/1/sample-1-2.json");
        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-test-pack-1.json");
        assertFileExists(tempDir, "enrich/config/test-pack-enrich-start-test-pack-2.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "enrich/output/start/test-pack/1/sample-1-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-a-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-b-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-b-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-a-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-a-test-pack-2.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-b-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-b-end-b-test-pack-1.json");
        assertFileExists(tempDir, "projection/config/test-pack-projection-start-middle-a-end-a-test-pack-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-a/test-pack/1/sample-1-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-b/end-b/test-pack/1/sample-1-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-a/test-pack/1/sample-1-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack/2/sample-2-2.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack/2/sample-2-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack/1/sample-1-1.json");
        assertFileExists(tempDir, "projection/output/start/middle-a/end-b/test-pack/1/sample-1-2.json");
    }

    @Test
    void eachRunAppliesItsOwnSortSettingToTheDefaultWriter(@TempDir Path tempDir) throws Exception {
        Path testPackPath = Files.createDirectories(tempDir.resolve(TransformType.ENRICH.getResourcePath()).resolve("input").resolve("test-pack"));
        Files.write(testPackPath.resolve("sample.json"), "{\"name\": \"1\"}".getBytes());

        List<ObjectWriter> defaultWritersByRun = new ArrayList<>();
        PipelineFunctionRunnerProvider recordingProvider = (transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                                                             defaultJsonObjectMapper, defaultJsonObjectWriter, outputXsdValidator) -> {
            defaultWritersByRun.add(defaultJsonObjectWriter);
            return functionRunnerProvider.create(transformType, inputType, functionType, inputSerialisation, outputSerialisation,
                    defaultJsonObjectMapper, defaultJsonObjectWriter, outputXsdValidator);
        };
        PipelineTestPackWriter writer = new PipelineTestPackWriter(pipelineTreeBuilder, recordingProvider, pipelineModelBuilder, functionNameHelper);

        writer.writeTestPacks(new PipelineTreeConfig().starting(TransformType.ENRICH, helper.startClass())
                .strictUniqueIds().withWritePath(tempDir).withSortJsonPropertiesAlphabetically(true));
        writer.writeTestPacks(new PipelineTreeConfig().starting(TransformType.ENRICH, helper.startClass())
                .strictUniqueIds().withWritePath(tempDir).withSortJsonPropertiesAlphabetically(false));

        assertEquals(2, defaultWritersByRun.size());
        // A mapper shared between runs keeps the serializer the sorted run built, so write with the sorted run's writer first
        defaultWritersByRun.get(0).writeValueAsString(new FieldsOutOfAlphabeticalOrder());
        String unsorted = defaultWritersByRun.get(1).writeValueAsString(new FieldsOutOfAlphabeticalOrder());

        assertTrue(unsorted.indexOf("zebra") < unsorted.indexOf("apple"), unsorted);
    }

    private static void assertFileExists(Path tempDir, String fileName) {
        assertTrue(Files.exists(tempDir.resolve(fileName)), String.format("File not found %s", fileName));
    }

    private static void assertFileDoesNotExist(Path tempDir, String fileName) {
        assertFalse(Files.exists(tempDir.resolve(fileName)), String.format("File found %s", fileName));
    }

    private void setupTestFiles(Path tempDir, TransformType transformType, String... testPacks) throws IOException, IOException {
        Path inputPath = Files.createDirectories(tempDir.resolve(transformType.getResourcePath()).resolve("input"));
        for (String testPack : testPacks) {
            Path testPackPath = Files.createDirectories(inputPath.resolve(testPack));
            Files.write(testPackPath.resolve("sample-1-1.json"), "{\"name\": \"1-1\"}".getBytes());
            Files.write(testPackPath.resolve("sample-1-2.json"), "{\"name\": \"1-2\"}".getBytes());
        }
    }

}
