package com.example.core.rng

/**
 * Serializable snapshot of PCG32 internal state for deterministic save/restore.
 */
data class Pcg32State(
  val state: Long,
  val inc: Long,
)

/**
 * Deterministic PCG32 (PCG-XSH-RR 64->32) pseudorandom number generator.
 * Pure Kotlin with zero Android dependencies.
 */
class Pcg32 {

  private var state: ULong
  private var inc: ULong

  constructor(seed: ULong, sequence: ULong = DEFAULT_SEQUENCE) {
    state = 0uL
    inc = (sequence shl 1) or 1uL
    nextUInt()
    state += seed
    nextUInt()
  }

  private constructor(savedState: Pcg32State) {
    state = savedState.state.toULong()
    inc = savedState.inc.toULong() or 1uL
  }

  fun nextUInt(): UInt {
    val oldState = state
    state = oldState * MULTIPLIER + inc
    val xorshifted = (((oldState shr 18) xor oldState) shr 27).toUInt()
    val rot = (oldState shr 59).toInt()
    return (xorshifted shr rot) or (xorshifted shl ((-rot) and 31))
  }

  /**
   * Unbiased bounded integer in [0, bound).
   */
  fun nextInt(bound: Int): Int {
    require(bound > 0) { "bound must be positive, was $bound" }
    val uBound = bound.toUInt()
    val threshold = (0u - uBound) % uBound
    while (true) {
      val r = nextUInt()
      if (r >= threshold) {
        return (r % uBound).toInt()
      }
    }
  }

  fun snapshot(): Pcg32State = Pcg32State(state = state.toLong(), inc = inc.toLong())

  fun copy(): Pcg32 = Pcg32(snapshot())

  companion object {
    private const val MULTIPLIER: ULong = 6364136223846793005uL
    const val DEFAULT_SEQUENCE: ULong = 0xDA3E39CB94B95BDBuL

    fun fromState(snapshot: Pcg32State): Pcg32 = Pcg32(snapshot)
  }
}
