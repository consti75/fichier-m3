package io.github.consti75.fichierm3.transfer

/**
 * Whirlpool-Prüfsumme (ISO/IEC 10118-3), die 1fichier für jede Datei nennt. Android bringt dieses
 * Verfahren nicht mit. Umsetzung nach der öffentlichen Beschreibung von Barreto und Rijmen.
 */
internal class Whirlpool {
    private val hash = LongArray(8)
    private val block = LongArray(8)
    private val key = LongArray(8)
    private val state = LongArray(8)
    private val temp = LongArray(8)
    private val buffer = ByteArray(64)
    private var filled = 0
    private var length = 0L

    fun update(data: ByteArray, offset: Int, count: Int) {
        var from = offset
        var left = count
        length += count
        if (filled > 0) {
            val n = minOf(64 - filled, left)
            System.arraycopy(data, from, buffer, filled, n)
            filled += n; from += n; left -= n
            if (filled == 64) { compress(buffer, 0); filled = 0 }
        }
        while (left >= 64) { compress(data, from); from += 64; left -= 64 }
        if (left > 0) { System.arraycopy(data, from, buffer, 0, left); filled = left }
    }

    fun hex(): String {
        val bits = length * 8
        buffer[filled++] = 0x80.toByte()
        if (filled > 32) {
            buffer.fill(0, filled, 64)
            compress(buffer, 0)
            filled = 0
        }
        buffer.fill(0, filled, 64)
        for (i in 0..7) buffer[56 + i] = (bits ushr (56 - 8 * i)).toByte()
        compress(buffer, 0)
        val digits = "0123456789abcdef"
        return buildString(128) { for (w in hash) for (s in 60 downTo 0 step 4) append(digits[(w ushr s).toInt() and 15]) }
    }

    private fun compress(data: ByteArray, offset: Int) {
        for (i in 0..7) {
            var w = 0L
            for (j in 0..7) w = (w shl 8) or (data[offset + 8 * i + j].toLong() and 0xff)
            block[i] = w
            key[i] = hash[i]
            state[i] = w xor hash[i]
        }
        for (round in 0..9) {
            mix(key)
            temp[0] = temp[0] xor RC[round]
            System.arraycopy(temp, 0, key, 0, 8)
            mix(state)
            for (i in 0..7) state[i] = temp[i] xor key[i]
        }
        for (i in 0..7) hash[i] = hash[i] xor state[i] xor block[i]
    }

    private fun mix(s: LongArray) {
        val t = T
        for (i in 0..7) {
            temp[i] = t[(s[i] ushr 56).toInt()] xor
                t[256 + ((s[(i + 7) and 7] ushr 48).toInt() and 0xff)] xor
                t[512 + ((s[(i + 6) and 7] ushr 40).toInt() and 0xff)] xor
                t[768 + ((s[(i + 5) and 7] ushr 32).toInt() and 0xff)] xor
                t[1024 + ((s[(i + 4) and 7] ushr 24).toInt() and 0xff)] xor
                t[1280 + ((s[(i + 3) and 7] ushr 16).toInt() and 0xff)] xor
                t[1536 + ((s[(i + 2) and 7] ushr 8).toInt() and 0xff)] xor
                t[1792 + (s[(i + 1) and 7].toInt() and 0xff)]
        }
    }

    private companion object {
        /** Acht Tabellen zu je 256 Werten: S-Box und Verteilungs-Matrix zusammengefasst. */
        val T = LongArray(2048)
        val RC = LongArray(10)

        init {
            val e = intArrayOf(1, 11, 9, 12, 13, 6, 15, 3, 14, 8, 7, 4, 10, 2, 5, 0)
            val r = intArrayOf(7, 12, 11, 13, 14, 4, 9, 15, 6, 3, 8, 10, 2, 5, 1, 0)
            val inv = IntArray(16).also { a -> e.forEachIndexed { i, v -> a[v] = i } }
            val sbox = IntArray(256) { x ->
                val a = e[x shr 4]
                val b = inv[x and 15]
                val m = r[a xor b]
                (e[a xor m] shl 4) or inv[b xor m]
            }
            fun twice(v: Int) = (v shl 1).let { if (it > 0xff) it xor 0x11d else it }
            for (x in 0..255) {
                val v1 = sbox[x]
                val v2 = twice(v1)
                val v4 = twice(v2)
                val v8 = twice(v4)
                var w = 0L
                for (b in intArrayOf(v1, v1, v4, v1, v8, v4 xor v1, v2, v8 xor v1)) w = (w shl 8) or b.toLong()
                for (k in 0..7) T[256 * k + x] = java.lang.Long.rotateRight(w, 8 * k)
            }
            for (i in 0..9) {
                var w = 0L
                for (j in 0..7) w = (w shl 8) or sbox[8 * i + j].toLong()
                RC[i] = w
            }
        }
    }
}
