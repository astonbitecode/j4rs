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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.Test;

public class MavenDeployerTest {

    @Test
    public void depsAreResolvedCorrectly() throws Exception {
        var targetPath = getRandomTmpDeployTarget();
        MavenDeployer md = new MavenDeployer(targetPath);
        var deps = md.collectDependencies("org.openjfx:javafx-graphics:21.0.9");
        deps.forEach(dep -> System.out.println(dep.getArtifactId()));
        assert (deps.size() == 4);
        deletePath(Paths.get(targetPath));
    }

    @Test
    public void depsAreDeployedCorrectly() throws Exception {
        var targetPath = getRandomTmpDeployTarget();
        MavenDeployer md = new MavenDeployer(targetPath);
        md.deploy("org.openjfx", "javafx-graphics", "21.0.9", "", "jar");
        assert (Files.list(Paths.get(targetPath)).count() == 4);
        deletePath(Paths.get(targetPath));
    }

    @Test
    public void doDeployCallsFromApiForPomType() throws Exception {
        var targetPath = getRandomTmpDeployTarget();
        MavenDeployer md = new MavenDeployer(targetPath);
        md.deploy("org.openjfx", "javafx-graphics", "21.0.9", "", "pom");
        assert (Files.list(Paths.get(targetPath)).count() == 1);
        deletePath(Paths.get(targetPath));
    }

    private String getRandomTmpDeployTarget() {
        return System.getProperty("java.io.tmpdir") + File.separator + "j4rs-" + new Random().nextLong();
    }

    public static void deletePath(Path path) throws IOException {
        if (!Files.isDirectory(path)) {
            return;
        }
        try (Stream<Path> files = Files.list(path)) {
            files.forEach(f -> {
                try {
                    Files.delete(f);
                } catch (IOException ignore) {
                }
            });
        }
        Files.delete(path);
    }

}
