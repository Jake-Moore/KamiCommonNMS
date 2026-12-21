// Lets the Java 17 era Paper dev bundles (1.17.1 to 1.19.2) set up on Java 21. Apply it from a version
// module whose dev bundle is listed in RespellDevBundleFloats.EXPECTED:
//     apply(from = "$rootDir/gradle/respell-dev-bundle-floats.gradle.kts")

import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Respells one float constant in a dev bundle's source patches so they apply to a Java 21 decompile.
 *
 * The patches were diffed against a decompile made on Java 17. paperweight decompiles on 21, and since
 * JDK 19 (JDK-4511638) Float.toString prints the world border constant `5.9999968E7D` as
 * `(double)5.999997E7F`, so those patch lines no longer match and applyDevBundlePatches fails. The
 * rewrite touches only lines that must match the decompile, context (' ') and removed ('-'); lines Paper
 * added ('+') are left alone.
 *
 * Only source text changes. The classes a module compiles against come from the bundle's Paperclip jar;
 * the patched sources sit beside them for the IDE and are never compiled.
 *
 * It fails the build rather than guess: a bundle with no entry in [EXPECTED], a different count, or the
 * old spelling left after the rewrite stops it. Re-derive the counts from the bundle when that happens.
 */
abstract class RespellDevBundleFloats : TransformAction<TransformParameters.None> {
    @get:InputArtifact
    abstract val input: Provider<FileSystemLocation>

    companion object {
        private const val WORLD_BORDER = "patches/net/minecraft/world/level/border/WorldBorder.java.patch"
        private const val WORLD_BORDER_COMMAND = "patches/net/minecraft/server/commands/WorldBorderCommand.java.patch"

        /** Per Minecraft version: occurrences of the constant on context and removed lines, per patch. */
        val EXPECTED: Map<String, Map<String, Int>> = mapOf(
            "1.17.1" to mapOf(WORLD_BORDER to 3),
            "1.18.1" to mapOf(WORLD_BORDER to 3, WORLD_BORDER_COMMAND to 6),
            "1.18.2" to mapOf(WORLD_BORDER to 3, WORLD_BORDER_COMMAND to 6),
            "1.19.2" to mapOf(WORLD_BORDER to 3, WORLD_BORDER_COMMAND to 5),
        )

        private val JAVA_17_SPELLING = Regex("""(-?)5\.9999968E7D""")
        private val MINECRAFT_VERSION = Regex(""""minecraftVersion"\s*:\s*"([^"]+)"""")
    }

    override fun transform(outputs: TransformOutputs) {
        val source = input.get().asFile
        val target = outputs.file("${source.nameWithoutExtension}-java21.zip")
        ZipFile(source).use { zip ->
            val config = zip.getEntry("config.json")?.let { zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) }
                ?: throw GradleException("${source.name} has no config.json, so it is not a paperweight dev bundle.")
            val version = MINECRAFT_VERSION.find(config)?.groupValues?.get(1)
                ?: throw GradleException("${source.name}'s config.json names no minecraftVersion.")
            val expected = EXPECTED[version]
                ?: throw GradleException("respell-dev-bundle-floats has no counts for Minecraft $version (${source.name}).")

            val rewritten = expected.mapValues { (patch, count) ->
                val text = zip.getEntry(patch)?.let { zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) }
                    ?: throw GradleException("$patch is not in ${source.name}.")
                respell(text, count, "$patch in ${source.name}")
            }

            ZipOutputStream(target.outputStream().buffered()).use { out ->
                for (entry in zip.entries().asSequence().filterNot { it.isDirectory }) {
                    out.putNextEntry(ZipEntry(entry.name))
                    val replacement = rewritten[entry.name]
                    if (replacement != null) out.write(replacement) else zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }

    private fun respell(text: String, expected: Int, what: String): ByteArray {
        var found = 0
        val lines = text.split("\n").map { line ->
            if (!line.mustMatchDecompile()) return@map line
            found += JAVA_17_SPELLING.findAll(line).count()
            line.replace(JAVA_17_SPELLING) { "(double)${it.groupValues[1]}5.999997E7F" }
        }
        check(found == expected) {
            "$what has $found occurrences of 5.9999968E7D on context and removed lines, expected $expected. " +
                "Re-derive the counts in gradle/respell-dev-bundle-floats.gradle.kts."
        }
        check(lines.none { it.mustMatchDecompile() && JAVA_17_SPELLING.containsMatchIn(it) }) {
            "$what still holds 5.9999968E7D on a context or removed line after the rewrite."
        }
        return lines.joinToString("\n").toByteArray(Charsets.UTF_8)
    }

    private fun String.mustMatchDecompile(): Boolean = (startsWith(" ") || startsWith("-")) && !startsWith("---")
}

val respelledForJava21: Attribute<Boolean> =
    Attribute.of("kamicommon.devBundleRespelledForJava21", Boolean::class.javaObjectType)

dependencies {
    attributesSchema { attribute(respelledForJava21) }
    artifactTypes.maybeCreate("zip").attributes.attribute(respelledForJava21, false)
    registerTransform(RespellDevBundleFloats::class) {
        from.attribute(respelledForJava21, false).attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "zip")
        to.attribute(respelledForJava21, true).attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "zip")
    }
}
configurations.named("paperweightDevelopmentBundle") {
    attributes.attribute(respelledForJava21, true)
}
