package com.rix.mugenx.core.data.apkext

import com.googlecode.d2j.Method
import com.googlecode.d2j.dex.Dex2jar
import com.googlecode.d2j.dex.DexExceptionHandler
import com.googlecode.d2j.node.DexMethodNode
import com.googlecode.d2j.reader.MultiDexFileReader
import com.rix.mugenx.core.common.AppLog
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * Converts the dex code of an APK extension into a JVM jar, once: the jar is kept next to the APK
 * ("<apk name>.v<VERSION>.jar", read-only) and reused while the APK is the same file.
 *
 * Three things the plain dex2jar output needs to run on a current JVM:
 * - names are kept as they are (dontSanitizeNames): by default dex2jar turns "-" into "_", which
 *   breaks every call to the host's Kotlin inline-class methods ("constructor-impl"…);
 * - stack map frames are computed (dex2jar writes version 52 classes without them, which the
 *   verifier rejects), resolving supertypes from the extension itself and the app's classes; a
 *   class referring to a type the app does not have is instead downgraded to class version 50,
 *   which the JVM verifies by type inference, so it still loads and fails only where it uses it;
 * - the APK's other files (assets/, META-INF service files…) are copied, since extensions read
 *   them as class loader resources as they do on Android.
 */
internal object ApkJarConverter {
    private const val VERSION = 1
    private const val TAG = "ApkJarConverter"

    fun jarFor(apk: File): File {
        val jar = File(apk.parentFile, "${apk.name}.v$VERSION.jar")
        if (jar.isFile) return jar
        val tmp = File(apk.parentFile, "${jar.name}.tmp")
        tmp.delete()
        val started = System.currentTimeMillis()
        val translated = File(apk.parentFile, "${jar.name}.d2j")
        try {
            translated.deleteRecursively()
            val failures = dex2jar(apk, translated)
            val downgraded = writeJar(apk, translated, tmp)
            Files.move(tmp.toPath(), jar.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            jar.setReadOnly()
            AppLog.d(
                TAG,
                "${apk.name}: converted in ${System.currentTimeMillis() - started} ms " +
                    "(methods not translated: $failures, classes without frames: $downgraded)",
            )
        } finally {
            translated.deleteRecursively()
            tmp.delete()
        }
        return jar
    }

    fun deleteStale(dir: File) {
        val current = Regex("""^(.+\.apk)\.v$VERSION\.jar$""")
        dir.listFiles { f -> f.name.contains(".apk.v") && f.name.endsWith(".jar") }.orEmpty().forEach { jar ->
            val apk = current.find(jar.name)?.groupValues?.get(1)?.let { File(dir, it) }
            if (apk == null || !apk.exists()) {
                jar.setWritable(true)
                if (!jar.delete()) AppLog.w(TAG, "cannot delete ${jar.name}")
            }
        }
    }

    private fun dex2jar(apk: File, out: File): Int {
        var failures = 0
        val handler = object : DexExceptionHandler {
            override fun handleFileException(e: Exception) {
                AppLog.w(TAG, "${apk.name}: dex2jar", e)
            }

            override fun handleMethodTranslateException(method: Method, node: DexMethodNode, mv: MethodVisitor, e: Exception) {
                failures++
                AppLog.w(TAG, "${apk.name}: ${method.owner}.${method.name} not translated: ${e.message}")
            }
        }
        val reader = MultiDexFileReader.open(Files.readAllBytes(apk.toPath()))
        out.mkdirs()
        Dex2jar.from(reader)
            .withExceptionHandler(handler)
            .reUseReg(false)
            .topoLogicalSort()
            .skipDebug(true)
            .optimizeSynchronized(false)
            .printIR(false)
            .noCode(false)
            .skipExceptions(false)
            .dontSanitizeNames(true)
            .to(out.toPath())
        return failures
    }

    private fun writeJar(apk: File, translated: File, out: File): Int {
        val classes = translated.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }
            .associate { it.relativeTo(translated).invariantSeparatorsPath to it.readBytes() }
        val hierarchy = TypeHierarchy(classes, ApkJarConverter::class.java.classLoader)
        var downgraded = 0
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            ZipFile(apk).use { zip ->
                zip.entries().asSequence().filter { !it.isDirectory && isResource(it.name) }.forEach { entry ->
                    zos.putNextEntry(ZipEntry(entry.name))
                    zip.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            classes.forEach { (name, bytes) ->
                val data = try {
                    val writer = FrameWriter(hierarchy)
                    ClassReader(bytes).accept(writer, 0)
                    writer.toByteArray()
                } catch (e: Exception) {
                    downgraded++
                    bytes.copyOf().also {
                        it[6] = 0
                        it[7] = 50
                    }
                }
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return downgraded
    }

    private fun isResource(name: String): Boolean =
        !name.matches(Regex("""classes\d*\.dex""")) &&
            name != "AndroidManifest.xml" &&
            name != "resources.arsc" &&
            !name.startsWith("res/") &&
            !name.matches(Regex("""META-INF/[^/]+\.(SF|RSA|DSA|EC|MF)"""))

    private class TypeHierarchy(private val own: Map<String, ByteArray>, private val host: ClassLoader) {
        private class Header(val superName: String?, val isInterface: Boolean)

        private val headers = HashMap<String, Header?>()

        private fun header(name: String): Header? = headers.getOrPut(name) {
            val bytes = own["$name.class"]
                ?: host.getResourceAsStream("$name.class")?.use { it.readBytes() }
                ?: return@getOrPut null
            val reader = ClassReader(bytes)
            Header(reader.superName, reader.access and Opcodes.ACC_INTERFACE != 0)
        }

        private fun supers(name: String): List<String> =
            generateSequence(name) { header(it)?.superName }.toList()

        fun commonSuperClass(a: String, b: String): String {
            if (a == b) return a
            val ha = header(a) ?: throw TypeNotPresentException(a, null)
            val hb = header(b) ?: throw TypeNotPresentException(b, null)
            if (ha.isInterface || hb.isInterface) return "java/lang/Object"
            val ofA = supers(a)
            return supers(b).firstOrNull { it in ofA } ?: "java/lang/Object"
        }
    }

    private class FrameWriter(private val hierarchy: TypeHierarchy) : ClassWriter(COMPUTE_FRAMES) {
        override fun getCommonSuperClass(type1: String, type2: String): String = hierarchy.commonSuperClass(type1, type2)
    }
}
