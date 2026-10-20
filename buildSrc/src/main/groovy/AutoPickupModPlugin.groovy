import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.toolchain.JavaLanguageVersion

/**
 * The parts every per-version mod build used to copy: archive name, source roots, Java toolchain and
 * bytecode level, LICENSE in the jar, and the Maven publication. Apply it after the loader plugin and
 * call {@code autopickup.mod(...)} once (see {@link AutoPickupModExtension#mod}).
 */
class AutoPickupModPlugin implements Plugin<Project> {
    @Override
    void apply(Project project) {
        project.pluginManager.apply('java')
        project.pluginManager.apply('maven-publish')
        project.extensions.create('autopickup', AutoPickupModExtension, project)
    }
}

class AutoPickupModExtension {
    final Project project

    AutoPickupModExtension(Project project) {
        this.project = project
    }

    /**
     * Configures this mod build.
     *
     * @param args loader:    archive and publication suffix ("fabric", "forge", "neoforge")
     *             toolchain: JDK to compile with
     *             release:   bytecode level, which can be lower than the toolchain (1.16.5 targets 8)
     *             java:      roots whose src/main/java is compiled in, in order
     *             resources: roots whose src/main/resources is packaged, in order; with
     *                        processResources' EXCLUDE strategy the first copy of a file wins
     *             A root is a project path (":common"), ".." for this version's shared folder, or a
     *             path relative to the repository root ("core", "shared/26+").
     */
    void mod(Map args) {
        // Locals, not fields, inside the closures below: Gradle's generated subclass of this extension
        // hides private members from them.
        Project p = project
        String loader = args.loader
        int toolchain = args.toolchain as int
        int release = args.release as int
        String archivesName = "${p.archives_base_name}-${loader}"

        p.base.archivesName = archivesName

        def main = p.extensions.getByType(SourceSetContainer).getByName('main')
        List<File> javaRoots = (args.java ?: []).collect { root(it as String) }
        List<File> resourceRoots = (args.resources ?: []).collect { root(it as String) }
        main.java.srcDirs += javaRoots.collect { new File(it, 'src/main/java') }
        main.resources.srcDirs += resourceRoots.collect { new File(it, 'src/main/resources') }

        p.extensions.getByType(JavaPluginExtension).with {
            it.toolchain.languageVersion = JavaLanguageVersion.of(toolchain)
            it.withSourcesJar()
        }
        p.tasks.withType(JavaCompile).configureEach {
            it.options.encoding = 'UTF-8'
            it.options.release = release
        }

        p.tasks.named('processResources') {
            it.duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        }
        p.tasks.named('jar') { jar ->
            jar.from(p.rootProject.file('LICENSE')) {
                it.rename { "${it}_${archivesName}" }
            }
        }

        def javaComponent = p.components.java
        p.extensions.getByType(PublishingExtension).publications.create('mavenJava', MavenPublication) {
            it.artifactId = archivesName
            it.from(javaComponent)
        }
    }

    // Not private: Gradle decorates extensions as a generated subclass, which hides private methods
    // from the closures above.
    File root(String spec) {
        if (spec.startsWith(':')) return project.project(spec).projectDir
        if (spec == '..') return project.file('..')
        return project.rootProject.file(spec)
    }
}
