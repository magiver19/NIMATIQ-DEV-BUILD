package com.example.engine

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.domain.model.ApkInspectionResult
import com.example.domain.model.KeystoreInspectionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Real cryptographic engine for Android Keystores (PKCS12/BKS/JKS) and APK signature verification.
 * Uses java.security.KeyStore, X.509 ASN.1 DER certificate generation, and Android PackageManager.
 */
class KeystoreCryptoEngine(private val context: Context) {

    val keystoresDir: File by lazy {
        File(context.filesDir, "keystores").apply { if (!exists()) mkdirs() }
    }

    suspend fun createPkcs12Keystore(
        fileName: String,
        alias: String,
        storePass: String,
        keyPass: String,
        commonName: String,
        organization: String,
        country: String,
        validityYears: Int
    ): Pair<File, KeystoreInspectionResult> = withContext(Dispatchers.IO) {
        require(validityYears in 1..100) { "A validade da Keystore deve estar entre 1 e 100 anos." }
        val cleanName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".p12") || it.endsWith(".keystore")) it else "$it.p12" }
        val targetFile = File(keystoresDir, cleanName)
        if (targetFile.exists()) {
            throw IllegalStateException("Já existe uma keystore com este nome ($cleanName). Não sobrescrevemos chaves sem autorização.")
        }

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val keyPair = kpg.generateKeyPair()

        val issuedAt = System.currentTimeMillis()
        val notBefore = Date(issuedAt - 60_000L)
        val notAfter = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            timeInMillis = issuedAt
            add(Calendar.YEAR, validityYears)
        }.time
        val cert = buildSelfSignedX509Cert(
            keyPair = keyPair,
            cn = commonName.ifBlank { "Nimatiq Release" },
            org = organization.ifBlank { "Nimatiq Build" },
            country = country.take(2).uppercase().ifBlank { "BR" },
            notBefore = notBefore,
            notAfter = notAfter
        )

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(
            alias,
            keyPair.private,
            keyPass.toCharArray(),
            arrayOf(cert)
        )
        FileOutputStream(targetFile).use { fos ->
            ks.store(fos, storePass.toCharArray())
        }

        targetFile to inspectKeystoreFile(targetFile, storePass, alias)
    }

    suspend fun importKeystoreFromUri(uri: Uri, targetFileName: String): File = withContext(Dispatchers.IO) {
        val cleanName = targetFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "imported_${System.currentTimeMillis()}.keystore" }
        val outFile = File(keystoresDir, cleanName)
        if (outFile.exists()) {
            throw IllegalStateException("Arquivo '$cleanName' já existe no cofre local. Renomeie antes de importar.")
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Não foi possível ler o arquivo selecionado.")
        outFile
    }

    suspend fun importApkReferenceFromUri(uri: Uri, baseId: String): File = withContext(Dispatchers.IO) {
        val safeBaseId = baseId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            .ifBlank { throw IllegalArgumentException("Identificador de base inválido.") }
        val dir = File(context.filesDir, "apk-references/$safeBaseId").apply { if (!exists()) mkdirs() }
        val target = File(dir, "reference_${UUID.randomUUID()}.apk")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Não foi possível abrir o APK selecionado.")
            if (!target.isFile || target.length() == 0L) throw IllegalStateException("O arquivo APK importado está vazio.")
            target
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    suspend fun copyApkToReference(source: File, baseId: String): File = withContext(Dispatchers.IO) {
        require(source.isFile && source.length() > 0L && source.extension.equals("apk", ignoreCase = true)) {
            "O artefato selecionado não é um APK disponível."
        }
        val safeBaseId = baseId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            .ifBlank { throw IllegalArgumentException("Identificador de base inválido.") }
        val dir = File(context.filesDir, "apk-references/$safeBaseId").apply { if (!exists()) mkdirs() }
        val target = File(dir, "build_${UUID.randomUUID()}.apk")
        try {
            source.inputStream().use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
            if (!target.isFile || target.length() == 0L) throw IllegalStateException("A cópia privada do APK ficou vazia.")
            target
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    suspend fun deleteStoredApkReference(baseId: String, artifactPath: String): Boolean = withContext(Dispatchers.IO) {
        if (artifactPath.isBlank()) return@withContext true
        val safeBaseId = baseId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (safeBaseId.isBlank() || safeBaseId != baseId) return@withContext false

        val baseDirectory = File(context.filesDir, "apk-references/$safeBaseId")
        val basePath = baseDirectory.canonicalPath.trimEnd(File.separatorChar)
        val target = File(artifactPath)
        val targetPath = target.canonicalPath
        if (!targetPath.startsWith("$basePath${File.separator}") || targetPath == basePath) {
            return@withContext false
        }
        if (!target.exists()) return@withContext true
        if (!target.isFile) return@withContext false

        val deleted = target.delete()
        if (deleted && baseDirectory.isDirectory && baseDirectory.listFiles()?.isEmpty() == true) {
            baseDirectory.delete()
        }
        deleted || !target.exists()
    }

    suspend fun inspectKeystoreFile(
        file: File,
        storePass: String,
        preferredAlias: String? = null
    ): KeystoreInspectionResult = withContext(Dispatchers.IO) {
        if (!file.exists()) throw IllegalStateException("Arquivo de keystore não encontrado.")
        val candidateTypes = listOf("PKCS12", "BKS", KeyStore.getDefaultType(), "JKS")
        var loadedType = ""
        var loadedKs: KeyStore? = null
        var lastError: Exception? = null

        for (type in candidateTypes.distinct()) {
            try {
                val ks = KeyStore.getInstance(type)
                FileInputStream(file).use { fis ->
                    ks.load(fis, storePass.toCharArray())
                }
                loadedKs = ks
                loadedType = type
                break
            } catch (e: Exception) {
                lastError = e
            }
        }

        val ks = loadedKs ?: throw IllegalStateException(
            "Falha ao abrir keystore (verifique senha ou use keytool no Runner Linux para JKS proprietário): ${lastError?.message}"
        )

        val aliases = ks.aliases().toList()
        if (aliases.isEmpty()) throw IllegalStateException("Nenhum alias encontrado na keystore.")
        val primaryAlias = if (!preferredAlias.isNullOrBlank() && aliases.contains(preferredAlias)) {
            preferredAlias
        } else {
            aliases.first()
        }

        val cert = ks.getCertificate(primaryAlias) as? X509Certificate
            ?: throw IllegalStateException("Alias '$primaryAlias' não contém certificado X.509.")

        val encoded = cert.encoded
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

        KeystoreInspectionResult(
            storeType = loadedType,
            aliases = aliases,
            primaryAlias = primaryAlias,
            subjectDn = cert.subjectX500Principal.name,
            issuerDn = cert.issuerX500Principal.name,
            validFrom = dateFmt.format(cert.notBefore),
            validUntil = dateFmt.format(cert.notAfter),
            sha1 = digestHex(encoded, "SHA-1"),
            sha256 = digestHex(encoded, "SHA-256"),
            md5 = digestHex(encoded, "MD5"),
            serialHex = cert.serialNumber.toString(16).uppercase()
        )
    }

    @Suppress("DEPRECATION")
    suspend fun inspectApk(apkFile: File): ApkInspectionResult = withContext(Dispatchers.IO) {
        if (!apkFile.exists()) throw IllegalStateException("APK não encontrado: ${apkFile.absolutePath}")
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pkgInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: throw IllegalStateException("Arquivo não é um pacote APK válido.")

        val appInfo = pkgInfo.applicationInfo
        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo?.minSdkVersion ?: 0 else 0
        val targetSdk = appInfo?.targetSdkVersion ?: 0
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode else pkgInfo.versionCode.toLong()

        val sigBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            val certs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            certs?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }

        val hasV1MetaInf = runCatching {
            ZipFile(apkFile).use { zip ->
                zip.entries().asSequence().any {
                    it.name.startsWith("META-INF/") &&
                        (it.name.endsWith(".RSA") || it.name.endsWith(".DSA") || it.name.endsWith(".EC"))
                }
            }
        }.getOrDefault(false)

        var subjectDn = "Não assinado"
        var sha256 = "-"
        var sha1 = "-"
        if (sigBytes != null) {
            runCatching {
                val cf = CertificateFactory.getInstance("X.509")
                val cert = cf.generateCertificate(ByteArrayInputStream(sigBytes)) as X509Certificate
                subjectDn = cert.subjectX500Principal.name
                sha256 = digestHex(cert.encoded, "SHA-256")
                sha1 = digestHex(cert.encoded, "SHA-1")
            }
        }

        val schemeSummary = when {
            sigBytes != null && hasV1MetaInf -> "Assinado (v1 JAR + v2/v3 APK Signature)"
            sigBytes != null -> "Assinado (APK Signature Scheme v2/v3)"
            hasV1MetaInf -> "Assinatura v1 parcial detectada"
            else -> "Não assinado (Unsigned)"
        }

        ApkInspectionResult(
            fileName = apkFile.name,
            fileSizeBytes = apkFile.length(),
            packageName = pkgInfo.packageName ?: "-",
            versionName = pkgInfo.versionName ?: "-",
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            isSigned = sigBytes != null || hasV1MetaInf,
            signingSchemeSummary = schemeSummary,
            certSubjectDn = subjectDn,
            certSha256 = sha256,
            certSha1 = sha1
        )
    }

    private fun digestHex(data: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(data)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    // Minimal pure-Kotlin ASN.1 DER X.509 v3 self-signed certificate encoder (SHA256withRSA)
    private fun buildSelfSignedX509Cert(
        keyPair: KeyPair,
        cn: String,
        org: String,
        country: String,
        notBefore: Date,
        notAfter: Date
    ): X509Certificate {
        val serial = BigInteger(64, java.security.SecureRandom()).abs().let {
            if (it == BigInteger.ZERO) BigInteger.ONE else it
        }
        val sigAlgId = derSeq(
            derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)), // sha256WithRSAEncryption
            byteArrayOf(0x05, 0x00) // NULL
        )
        val nameDer = derSeq(
            derSet(derSeq(derOid(intArrayOf(2, 5, 4, 6)), derPrintableString(country))),
            derSet(derSeq(derOid(intArrayOf(2, 5, 4, 10)), derUtf8String(org))),
            derSet(derSeq(derOid(intArrayOf(2, 5, 4, 3)), derUtf8String(cn)))
        )
        val validityDer = derSeq(derCertificateTime(notBefore), derCertificateTime(notAfter))
        val spkiDer = keyPair.public.encoded // already X.509 SubjectPublicKeyInfo DER

        val tbsCert = derSeq(
            derTagExplicit(0, derInteger(BigInteger.valueOf(2))), // v3
            derInteger(serial),
            sigAlgId,
            nameDer, // issuer
            validityDer,
            nameDer, // subject
            spkiDer
        )

        val signer: Signature = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private as PrivateKey)
        signer.update(tbsCert)
        val signatureBytes = signer.sign()

        val fullCertDer = derSeq(
            tbsCert,
            sigAlgId,
            derBitString(signatureBytes)
        )

        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(fullCertDer)) as X509Certificate
    }

    private fun derLength(len: Int): ByteArray {
        return if (len < 128) {
            byteArrayOf(len.toByte())
        } else {
            val bytes = mutableListOf<Byte>()
            var temp = len
            while (temp > 0) {
                bytes.add(0, (temp and 0xFF).toByte())
                temp = temp ushr 8
            }
            byteArrayOf((0x80 or bytes.size).toByte()) + bytes.toByteArray()
        }
    }

    private fun derTlv(tag: Int, value: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        out.write(derLength(value.size))
        out.write(value)
        return out.toByteArray()
    }

    private fun derSeq(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTlv(0x30, body.toByteArray())
    }

    private fun derSet(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTlv(0x31, body.toByteArray())
    }

    private fun derTagExplicit(tagNum: Int, content: ByteArray): ByteArray =
        derTlv(0xA0 or tagNum, content)

    private fun derInteger(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())

    private fun derBitString(bytes: ByteArray): ByteArray =
        derTlv(0x03, byteArrayOf(0x00) + bytes)

    private fun derUtf8String(text: String): ByteArray =
        derTlv(0x0C, text.toByteArray(Charsets.UTF_8))

    private fun derPrintableString(text: String): ByteArray =
        derTlv(0x13, text.toByteArray(Charsets.US_ASCII))

    /** RFC 5280: UTCTime is valid only through 2049; later certificate dates use GeneralizedTime. */
    private fun derCertificateTime(date: Date): ByteArray {
        val year = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            time = date
        }.get(Calendar.YEAR)
        return if (year in 1950..2049) derUtcTime(date) else derGeneralizedTime(date)
    }

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTlv(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derGeneralizedTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTlv(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val parts = mutableListOf<Int>()
            parts.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                parts.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            for (j in parts.indices.reversed()) {
                out.write(parts[j])
            }
        }
        return derTlv(0x06, out.toByteArray())
    }
}
