package app.ahmedyarub.patches

import app.ahmedyarub.patches.harness.ApkPatching
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Separate input route for the untouched Uptodown XAPK. No network, APK execution, signing or install.
 * A Defender input index certifies the original and its splits, never a merged or patched APK.
 */
internal object X1252XapkEvidence {
    private const val originalSha = "720b9d941a96c206829af49c57e79230b9add472dd42c29b8805525dca3c5e26"
    private const val expectedBaseSha = "1df6bb7dbd2059f6b53458bb54a7765985e3bd79ec7ed7406cceb50208645d96"
    private const val signerSha = "0fd9a0cfb07b65950997b4eaebdc53931392391aa406538a3b04073bc2ce2fe9"
    const val AHMED_SHA = "a887ccb2f7030ff6182c5364bd921475ce7969839865488d9bcd14e5d305a26c"
    private const val originalName = "x-twitter-12-52-0-prod-01.xapk"
    private const val inputSchema = "x1252-uptodown-defender-input-v1"
    private const val mergeSchema = "x1252-stock-morphe-merge-v1"
    private const val versionCode = "312520001"
    private const val defender = "Microsoft Defender Antivirus"
    private const val mergeProducer = "app.morphe.patcher.apk.ApkMerger.mergeBundle"
    private const val mergeVersion = "2.9.0"
    private const val expectedOriginalSize = 181160584L
    private const val apkCount = 69
    private val shaPattern = Regex("[0-9a-fA-F]{64}")
    private val modulePattern = Regex("module[0-9]{3}\\.apk")
    private val modernScheme = Regex("^Verified using v(?:2|3(?:\\.\\d+)?) scheme.*: true\\s*$")
    private val armLibrary = Regex("lib/arm64-v8a/[^/\\\\]+\\.so")

    internal data class Source(val original: File, val base: File, val baseSha: String, val originalSha: String)

    internal data class StockMerge(val apk: File, val sha: String)

    fun requireInput(original: File, index: File): Source {
        val f = original.canonicalFile
        val r = index.canonicalFile
        require(f.name == originalName && f.isFile && f.length() == expectedOriginalSize) { "Not the untouched Uptodown XAPK" }
        require(r.name == "input-xapk-defender-verified-index.json") { "Use the per-entry Defender input index" }
        val root = r.parentFile
        val j = read(r)
        require(j.str("schema") == inputSchema && j.trueValue("inputOnly") && j.trueValue("validatedByEntryReceipts"))
        require(j.str("originalFile") == "original/" + originalName && under(root, j.str("originalFile")) == f)
        require(j.sha("xapkSha256") == originalSha && sha(f) == originalSha && j.num("xapkBytes") == expectedOriginalSize)
        require(j.str("packageName") == X1252Contract.PACKAGE && j.str("versionName") == X1252Contract.VERSION &&
            j.num("versionCode").toString() == versionCode && j.num("apkCount") == apkCount.toLong())
        require(j.num("minimumAndroidSdk") == 29L && j.str("av") == defender && j.str("avResult") == "clean")
        require(j.sha("signerSha256") == signerSha && j.sha("baseSha256") == expectedBaseSha)
        val av = j.obj("originalDefender")
        require(av.str("filename") == originalName && av.num("bytes") == expectedOriginalSize &&
            av.sha("sha256") == originalSha && av.str("engine") == defender &&
            av.str("engineSigner") == "Valid" && av.trueValue("noRemediation") &&
            av.num("maps") == 0L && av.num("sampleConsent") == 0L &&
            av.str("platform").isNotBlank() && av.str("signatureDatabase").isNotBlank() && noThreats(av.array("result"))) {
            "The original XAPK does not have a completed local Defender receipt"
        }

        val baseRow = j.obj("base")
        require(j.str("baseFile") == "modules/module000.apk" && baseRow.str("name") == "module000.apk" &&
            baseRow.sha("sha256") == expectedBaseSha && baseRow.sha("signerSha256") == signerSha)
        require(baseRow.trueValue("packageMeetsExpected") && expectedPackage(baseRow.str("packageLine")) &&
            baseRow.num("baseArm64LibCount") == 0L && baseRow.num("scanExit") == 0L &&
            baseRow.num("maps") == 0L && baseRow.num("sampleConsent") == 0L &&
            verifiedModern(baseRow.array("verified")) && noThreats(baseRow.array("scanVerdict")))
        val base = under(root, j.str("baseFile"))
        require(base.isFile && base.length() == baseRow.num("bytes") && sha(base) == expectedBaseSha) {
            "The locally verified extracted base APK changed"
        }

        val splits = j.array("splits").map { it.asJsonObject }
        require(splits.size + 1 == apkCount)
        require(splits.map { it.str("module") }.toSet().size == splits.size &&
            splits.map { it.str("split") }.toSet().size == splits.size &&
            splits.map { it.str("archiveEntry").lowercase(Locale.ROOT) }.toSet().size == splits.size)
        splits.forEach { row ->
            val split = row.str("split")
            val declaredVersion = row.str("versionName")
            // Config splits may omit versionName, as shown by aapt2 on this exact archive.
            // Never accept a different nonempty version, package, versionCode, split or certificate.
            require(row.str("module") != "module000.apk" && modulePattern.matches(row.str("module")) &&
                split.isNotBlank() && row.str("versionCode") == versionCode &&
                (declaredVersion.isEmpty() || declaredVersion == X1252Contract.VERSION) &&
                expectedPackage(row.str("packageLine"), declaredVersion, split) &&
                row.sha("sha256").matches(shaPattern) && row.sha("signature") == signerSha &&
                row.str("avName") == defender && row.str("avResult") == "No threats" && row.num("avExit") == 0L &&
                row.num("maps") == 0L && row.num("sampleConsent") == 0L && verifiedModern(row.array("schemes"))) {
                "An APK split lacks verified identity, signature, or an individual no-threat receipt"
            }
        }
        ZipFile(f).use { zip ->
            val entries = zip.entries().toList().filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
            require(entries.size == apkCount &&
                entries.map { it.name.lowercase(Locale.ROOT) }.toSet().size == entries.size &&
                entries.none { it.name.contains('/') || it.name.contains('\\') }) { "Unexpected APK entry set" }
            val byName = entries.associateBy { it.name }
            splits.forEach { row ->
                require(byName[row.str("archiveEntry")]?.size == row.num("bytes")) { "A receipt is not tied to this XAPK" }
            }
            val baseEntry = (byName.keys - splits.map { it.str("archiveEntry") }.toSet()).single()
            require(byName.getValue(baseEntry).size == baseRow.num("bytes"))
        }

        val armRows = j.array("arm64").map { it.asJsonObject }
        val armSplits = splits.filter { it.num("arm64LibCount") > 0L }
        require(armRows.size == 4 && armSplits.size == armRows.size &&
            armRows.map { it.str("module") }.toSet() == armSplits.map { it.str("module") }.toSet())
        val byArm = armSplits.associateBy { it.str("module") }
        armRows.forEach {
            val split = byArm.getValue(it.str("module"))
            require(it.str("split") == split.str("split") && it.str("split").endsWith("config.arm64_v8a") &&
                it.num("arm64LibCount") == split.num("arm64LibCount") && it.num("arm64LibCount") > 0L)
        }
        return Source(f, base, expectedBaseSha, originalSha)
    }

    /**
     * This cannot itself make or certify a stock merge. Accept only a trusted local receipt from a
     * verified run of the same official unfiltered ApkMerger 2.9.0 used by Manager 2.11.0.
     * The receipt is about transformed, unsigned stock input, not the original publisher APK.
     */
    fun requireStockMerge(source: Source, apk: File, receipt: File): StockMerge {
        val f = apk.canonicalFile
        val r = receipt.canonicalFile
        require(f.isFile && f != source.original && f != source.base &&
            f.name != "base.apk" && f.extension == "apk" && f.parentFile == r.parentFile) {
            "A hash-linked official stock merge is required, not base.apk, a renamed XAPK, or a patched build"
        }
        val j = read(r)
        require(j.str("schema") == mergeSchema && j.str("producer") == mergeProducer &&
            j.str("producerVersion") == mergeVersion && j.trueValue("unfiltered") && j.trueValue("unsignedStock") &&
            j.sha("originalXapkSha256") == source.originalSha && j.sha("baseSha256") == source.baseSha &&
            j.str("apkFile") == f.name && j.num("sourceApkCount") == apkCount.toLong() &&
            j.str("packageName") == X1252Contract.PACKAGE && j.str("versionName") == X1252Contract.VERSION &&
            j.num("versionCode").toString() == versionCode)
        val digest = j.sha("apkSha256")
        require(digest != source.baseSha && digest != source.originalSha && sha(f) == digest &&
            sha(source.original) == source.originalSha) { "The stock merge or the original changed" }
        ZipFile(f).use { zip ->
            require(zip.getEntry("AndroidManifest.xml") != null) { "The merge is not a single APK" }
            val arm64 = zip.entries().toList().count { !it.isDirectory && it.size > 0 && armLibrary.matches(it.name) }
            require(arm64 > 0 && arm64.toLong() == j.num("arm64LibCount")) { "No verified arm64 libraries in stock merge" }
        }
        return StockMerge(f, digest)
    }

    private fun expectedPackage(line: String, declaredVersion: String = X1252Contract.VERSION, split: String? = null) =
        line.startsWith("package: name='" + X1252Contract.PACKAGE + "' ") &&
            line.contains(" versionCode='" + versionCode + "'") && line.contains(" versionName='" + declaredVersion + "'") &&
            if (split == null) !line.contains(" split='") else line.contains(" split='" + split + "'")
    private fun modernLine(line: String) = modernScheme.matches(line)
    private fun verifiedModern(a: JsonArray) = a.any { modernLine(it.asString) }
    private fun noThreats(a: JsonArray) = a.any { it.asString.trim() == "Scan finished." } &&
        a.any { it.asString.trim().endsWith(" found no threats.") }
    private fun under(root: File, relative: String): File {
        val f = File(root, relative).canonicalFile
        require(f.toPath().startsWith(root.canonicalFile.toPath()) && f != root.canonicalFile)
        return f
    }

    private fun read(f: File): JsonObject {
        require(f.isFile && f.length() in 1L..1048576L) { "Missing or unusually large local receipt" }
        return f.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
    }
    private fun JsonObject.str(k: String) = requireNotNull(get(k)) { "Missing receipt field " + k }.asString
    private fun JsonObject.num(k: String): Long = requireNotNull(str(k).toLongOrNull()) { "Bad receipt number " + k }
    private fun JsonObject.sha(k: String) = str(k).also { require(shaPattern.matches(it)) { "Bad receipt hash " + k } }.lowercase(Locale.ROOT)
    private fun JsonObject.trueValue(k: String): Boolean {
        val field = get(k) ?: return false
        return field.isJsonPrimitive && field.asJsonPrimitive.isBoolean && field.asBoolean
    }
    private fun JsonObject.obj(k: String) = requireNotNull(getAsJsonObject(k))
    private fun JsonObject.array(k: String) = requireNotNull(getAsJsonArray(k))
    private fun sha(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val length = input.read(buffer)
                if (length < 0) break
                digest.update(buffer, 0, length)
            }
        }
        return HexFormat.of().formatHex(digest.digest())
    }
}

private fun required(name: String): String = System.getProperty("morphe.x1252." + name)?.takeIf { it.isNotBlank() }
    ?: error("Missing verified XAPK input: morphe.x1252." + name)

private fun verifiedSource() = X1252XapkEvidence.requireInput(File(required("xapk")), File(required("xapkReceipt")))

@Tag("x1252-xapk-receipt")
class X1252XapkReceiptTest {
    @Test
    fun validateOfficialOriginalAndSplitIndexWithoutPatching() {
        val evidence = verifiedSource()
        println("XAPK input index verified (original and extracted base hashes): " + evidence.originalSha +
            ". No stock merge, patch apply, signing, or device test was performed.")
    }
}

@Tag("x1252-xapk")
class X1252XapkCrossTest {
    @Test
    fun applyBothOrdersOnlyOnHashedOfficialStockMerge() {
        val evidence = verifiedSource()
        val merged = X1252XapkEvidence.requireStockMerge(evidence,
            File(required("stockMergedApk")), File(required("stockMergeReceipt")))
        require(ApkPatching.metadata(merged.apk) == (X1252Contract.PACKAGE to X1252Contract.VERSION))
        val ahmedSha = required("ahmedSha256").lowercase(Locale.ROOT)
        require(ahmedSha == X1252XapkEvidence.AHMED_SHA) { "Ahmed v1.36.0 release digest did not match its attested pins" }
        X1252CrossOrders.run(merged.apk, merged.sha, File(required("ahmed")).canonicalFile, ahmedSha, "x1252-xapk-stock")
    }
}
