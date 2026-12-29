/*
 * Copyright 2026 astonbitecode Licensed under the Apache License, Version 2.0 (the "License"); you
 * may not use this file except in compliance with the License. You may obtain a copy of the License
 * at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.astonbitecode.j4rs.api.deploy;

import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactResult;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResult;
import org.eclipse.aether.supplier.RepositorySystemSupplier;
import org.eclipse.aether.supplier.SessionBuilderSupplier;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.util.filter.DependencyFilterUtils;

public class MavenDeployer implements MavenDeployerApi {
    private static final String DEBUG_LOGGING_LEVEL = "debug";
    private final SimpleMavenDeployer simpleMavenDeployer;
    private final boolean debugLoggingEnabled;

    public MavenDeployer() {
        this.simpleMavenDeployer = new SimpleMavenDeployer();
        debugLoggingEnabled = DEBUG_LOGGING_LEVEL.equalsIgnoreCase(System.getenv("J4RS_CONSOLE_LOG_LEVEL"));
    }

    public MavenDeployer(String deployTarget) {
        this.simpleMavenDeployer = new SimpleMavenDeployer(deployTarget);
        debugLoggingEnabled = DEBUG_LOGGING_LEVEL.equalsIgnoreCase(System.getenv("J4RS_CONSOLE_LOG_LEVEL"));
    }

    public MavenDeployer(String repoBase, String deployTarget) {
        this.simpleMavenDeployer = new SimpleMavenDeployer(repoBase, deployTarget);
        debugLoggingEnabled = DEBUG_LOGGING_LEVEL.equalsIgnoreCase(System.getenv("J4RS_CONSOLE_LOG_LEVEL"));
    }

    public MavenDeployer(String repoBase, boolean checkLocalCache, String deployTarget) {
        this.simpleMavenDeployer = new SimpleMavenDeployer(repoBase, checkLocalCache, deployTarget);
        debugLoggingEnabled = DEBUG_LOGGING_LEVEL.equalsIgnoreCase(System.getenv("J4RS_CONSOLE_LOG_LEVEL"));
    }

    @Override
    public void deploy(String groupId, String artifactId, String version, String qualifier) throws IOException {
        List<String> errors = this.doDeploy(groupId, artifactId, version, qualifier, "jar");
        if (errors.size() > 0) {
            String errorString = errors.stream().collect(Collectors.joining(","));
            throw new IOException("Error during Maven artifact deployment: " + errorString);
        }
    }

    @Override
    public void deploy(String groupId, String artifactId, String version, String qualifier, String artifactType) throws IOException {
        List<String> errors = this.doDeploy(groupId, artifactId, version, qualifier, artifactType);
        if (errors.size() > 0) {
            String errorString = errors.stream().collect(Collectors.joining(","));
            throw new IOException("Error during Maven artifact deployment: " + errorString);
        }
    }

    @Override
    public String getRepoBase() {
        return simpleMavenDeployer.getRepoBase();
    }

    @Override
    public String getDeployTarget() {
        return simpleMavenDeployer.getDeployTarget();
    }

    private List<String> doDeploy(String groupId, String artifactId, String version, String qualifier, String artifactType) throws IOException {
        List<String> errors = new ArrayList<>();
        if (!DeployUtils.artifactExists(groupId, artifactId, version, qualifier, artifactType, getDeployTarget())) {
            try {
                String rootCoordinate = String.format("%s:%s:%s%s:%s", groupId, artifactId, artifactType, (qualifier != null && qualifier.isBlank()) ? "" : ":" + qualifier, version);
                List<J4rsArtifact> dependencies = collectDependencies(rootCoordinate);
                for (J4rsArtifact dep : dependencies) {
                    if (!dep.getArtifactId().contains("j4rs")) {
                        // Deploy only for the needed os
                        if (dep.getClassifier() == null || dep.getClassifier().length() == 0 || dep.getClassifier().contains(System.getProperty("os.name").toLowerCase())) {
                            if (artifactType.equals("pom")) {
                                // For pom types the qualifiers should not be defined
                                simpleMavenDeployer.deploy(groupId, artifactId, version, "", "pom");
                            } else {
                                simpleMavenDeployer.deploy(dep.getGroupId(), dep.getArtifactId(), dep.getVersion(), dep.getClassifier(), artifactType);
                            }
                        }
                    }
                }
            } catch (Exception error) {
                // if (debugLoggingEnabled) {
                error.printStackTrace();
                // }
                errors.add(error.getMessage());
            }
        }
        return errors;
    }

    List<J4rsArtifact> collectDependencies(String rootCoords) throws Exception {
        RepositorySystem system = new RepositorySystemSupplier().get();
        try {
            RepositorySystemSession.SessionBuilder builder = new SessionBuilderSupplier(system).get().withLocalRepositoryBaseDirectories(Paths.get("target/local-repo"));

            try (RepositorySystemSession.CloseableSession session = builder.build()) {
                String repoBase = simpleMavenDeployer.getRepoBase();
                RemoteRepository central = new RemoteRepository.Builder("id", "default", repoBase).build();

                CollectRequest collect = new CollectRequest();
                collect.setRoot(new Dependency(new DefaultArtifact(rootCoords), JavaScopes.RUNTIME));
                collect.setRepositories(Collections.singletonList(central));

                DependencyRequest request = new DependencyRequest(collect, DependencyFilterUtils.classpathFilter(JavaScopes.RUNTIME));
                DependencyResult result = system.resolveDependencies(session, request);

                List<J4rsArtifact> dependencies = new ArrayList<>();
                for (ArtifactResult artifactResult : result.getArtifactResults()) {
                    Artifact artifact = artifactResult.getArtifact();
                    dependencies.add(new J4rsArtifact(artifact.getGroupId(), artifact.getArtifactId(), artifact.getVersion(), "jar", artifact.getClassifier()));
                }
                return dependencies;
            }
        } finally {
            system.shutdown();
        }
    }

    // void callSimpleMavenDeployer(String groupId, String artifactId, String version, String qualifier,
    // String artifactType, List<SimpleMavenDeployer> deployers) throws IOException {
    // if (deployers != null && deployers.size() > 0) {
    // try {
    // deployers.get(0).deploy(groupId, artifactId, version, qualifier, artifactType);
    // } catch (IOException error) {
    // if (deployers.size() == 1) {
    // throw error;
    // } else {
    // List<SimpleMavenDeployer> reducedDeployers = deployers.subList(1, deployers.size() - 1);
    // callSimpleMavenDeployer(groupId, artifactId, version, qualifier, artifactType, reducedDeployers);
    // }
    // }
    // }
    // }
    public static class J4rsArtifact {
        private final String groupId;
        private final String artifactId;
        private final String version;
        private final String type;
        private final String classifier;

        public J4rsArtifact(String group, String name, String version, String type, String classifier) {
            this.groupId = group;
            this.artifactId = name;
            this.version = version;
            this.type = type;
            this.classifier = classifier;
        }

        public String getGroupId() {
            return groupId;
        }

        public String getArtifactId() {
            return artifactId;
        }

        public String getVersion() {
            return version;
        }

        public String getType() {
            return type;
        }

        public String getClassifier() {
            return classifier;
        }
    }
}
