/*
 * (c) Copyright 2019 Palantir Technologies Inc. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.palantir.gradle.versions;

import static com.palantir.gradle.testing.assertion.GradlePluginTestAssertions.assertThat;

import com.palantir.gradle.testing.execution.GradleInvoker;
import com.palantir.gradle.testing.execution.InvocationResult;
import com.palantir.gradle.testing.junit.DisabledConfigurationCache;
import com.palantir.gradle.testing.junit.GradlePluginTests;
import com.palantir.gradle.testing.maven.MavenArtifact;
import com.palantir.gradle.testing.maven.MavenRepo;
import com.palantir.gradle.testing.project.RootProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@GradlePluginTests
@DisabledConfigurationCache("Cannot reference a Gradle script object from a Groovy closure")
class GetVersionPluginIntegrationTest {

    @BeforeEach
    void setup(RootProject project) {
        project.buildGradle().plugins().add("com.palantir.consistent-versions");
        project.file("versions.props").createEmpty();
        project.file("versions.lock").createEmpty();
    }

    @Test
    void get_version_is_callable_from_groovy_with_string_and_configuration_args(
            GradleInvoker gradle, RootProject project) {
        project.buildGradle().plugins().add("java");
        project.buildGradle().append("""
            tasks.register('callGetVersion') {
                doLast {
                    getVersion('com.google.guava:guava', configurations.runtimeClasspath)
                }
            }
            """);
        InvocationResult result = gradle.withArgs("callGetVersion").buildsWithFailure();
        assertThat(result)
                .output()
                .contains("Unable to find 'com.google.guava:guava' in configuration ':runtimeClasspath'");
    }

    @Test
    void get_version_is_callable_from_groovy_with_two_string_args_and_configuration_arg(
            GradleInvoker gradle, RootProject project) {
        project.buildGradle().plugins().add("java");
        project.buildGradle().append("""
            tasks.register('callGetVersion') {
                doLast {
                    getVersion('com.google.guava', 'guava', configurations.runtimeClasspath)
                }
            }
            """);
        InvocationResult result = gradle.withArgs("callGetVersion").buildsWithFailure();
        assertThat(result)
                .output()
                .contains("Unable to find 'com.google.guava:guava' in configuration ':runtimeClasspath'");
    }

    @Test
    void get_version_is_callable_from_groovy_with_two_string_args(GradleInvoker gradle, RootProject project) {
        project.buildGradle().plugins().add("java");
        project.buildGradle().append("""
            tasks.register('callGetVersion') {
                doLast {
                    getVersion('com.google.guava', 'guava')
                }
            }
            """);
        InvocationResult result = gradle.withArgs("callGetVersion").buildsWithFailure();
        assertThat(result)
                .output()
                .contains("Unable to find 'com.google.guava:guava' in configuration ':gcvGetVersions'");
    }

    @Test
    void get_version_fails_when_called_at_configuration_time(GradleInvoker gradle, RootProject project) {
        project.buildGradle().plugins().add("java");
        project.buildGradle().append("""
            getVersion('com.google.guava', 'guava')
            """);
        InvocationResult result = gradle.withArgs("help").buildsWithFailure();
        assertThat(result).output().contains("""
            Not allowed to call gradle-consistent-versions's \
            getVersion("com.google.guava", "guava", configurations.gcvGetVersions) at configuration time\
            """);
    }

    @Test
    void get_version_called_from_each_dependency_gives_clear_error(
            GradleInvoker gradle, RootProject project, MavenRepo repo) {
        repo.publish(MavenArtifact.of("com.example:foo:1.0"));
        project.buildGradle().plugins().add("java");
        project.buildGradle().append("""
            repositories { maven { url uri("%s") } }
            dependencies { implementation 'com.example:foo' }
            configurations.all {
                resolutionStrategy.eachDependency { details ->
                    if (details.requested.name == 'foo') {
                        details.useVersion getVersion('com.example:foo')
                    }
                }
            }
            tasks.register('resolveIt') { doLast { configurations.runtimeClasspath.resolve() } }
            """, repo.path());
        project.file("versions.props").overwrite("com.example:foo = 1.0");

        InvocationResult result = gradle.withArgs("resolveIt").buildsWithFailure();
        assertThat(result).output().contains("Cannot call getVersion");
    }
}
