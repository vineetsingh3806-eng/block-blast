package com.example.core

import com.example.core.rng.Pcg32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Pcg32Test {

  @Test
  fun sameSeedProducesIdenticalSequence() {
    val a = Pcg32(seed = 0x123456789ABCDEF0uL)
    val b = Pcg32(seed = 0x123456789ABCDEF0uL)
    repeat(100) {
      assertEquals(a.nextUInt(), b.nextUInt())
    }
  }

  @Test
  fun differentSeedsDiverge() {
    val a = Pcg32(seed = 1uL)
    val b = Pcg32(seed = 2uL)
    val seqA = List(10) { a.nextUInt() }
    val seqB = List(10) { b.nextUInt() }
    assertNotEquals(seqA, seqB)
  }

  @Test
  fun snapshotAndRestoreReproducesExactFutureSequence() {
    val original = Pcg32(seed = 42uL)
    repeat(17) { original.nextUInt() }
    val snapshot = original.snapshot()

    val restored = Pcg32.fromState(snapshot)
    repeat(50) {
      assertEquals(original.nextUInt(), restored.nextUInt())
      assertEquals(original.nextInt(10_000), restored.nextInt(10_000))
    }
  }

  @Test
  fun nextIntBoundIsStrictlyWithinRange() {
    val rng = Pcg32(seed = 777uL)
    repeat(500) {
      val v = rng.nextInt(37)
      assertTrue(v in 0 until 37)
    }
  }
}
