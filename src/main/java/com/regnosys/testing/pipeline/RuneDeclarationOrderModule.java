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

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import com.rosetta.model.lib.RosettaModelObject;
import com.rosetta.model.lib.process.AttributeMeta;
import com.rosetta.model.lib.path.RosettaPath;
import com.rosetta.model.lib.process.Processor;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Writes the properties of a Rune type in the order the type declares its attributes, inherited attributes first,
 * as its generated {@code process} method visits them, then any it does not declare alphabetically. Without it,
 * Jackson orders a property whose generated field name differs from it ({@code iDN} for {@code IDN}) by Java
 * reflection on the getters, which changes between runs.
 * <p>
 * It leaves classes that are not Rune types, and mappers that sort properties alphabetically, as they are.
 */
final class RuneDeclarationOrderModule extends SimpleModule {

    RuneDeclarationOrderModule() {
        super(RuneDeclarationOrderModule.class.getSimpleName());
        setSerializerModifier(new BeanSerializerModifier() {
            @Override
            public List<BeanPropertyWriter> orderProperties(SerializationConfig config, BeanDescription beanDesc, List<BeanPropertyWriter> beanProperties) {
                if (config.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)) {
                    return beanProperties;
                }
                List<String> declared = declaredAttributeNames(beanDesc.getBeanClass());
                if (declared.isEmpty()) {
                    return beanProperties;
                }
                List<BeanPropertyWriter> ordered = new ArrayList<>(beanProperties);
                ordered.sort(Comparator.comparingInt((BeanPropertyWriter property) -> rank(declared, property.getName()))
                        .thenComparing(BeanPropertyWriter::getName));
                return ordered;
            }
        });
    }

    private static int rank(List<String> declared, String propertyName) {
        int index = declared.indexOf(propertyName);
        return index < 0 ? Integer.MAX_VALUE : index;
    }

    /** The attribute names of the Rune type {@code beanClass} is or implements, in declaration order; empty for other classes. */
    static List<String> declaredAttributeNames(Class<?> beanClass) {
        if (!RosettaModelObject.class.isAssignableFrom(beanClass)) {
            return List.of();
        }
        Method builder = findBuilderFactory(beanClass);
        if (builder == null) {
            return List.of();
        }
        RosettaModelObject emptyInstance;
        try {
            emptyInstance = (RosettaModelObject) builder.invoke(null);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Could not create an empty " + builder.getDeclaringClass().getName() + " to read its attribute order", e);
        }
        AttributeNameRecorder recorder = new AttributeNameRecorder();
        emptyInstance.process(RosettaPath.valueOf("root"), recorder);
        return recorder.names;
    }

    /** The static {@code builder()} of the generated Rune type interface: {@code beanClass} itself, or the interface enclosing its implementation. */
    private static Method findBuilderFactory(Class<?> beanClass) {
        for (Class<?> candidate = beanClass; candidate != null; candidate = candidate.getEnclosingClass()) {
            try {
                Method builder = candidate.getMethod("builder");
                if (Modifier.isStatic(builder.getModifiers()) && RosettaModelObject.class.isAssignableFrom(builder.getReturnType())) {
                    return builder;
                }
            } catch (NoSuchMethodException e) {
                // not the generated type interface: try the enclosing class
            }
        }
        return null;
    }

    private static final class AttributeNameRecorder implements Processor {
        private final List<String> names = new ArrayList<>();

        @Override
        public <R extends RosettaModelObject> boolean processRosetta(RosettaPath path, Class<? extends R> rosettaType, R instance, RosettaModelObject parent, AttributeMeta... metas) {
            names.add(path.getElement().getPath());
            return false;
        }

        @Override
        public <R extends RosettaModelObject> boolean processRosetta(RosettaPath path, Class<? extends R> rosettaType, List<? extends R> instance, RosettaModelObject parent, AttributeMeta... metas) {
            names.add(path.getElement().getPath());
            return false;
        }

        @Override
        public <T> void processBasic(RosettaPath path, Class<? extends T> rosettaType, T instance, RosettaModelObject parent, AttributeMeta... metas) {
            names.add(path.getElement().getPath());
        }

        @Override
        public <T> void processBasic(RosettaPath path, Class<? extends T> rosettaType, Collection<? extends T> instance, RosettaModelObject parent, AttributeMeta... metas) {
            names.add(path.getElement().getPath());
        }

        @Override
        public Report report() {
            return null;
        }
    }
}
