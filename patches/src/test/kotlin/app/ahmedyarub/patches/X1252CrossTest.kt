package app.ahmedyarub.patches

import app.ahmedyarub.patches.harness.ApkPatching
import app.ahmedyarub.patches.harness.Bundle
import app.morphe.patcher.patch.loadPatchesFromJar
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID
import java.util.zip.ZipFile

private fun sha256(f: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    f.inputStream().buffered().use { input ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return java.util.HexFormat.of().formatHex(digest.digest())
}

private fun extensions(f: File) = ZipFile(f).use { zip ->
    zip.entries().toList().map { it.name }.filter { it.endsWith(".mpe", ignoreCase = true) }.toSet()
}

/** Explicit opt-in real-input task. A missing file/scan is an error, never a skipped acceptance. */
@Tag("x1252-apk")
class X1252CrossTest {
    @Test
    fun `Ahmed plus owner UI patches apply to a verified X independently in both source orders`() {
        fun prop(name: String): String = System.getProperty("morphe.x1252." + name)?.takeIf { it.isNotBlank() }
            ?: error("Missing verified input: morphe.x1252." + name)
        val apk = File(prop("apk")).canonicalFile
        val ahmed = File(prop("ahmed")).canonicalFile
        val expectedAhmed = prop("ahmedSha256").lowercase()
        val receiptFile = File(prop("receipt")).canonicalFile
        val receipt = Properties().also { p -> receiptFile.reader(Charsets.UTF_8).use { p.load(it) } }
        require(apk.name == "base.apk" && apk.parentFile == receiptFile.parentFile) { "Use preflight's local base + receipt" }
        val required = mapOf(
            "schema" to "x1252-input-v1", "packageName" to X1252Contract.PACKAGE,
            "versionName" to X1252Contract.VERSION, "versionCode" to "312520001", "apkCount" to "33",
            "apkmSha256" to "6faa29dbd776ec241a2e714c15033fead2d0c8bc48c8a20efa08bafdbad3dbd6",
            "signerSha256" to "0fd9a0cfb07b65950997b4eaebdc53931392391aa406538a3b04073bc2ce2fe9",
            "av" to "ClamAV", "avResult" to "clean",
        )
        required.forEach { (k, v) -> require(receipt.getProperty(k) == v) { "Invalid input receipt: " + k } }
        require(receipt.getProperty("avVersion", "").startsWith("ClamAV "))
        val baseSha = requireNotNull(receipt.getProperty("baseSha256"))
        require(baseSha.matches(Regex("[0-9a-f]{64}")) && sha256(apk) == baseSha) { "Verified base changed" }
        require(expectedAhmed.matches(Regex("[0-9a-f]{64}")) && sha256(ahmed) == expectedAhmed) {
            "Ahmed bytes do not match separately trusted v1.36.0 release digest"
        }
        X1252CrossOrders.run(apk, baseSha, ahmed, expectedAhmed, "x1252-apkm-base")
    }
}

/** Validate sources in the parent. Each ordered application below starts with a cold patch loader. */
internal object X1252CrossOrders {
    fun run(apk: File, inputSha: String, ahmed: File, expectedAhmed: String, mode: String) {
        val owner = Bundle.file.canonicalFile
        require(apk.isFile && sha256(apk) == inputSha) { "Input bytes changed" }
        require(ahmed.isFile && expectedAhmed.matches(Regex("[0-9a-f]{64}")) &&
            sha256(ahmed) == expectedAhmed) { "Ahmed digest mismatch" }
        require(owner != ahmed && extensions(owner) == setOf(X1252Contract.EXTENSION))
        require((extensions(owner) intersect extensions(ahmed)).isEmpty()) { "extension resource name collision" }
        val ownerSha = sha256(owner)
        val ownerNames = loadPatchesFromJar(linkedSetOf(owner)).mapNotNull { it.name }
        val ahmedNames = loadPatchesFromJar(linkedSetOf(ahmed)).mapNotNull { it.name }
        require(ownerNames.sorted() == X1252Contract.OWNER.sorted()) { "owner candidate not yet exactly two selectable UI patches" }
        require(ahmedNames.count { it == X1252Contract.AHMED_POST_COPY } == 1)
        require(ahmedNames.none { it in X1252Contract.OWNER })
        val run = UUID.randomUUID().toString()
        for (order in listOf("owner-first", "ahmed-first")) {
            val label = "$mode-$run-$order"
            val result = File(ApkPatching.buildDirectory, "tmp/$label.result").also { it.parentFile.mkdirs() }
            ApkPatching.runInFreshJvm(X1252CrossRunner::class.java.name, listOf(
                apk.path, inputSha, ahmed.path, expectedAhmed, owner.path, ownerSha, order, label, result.absolutePath))
            val lines = result.readLines()
            require(lines.count { it == "META\t" + X1252Contract.PACKAGE + "\t" + X1252Contract.VERSION } == 1)
            require(lines.none { it.startsWith("FAIL\t") || it.startsWith("UNRESOLVED\t") }) {
                lines.filter { it.startsWith("FAIL\t") || it.startsWith("UNRESOLVED\t") }.joinToString("\n")
            }
            val applied = lines.filter { it.startsWith("OK\t") }.map { it.substringAfter('\t') }.toSet()
            require(applied.containsAll(X1252Contract.OWNER + X1252Contract.AHMED_POST_COPY))
            require(X1252Contract.UPSTREAM_TOP_BAR !in applied)
            val outfile = File(lines.single { it.startsWith("APK\t") }.substringAfter('\t'))
            require(outfile.isFile && sha256(outfile) != inputSha) { "no modified output" }
            println("$mode $order: three selected patches applied; unsigned output sha256=" + sha256(outfile))
        }
    }
}

/** A new process isolates patcher caches and class loader state between source orders. */
object X1252CrossRunner {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 9)
        val base = File(args[0]); val ahmed = File(args[2]); val owner = File(args[4])
        require(sha256(base) == args[1] && sha256(ahmed) == args[3] && sha256(owner) == args[5])
        require(ApkPatching.metadata(base) == (X1252Contract.PACKAGE to X1252Contract.VERSION))
        val order = args[6]
        val sources = when (order) {
            "owner-first" -> linkedSetOf(owner, ahmed)
            "ahmed-first" -> linkedSetOf(ahmed, owner)
            else -> error("Unknown source order")
        }
        val wanted = X1252Contract.OWNER + X1252Contract.AHMED_POST_COPY
        // Do not inspect either source separately in this worker: the joint load must start cold.
        val loaded = loadPatchesFromJar(sources).filter { it.name in wanted }
        require(loaded.mapNotNull { it.name }.sorted() == wanted.sorted()) { "missing or ambiguous patch" }
        ApkPatching.patchHere(base, loaded.toSet(), args[7], File(args[8]))
    }
}
