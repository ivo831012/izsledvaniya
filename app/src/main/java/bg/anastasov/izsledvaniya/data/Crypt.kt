package bg.anastasov.izsledvaniya.data

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Резервното копие с парола: AES-256-GCM на части по 1 MB (за да не се държи целият файл в паметта),
 * ключ от паролата с PBKDF2. Всяка част носи номера си и дали е последна – размяна или отрязване се познава.
 */
object Crypt {
    class WrongPassword : IOException("Грешна парола")

    private val MAGIC = "IZSENC1\n".toByteArray()
    val headSize get() = MAGIC.size
    private const val ROUNDS = 210_000
    private const val CHUNK = 1 shl 20

    fun isOurs(head: ByteArray) = head.size >= MAGIC.size && MAGIC.indices.all { head[it] == MAGIC[it] }

    private fun key(pass: String, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pass.toCharArray(), salt, ROUNDS, 256)).encoded, "AES")

    private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, n: Int, last: Boolean): Cipher {
        val c = byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(128, prefix + c)); updateAAD(byteArrayOf(if (last) 1 else 0))
        }
    }

    fun encrypt(to: OutputStream, pass: String): OutputStream {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }; val prefix = ByteArray(8).also { rnd.nextBytes(it) }
        val k = key(pass, salt)
        val out = DataOutputStream(to)
        out.write(MAGIC); out.write(salt); out.write(prefix)
        return object : OutputStream() {
            private val buf = ByteArrayOutputStream(CHUNK)
            private var n = 0
            private var closed = false
            private fun flushChunk(last: Boolean) {
                val enc = cipher(Cipher.ENCRYPT_MODE, k, prefix, n++, last).doFinal(buf.toByteArray())
                out.writeByte(if (last) 1 else 0); out.writeInt(enc.size); out.write(enc); buf.reset()
            }
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                var o = off; var left = len
                while (left > 0) {
                    if (buf.size() == CHUNK) flushChunk(false)
                    val m = minOf(left, CHUNK - buf.size()); buf.write(b, o, m); o += m; left -= m
                }
            }
            override fun close() { if (closed) return; closed = true; flushChunk(true); out.close() }
        }
    }

    fun decrypt(from: InputStream, pass: String): InputStream {
        val inp = DataInputStream(from)
        val head = ByteArray(MAGIC.size).also { inp.readFully(it) }
        if (!isOurs(head)) throw IOException("Не е копие с парола")
        val salt = ByteArray(16).also { inp.readFully(it) }; val prefix = ByteArray(8).also { inp.readFully(it) }
        val k = key(pass, salt)
        return object : InputStream() {
            private var cur = ByteArray(0); private var pos = 0; private var n = 0; private var done = false
            private fun next(): Boolean {
                while (pos == cur.size) {
                    if (done) return false
                    try {
                        val last = inp.readByte().toInt() == 1
                        val size = inp.readInt()
                        if (size !in 16..(CHUNK + 16)) throw IOException("Копието е повредено")
                        val enc = ByteArray(size).also { inp.readFully(it) }
                        cur = try { cipher(Cipher.DECRYPT_MODE, k, prefix, n, last).doFinal(enc) } catch (e: java.security.GeneralSecurityException) {
                            if (n == 0) throw WrongPassword() else throw IOException("Копието е повредено")
                        }
                        pos = 0; n++; done = last
                    } catch (e: EOFException) { throw IOException("Копието не е цяло") }
                }
                return true
            }
            override fun read(): Int = if (!next()) -1 else cur[pos++].toInt() and 0xff
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (!next()) return -1
                val m = minOf(len, cur.size - pos); System.arraycopy(cur, pos, b, off, m); pos += m; return m
            }
            override fun close() = inp.close()
        }
    }
}
