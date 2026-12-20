package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.core.model.BlockColorId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OklabAndProgressionTest {

  @Test
  fun oklabRoundTripMatchesWithinTolerance() {
    val samples =
      listOf(
        Color.Black,
        Color.White,
        Color(0xFF314C8D), // Blue top
        Color(0xFF242A55), // Blue bottom
        Color(0xFFB77D38), // Wood mid
        Color(0xFFE8735A), // Sunset warm
        Color(0xFF0A1024), // Night deep
        Color(0xFFD4A238), // Royal gold
        Color(0xFFD6342F), // Red block
        Color(0xFF2EAE3C), // Green block
      )
    for (c in samples) {
      val rt = OklabColor.roundTrip(c)
      assertTrue(
        "Round-trip drifted for $c -> $rt",
        OklabColor.nearlyEqual(c, rt, epsilon = 0.005f),
      )
    }
  }

  @Test
  fun lerpOklabEndpointsAndMidpointLightnessStaySmooth() {
    val a = Color(0xFF2A4A9E) // Rich blue
    val b = Color(0xFFC47A2C) // Warm honey wood

    assertTrue(OklabColor.nearlyEqual(a, OklabColor.lerpOklab(a, b, 0f), epsilon = 0.001f))
    assertTrue(OklabColor.nearlyEqual(b, OklabColor.lerpOklab(a, b, 1f), epsilon = 0.001f))

    val la = OklabColor.lightness(a)
    val lb = OklabColor.lightness(b)
    val mid = OklabColor.lerpOklab(a, b, 0.5f)
    val lm = OklabColor.lightness(mid)

    val minL = minOf(la, lb)
    val maxL = maxOf(la, lb)
    assertTrue("Midpoint lightness $lm should be strictly between $minL and $maxL", lm > minL && lm < maxL)
    assertEquals((la + lb) * 0.5f, lm, 0.015f)
  }

  @Test
  fun blendZoneFractionAndSmoothstepAreExactAcrossAllSpans() {
    // Thresholds must be strictly increasing across all 6 stages
    val thresholds = ThemeProgression.KEYFRAMES.map { it.thresholdScore }
    assertEquals(listOf(0L, 500L, 1500L, 3000L, 5000L, 8000L), thresholds)
    for (i in 1 until thresholds.size) {
      assertTrue("Threshold $i must exceed ${thresholds[i - 1]}", thresholds[i] > thresholds[i - 1])
    }

    // Span 1: Blue (0) -> Wood (500), blend starts at 325 (65% of 500)
    assertEquals(0f, ThemeProgression.compute(0L).blendFactor, 0.0001f)
    assertEquals(0f, ThemeProgression.compute(325L).blendFactor, 0.0001f)
    assertTrue(ThemeProgression.compute(350L).blendFactor > 0f)
    assertEquals(0.5f, ThemeProgression.computeForFloat(412.5f).blendFactor, 0.001f)
    assertTrue(ThemeProgression.compute(499L).blendFactor > 0.99f)
    assertEquals(GameTheme.WOOD, ThemeProgression.compute(500L).fromTheme)
    assertEquals(0f, ThemeProgression.compute(500L).blendFactor, 0.0001f)

    // Span 2: Wood (500) -> Stone (1500), blend starts at 1150
    assertEquals(0f, ThemeProgression.compute(1150L).blendFactor, 0.0001f)
    assertTrue(ThemeProgression.compute(1250L).blendFactor > 0f)
    assertTrue(ThemeProgression.compute(1499L).blendFactor > 0.99f)
    assertEquals(GameTheme.STONE, ThemeProgression.compute(1500L).fromTheme)
    assertEquals(0f, ThemeProgression.compute(1500L).blendFactor, 0.0001f)

    // Span 3: Stone (1500) -> Sunset (3000), blend starts at 2475
    assertEquals(0f, ThemeProgression.compute(2475L).blendFactor, 0.0001f)
    assertTrue(ThemeProgression.compute(2600L).blendFactor > 0f)
    assertTrue(ThemeProgression.compute(2999L).blendFactor > 0.99f)
    assertEquals(GameTheme.SUNSET, ThemeProgression.compute(3000L).fromTheme)
    assertEquals(0f, ThemeProgression.compute(3000L).blendFactor, 0.0001f)

    // Span 4: Sunset (3000) -> Night (5000), blend starts at 4300
    assertEquals(0f, ThemeProgression.compute(4300L).blendFactor, 0.0001f)
    assertTrue(ThemeProgression.compute(4650L).blendFactor > 0f)
    assertTrue(ThemeProgression.compute(4999L).blendFactor > 0.99f)
    assertEquals(GameTheme.NIGHT, ThemeProgression.compute(5000L).fromTheme)
    assertEquals(0f, ThemeProgression.compute(5000L).blendFactor, 0.0001f)

    // Span 5: Night (5000) -> Royal (8000), blend starts at 6950
    assertEquals(0f, ThemeProgression.compute(6950L).blendFactor, 0.0001f)
    assertTrue(ThemeProgression.compute(7475L).blendFactor > 0f)
    assertTrue(ThemeProgression.compute(7999L).blendFactor > 0.99f)
    assertEquals(GameTheme.ROYAL, ThemeProgression.compute(8000L).fromTheme)
    assertEquals(0f, ThemeProgression.compute(8000L).blendFactor, 0.0001f)

    // Background, rim, grid & boardInner continuity across every threshold boundary
    for (threshold in thresholds.drop(1)) {
      val before = ThemeProgression.resolveBlendedTokens((threshold - 1).toFloat(), true, false, BlockSkin.CLASSIC, null).first
      val at = ThemeProgression.resolveBlendedTokens(threshold.toFloat(), true, false, BlockSkin.CLASSIC, null).first
      assertTrue(
        "Background top jumped across threshold=$threshold",
        OklabColor.distance(before.backgroundTop, at.backgroundTop) < 0.01f,
      )
      assertTrue(
        "Background mid jumped across threshold=$threshold",
        OklabColor.distance(before.backgroundMid, at.backgroundMid) < 0.01f,
      )
      assertTrue(
        "Background bottom jumped across threshold=$threshold",
        OklabColor.distance(before.backgroundBottom, at.backgroundBottom) < 0.01f,
      )
      assertTrue(
        "boardInner jumped across threshold=$threshold",
        OklabColor.distance(before.boardInner, at.boardInner) < 0.01f,
      )
      assertTrue(
        "boardRimTop jumped across threshold=$threshold",
        OklabColor.distance(before.boardRimTop, at.boardRimTop) < 0.01f,
      )
      assertTrue(
        "boardRimHighlight jumped across threshold=$threshold",
        OklabColor.distance(before.boardRimHighlight, at.boardRimHighlight) < 0.01f,
      )
      assertTrue(
        "gridLineColor jumped across threshold=$threshold",
        OklabColor.distance(before.gridLineColor, at.gridLineColor) < 0.01f,
      )
    }

    // Smoothstep ease-in-out non-linearity
    assertTrue(ThemeProgression.smoothstep(0.25f) < 0.25f)
    assertEquals(0.5f, ThemeProgression.smoothstep(0.5f), 0.0001f)
    assertTrue(ThemeProgression.smoothstep(0.75f) > 0.75f)
  }

  @Test
  fun manualLockHighContrastAndStoneOverrideBehaveSafely() {
    val (hcTokens, hcState) =
      ThemeProgression.resolveBlendedTokens(
        score = 450f, // mid Blue->Wood blend
        darkTheme = true,
        highContrast = true,
        skin = BlockSkin.CLASSIC,
        manualThemeOrNull = null,
      )
    assertTrue(hcTokens.isHighContrast)
    assertEquals(0f, hcState.blendFactor, 0.0001f)

    val (manualTokens, manualState) =
      ThemeProgression.resolveBlendedTokens(
        score = 1350f, // mid Wood->Stone blend
        darkTheme = true,
        highContrast = false,
        skin = BlockSkin.JEWEL,
        manualThemeOrNull = GameTheme.NIGHT,
      )
    assertEquals(0f, manualState.blendFactor, 0.0001f)
    assertEquals(GameTheme.NIGHT, manualState.fromTheme)
    assertEquals(GameTheme.NIGHT, manualState.toTheme)
    assertEquals(BlockSkin.JEWEL.id, manualTokens.skinId)

    // Stone overrides block colours even when a non-classic BlockSkin is selected
    val (stoneTokens, stoneState) =
      ThemeProgression.resolveBlendedTokens(
        score = 200f,
        darkTheme = true,
        highContrast = false,
        skin = BlockSkin.JEWEL,
        manualThemeOrNull = GameTheme.STONE,
      )
    assertTrue(stoneTokens.isStoneTheme)
    assertEquals("stone", stoneTokens.skinId)
    assertEquals(GameTheme.STONE, stoneState.fromTheme)
    val firstStoneStyle = stoneTokens.styleFor(BlockColorId.entries.first())
    for (colorId in BlockColorId.entries) {
      assertEquals(StoneBlockStyles[colorId], stoneTokens.styleFor(colorId))
      assertEquals(firstStoneStyle, stoneTokens.styleFor(colorId))
    }

    // All existing & new theme IDs load cleanly; unknown/null IDs fall back safely to BLUE
    assertEquals(GameTheme.BLUE, GameTheme.fromId("blue"))
    assertEquals(GameTheme.WOOD, GameTheme.fromId("wood"))
    assertEquals(GameTheme.STONE, GameTheme.fromId("stone"))
    assertEquals(GameTheme.SUNSET, GameTheme.fromId("sunset"))
    assertEquals(GameTheme.NIGHT, GameTheme.fromId("night"))
    assertEquals(GameTheme.ROYAL, GameTheme.fromId("royal"))
    assertEquals(GameTheme.BLUE, GameTheme.fromId("unknown_theme_id"))
    assertEquals(GameTheme.BLUE, GameTheme.fromId(null))

    assertEquals(GameTheme.BLUE, GameTheme.fromManualIdOrNull("blue"))
    assertEquals(GameTheme.WOOD, GameTheme.fromManualIdOrNull("wood"))
    assertEquals(GameTheme.STONE, GameTheme.fromManualIdOrNull("stone"))
    assertEquals(GameTheme.SUNSET, GameTheme.fromManualIdOrNull("sunset"))
    assertEquals(GameTheme.NIGHT, GameTheme.fromManualIdOrNull("night"))
    assertEquals(GameTheme.ROYAL, GameTheme.fromManualIdOrNull("royal"))
    assertEquals(null, GameTheme.fromManualIdOrNull("auto"))
    assertEquals(null, GameTheme.fromManualIdOrNull("unknown_theme_id"))
    assertEquals(null, GameTheme.fromManualIdOrNull(null))
  }

  @Test
  fun withinStageEvolutionChangesSubtleMaterialTokensMonotonically() {
    // Blue bottom darker at p=1
    val blueStart = ThemeProgression.resolveBlendedTokens(0f, true, false, BlockSkin.CLASSIC, null).first
    val blueMid = ThemeProgression.resolveBlendedTokens(320f, true, false, BlockSkin.CLASSIC, null).first
    assertTrue(
      "Blue bottom should deepen as score rises",
      OklabColor.lightness(blueMid.backgroundBottom) < OklabColor.lightness(blueStart.backgroundBottom),
    )

    // Wood grain base factor rises 0.03 -> ~0.07 (drawn alpha scaled to max 0.12)
    val woodStart = ThemeProgression.compute(500L)
    val woodLater = ThemeProgression.compute(1150L)
    assertEquals(0.03f, woodStart.woodGrainOpacity, 0.002f)
    assertTrue(woodLater.woodGrainOpacity > woodStart.woodGrainOpacity)

    // Stone rim highlight polishes subtly across 1500..2475
    val stoneStart = ThemeProgression.resolveBlendedTokens(1500f, true, false, BlockSkin.CLASSIC, null).first
    val stoneMid = ThemeProgression.resolveBlendedTokens(2400f, true, false, BlockSkin.CLASSIC, null).first
    assertTrue(
      "Stone rim highlight should polish slightly across stage",
      OklabColor.lightness(stoneMid.boardRimHighlight) > OklabColor.lightness(stoneStart.boardRimHighlight),
    )
    assertEquals(1f, ThemeProgression.compute(1500L).stoneLayerAlpha, 0.001f)
    assertTrue(ThemeProgression.compute(2700L).stoneLayerAlpha in 0.01f..0.99f)

    // Score gem appears at 450 in Blue stage, always visible from Wood (500+), tiers at 700 & 1500
    assertEquals(450L, Motion.SCORE_GEM_TIER1_THRESHOLD)
    assertEquals(700L, Motion.SCORE_GEM_TIER2_THRESHOLD)
    assertEquals(1500L, Motion.SCORE_GEM_TIER3_THRESHOLD)
    assertTrue(185L < Motion.SCORE_GEM_TIER1_THRESHOLD)
    assertTrue(500L >= Motion.SCORE_GEM_TIER1_THRESHOLD)

    // Sunset horizon mid-stop rises (smaller Y)
    val sunsetStart = ThemeProgression.compute(3000L)
    val sunsetLater = ThemeProgression.compute(4300L)
    assertTrue(sunsetLater.sunsetHorizonMidY < sunsetStart.sunsetHorizonMidY)

    // Night stars rise 20 -> ~60
    val nightStart = ThemeProgression.compute(5000L)
    val nightLater = ThemeProgression.compute(6950L)
    assertEquals(20, nightStart.nightStarCount)
    assertTrue(nightLater.nightStarCount > nightStart.nightStarCount)
    assertTrue(nightLater.nightGemGlowBoost > nightStart.nightGemGlowBoost)

    // Royal shimmer & vignette deepen from 8000 -> 11500
    val royalStart = ThemeProgression.compute(8000L)
    val royalEnd = ThemeProgression.compute(11500L)
    assertTrue(royalEnd.royalShimmerStrength > royalStart.royalShimmerStrength)
    assertTrue(royalEnd.royalVignetteAlpha > royalStart.royalVignetteAlpha)
  }

  @Test
  fun readabilityAndBlockDistinguishabilityHoldAcrossFullRange() {
    val classicStyles = resolveVisualTokens(darkTheme = true, highContrast = false, skin = BlockSkin.CLASSIC).blockStyles
    var checked = 0
    for (score in 0L..20000L step 250L) {
      val (tokens, _) =
        ThemeProgression.resolveBlendedTokens(
          score = score.toFloat(),
          darkTheme = true,
          highContrast = false,
          skin = BlockSkin.CLASSIC,
          manualThemeOrNull = null,
        )
      val isStoneRange = score in Motion.STAGE_3_STONE_THRESHOLD until Motion.STAGE_4_SUNSET_THRESHOLD
      val expectedSkinId = if (isStoneRange) "stone" else BlockSkin.CLASSIC.id
      val expectedStyles = if (isStoneRange) StoneBlockStyles else classicStyles
      assertEquals("Unexpected skinId at score=$score", expectedSkinId, tokens.skinId)
      for (colorId in BlockColorId.entries) {
        assertEquals(expectedStyles[colorId], tokens.blockStyles[colorId])
        val base = tokens.styleFor(colorId).fill
        val dist = OklabColor.distance(base, tokens.boardInner)
        assertTrue(
          "Block $colorId too close to boardInner at score=$score (dist=$dist)",
          dist >= 0.14f,
        )
      }

      val (tierTop, _) = scoreTierGradientColors(score)
      val readability =
        ThemeProgression.enforceReadability(
          tokens = tokens,
          scoreForeground = tierTop,
          bestForeground = tokens.bestScoreTop,
        )
      assertTrue(
        "Score contrast ${readability.effectiveScoreContrast} < 4.5 at score=$score",
        readability.effectiveScoreContrast >= 4.5f,
      )
      assertTrue(
        "BEST contrast ${readability.effectiveBestContrast} < 4.5 at score=$score",
        readability.effectiveBestContrast >= 4.5f,
      )
      assertFalse(readability.scoreOutlineWidthPx <= 0f)

      // Also verify locked STONE readability guard across every score 0..20000 step 250
      val (stoneTokens, _) =
        ThemeProgression.resolveBlendedTokens(
          score = score.toFloat(),
          darkTheme = true,
          highContrast = false,
          skin = BlockSkin.CLASSIC,
          manualThemeOrNull = GameTheme.STONE,
        )
      val stoneReadability =
        ThemeProgression.enforceReadability(
          tokens = stoneTokens,
          scoreForeground = tierTop,
          bestForeground = stoneTokens.bestScoreTop,
        )
      assertTrue(
        "Stone score contrast ${stoneReadability.effectiveScoreContrast} < 4.5 at score=$score",
        stoneReadability.effectiveScoreContrast >= 4.5f,
      )
      assertTrue(
        "Stone BEST contrast ${stoneReadability.effectiveBestContrast} < 4.5 at score=$score",
        stoneReadability.effectiveBestContrast >= 4.5f,
      )
      checked += 1
    }
    assertEquals(81, checked)
  }
}
