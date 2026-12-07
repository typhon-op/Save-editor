package com.typhon.peseditor.crypto

/**
 * MT19937 (Mersenne Twister) with init_by_array, matching mt19937ar.c used by the
 * PES save encrypter (public domain, Takuji Nishimura / Makoto Matsumoto).
 */
class Mt19937 {
    private val mt = IntArray(N)
    private var mti = N + 1

    private fun initGenrand(s: Int) {
        mt[0] = s
        mti = 1
        while (mti < N) {
            mt[mti] = 1812433253 * (mt[mti - 1] xor (mt[mti - 1] ushr 30)) + mti
            mti++
        }
    }

    fun initByArray(key: IntArray) {
        initGenrand(19650218)
        var i = 1
        var j = 0
        var k = if (N > key.size) N else key.size
        while (k > 0) {
            mt[i] = (mt[i] xor ((mt[i - 1] xor (mt[i - 1] ushr 30)) * 1664525)) + key[j] + j
            i++
            j++
            if (i >= N) {
                mt[0] = mt[N - 1]
                i = 1
            }
            if (j >= key.size) j = 0
            k--
        }
        k = N - 1
        while (k > 0) {
            mt[i] = (mt[i] xor ((mt[i - 1] xor (mt[i - 1] ushr 30)) * 1566083941)) - i
            i++
            if (i >= N) {
                mt[0] = mt[N - 1]
                i = 1
            }
            k--
        }
        mt[0] = 0x80000000.toInt()
    }

    fun nextInt32(): Int {
        var y: Int
        if (mti >= N) {
            if (mti == N + 1) initGenrand(5489)
            var kk = 0
            while (kk < N - M) {
                y = (mt[kk] and UPPER_MASK) or (mt[kk + 1] and LOWER_MASK)
                mt[kk] = mt[kk + M] xor (y ushr 1) xor if ((y and 1) != 0) MATRIX_A else 0
                kk++
            }
            while (kk < N - 1) {
                y = (mt[kk] and UPPER_MASK) or (mt[kk + 1] and LOWER_MASK)
                mt[kk] = mt[kk + (M - N)] xor (y ushr 1) xor if ((y and 1) != 0) MATRIX_A else 0
                kk++
            }
            y = (mt[N - 1] and UPPER_MASK) or (mt[0] and LOWER_MASK)
            mt[N - 1] = mt[M - 1] xor (y ushr 1) xor if ((y and 1) != 0) MATRIX_A else 0
            mti = 0
        }
        y = mt[mti++]
        y = y xor (y ushr 11)
        y = y xor ((y shl 7) and 0x9d2c5680.toInt())
        y = y xor ((y shl 15) and 0xefc60000.toInt())
        y = y xor (y ushr 18)
        return y
    }

    companion object {
        private const val N = 624
        private const val M = 397
        private const val MATRIX_A = 0x9908b0df.toInt()
        private const val UPPER_MASK = 0x80000000.toInt()
        private const val LOWER_MASK = 0x7fffffff
    }
}
