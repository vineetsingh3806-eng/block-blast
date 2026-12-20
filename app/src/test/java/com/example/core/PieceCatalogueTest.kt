package com.example.core

import com.example.core.catalogue.PieceCatalogue
import com.example.core.model.CellCoord
import com.example.core.rng.Pcg32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PieceCatalogueTest {

  private data class ExpectedSpec(
    val id: String,
    val boxW: Int,
    val boxH: Int,
    val cellCount: Int,
    val coords: List<Pair<Int, Int>>,
    val weight: Int,
  )

  private val expectedCatalogue =
    listOf(
      ExpectedSpec("MONO_1x1", 1, 1, 1, listOf(0 to 0), 250),
      ExpectedSpec("DOMINO_H", 2, 1, 2, listOf(0 to 0, 1 to 0), 450),
      ExpectedSpec("DOMINO_V", 1, 2, 2, listOf(0 to 0, 0 to 1), 450),
      ExpectedSpec("TROM_I_H", 3, 1, 3, listOf(0 to 0, 1 to 0, 2 to 0), 400),
      ExpectedSpec("TROM_I_V", 1, 3, 3, listOf(0 to 0, 0 to 1, 0 to 2), 400),
      ExpectedSpec("TROM_L_BL", 2, 2, 3, listOf(0 to 0, 0 to 1, 1 to 0), 350),
      ExpectedSpec("TROM_L_BR", 2, 2, 3, listOf(0 to 0, 1 to 0, 1 to 1), 350),
      ExpectedSpec("TROM_L_TL", 2, 2, 3, listOf(0 to 0, 0 to 1, 1 to 1), 350),
      ExpectedSpec("TROM_L_TR", 2, 2, 3, listOf(1 to 0, 0 to 1, 1 to 1), 350),
      ExpectedSpec("TETRO_I_H", 4, 1, 4, listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0), 300),
      ExpectedSpec("TETRO_I_V", 1, 4, 4, listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3), 300),
      ExpectedSpec("TETRO_O_2x2", 2, 2, 4, listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1), 450),
      ExpectedSpec("TETRO_T_UP", 3, 2, 4, listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1), 250),
      ExpectedSpec("TETRO_T_DN", 3, 2, 4, listOf(1 to 0, 0 to 1, 1 to 1, 2 to 1), 250),
      ExpectedSpec("TETRO_T_R", 2, 3, 4, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1), 250),
      ExpectedSpec("TETRO_T_L", 2, 3, 4, listOf(1 to 0, 1 to 1, 1 to 2, 0 to 1), 250),
      ExpectedSpec("TETRO_L_0", 2, 3, 4, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0), 250),
      ExpectedSpec("TETRO_L_90", 3, 2, 4, listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), 250),
      ExpectedSpec("TETRO_L_180", 2, 3, 4, listOf(0 to 2, 1 to 0, 1 to 1, 1 to 2), 250),
      ExpectedSpec("TETRO_L_270", 3, 2, 4, listOf(0 to 0, 0 to 1, 1 to 1, 2 to 1), 250),
      ExpectedSpec("TETRO_J_0", 2, 3, 4, listOf(0 to 0, 1 to 0, 1 to 1, 1 to 2), 250),
      ExpectedSpec("TETRO_J_90", 3, 2, 4, listOf(0 to 0, 0 to 1, 1 to 0, 2 to 0), 250),
      ExpectedSpec("TETRO_J_180", 2, 3, 4, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2), 250),
      ExpectedSpec("TETRO_J_270", 3, 2, 4, listOf(0 to 1, 1 to 1, 2 to 0, 2 to 1), 250),
      ExpectedSpec("TETRO_S_H", 3, 2, 4, listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1), 225),
      ExpectedSpec("TETRO_S_V", 2, 3, 4, listOf(1 to 0, 0 to 1, 1 to 1, 0 to 2), 225),
      ExpectedSpec("TETRO_Z_H", 3, 2, 4, listOf(1 to 0, 2 to 0, 0 to 1, 1 to 1), 225),
      ExpectedSpec("TETRO_Z_V", 2, 3, 4, listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2), 225),
      ExpectedSpec("PENTO_I_H", 5, 1, 5, listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0), 150),
      ExpectedSpec("PENTO_I_V", 1, 5, 5, listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4), 150),
      ExpectedSpec("PENTO_L_BL", 3, 3, 5, listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 0 to 2), 175),
      ExpectedSpec("PENTO_L_BR", 3, 3, 5, listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2), 175),
      ExpectedSpec("PENTO_L_TL", 3, 3, 5, listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2, 2 to 2), 175),
      ExpectedSpec("PENTO_L_TR", 3, 3, 5, listOf(2 to 0, 2 to 1, 0 to 2, 1 to 2, 2 to 2), 175),
      ExpectedSpec("RECT_3x2", 3, 2, 6, listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 1 to 1, 2 to 1), 200),
      ExpectedSpec("RECT_2x3", 2, 3, 6, listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2, 1 to 2), 200),
      ExpectedSpec(
        "SQUARE_3x3",
        3,
        3,
        9,
        listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 1 to 1, 2 to 1, 0 to 2, 1 to 2, 2 to 2),
        300,
      ),
    )

  @Test
  fun catalogueHasExact37EntriesMatchingSpecCoordinatesAndWeights() {
    assertEquals(37, PieceCatalogue.pieces.size)
    assertEquals(37, expectedCatalogue.size)
    assertEquals(10_000, PieceCatalogue.totalWeight)

    val uniqueIds = PieceCatalogue.pieces.map { it.id }.toSet()
    assertEquals(37, uniqueIds.size)

    expectedCatalogue.forEachIndexed { index, spec ->
      val actual = PieceCatalogue.pieces[index]
      assertEquals("Index $index id", spec.id, actual.id)
      assertEquals("${spec.id} boxWidth", spec.boxW, actual.boxWidth)
      assertEquals("${spec.id} boxHeight", spec.boxH, actual.boxHeight)
      assertEquals("${spec.id} cell count", spec.cellCount, actual.cells.size)
      assertEquals(
        "${spec.id} coordinates",
        spec.coords.map { (x, y) -> CellCoord(x, y) },
        actual.cells,
      )
      assertEquals("${spec.id} weight", spec.weight, actual.weight)
      assertNotNull(PieceCatalogue.findById(spec.id))
    }
  }

  @Test
  fun weightSubtotalsByCellCountMatchSpecification() {
    val bySize = PieceCatalogue.pieces.groupBy { it.cells.size }.mapValues { (_, list) -> list.sumOf { it.weight } }
    assertEquals(250, bySize[1])
    assertEquals(900, bySize[2])
    assertEquals(2200, bySize[3])
    assertEquals(4950, bySize[4])
    assertEquals(1000, bySize[5])
    assertEquals(400, bySize[6])
    assertEquals(300, bySize[9])
  }

  @Test
  fun weightedPickProducesAll37ShapesDeterministically() {
    val prng = Pcg32(seed = 987654321uL)
    val seen = mutableSetOf<String>()
    repeat(2000) {
      val picked = PieceCatalogue.weightedPick(prng)
      seen.add(picked.id)
    }
    assertTrue("Expected all 37 shapes in 2000 weighted draws, got ${seen.size}", seen.size == 37)
  }
}
