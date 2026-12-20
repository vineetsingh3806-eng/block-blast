package com.example.core.model

/**
 * Cell offset in piece-local coordinates.
 * x increases left-to-right; y increases bottom-to-top per specification §6.
 */
data class CellCoord(
  val x: Int,
  val y: Int,
)

/**
 * Logical color family identifier mapped to visual tokens in the UI layer.
 */
enum class BlockColorId {
  CYAN,
  CORAL,
  AMBER,
  EMERALD,
  VIOLET,
  BLUE,
  ORANGE,
}

/**
 * Fixed-orientation polyomino shape definition.
 */
data class PieceShape(
  val id: String,
  val boxWidth: Int,
  val boxHeight: Int,
  val cells: List<CellCoord>,
  val weight: Int,
) {
  init {
    require(boxWidth in 1..8) { "boxWidth must be in 1..8 for $id" }
    require(boxHeight in 1..8) { "boxHeight must be in 1..8 for $id" }
    require(cells.isNotEmpty()) { "cells must not be empty for $id" }
    require(cells.all { it.x in 0 until boxWidth && it.y in 0 until boxHeight }) {
      "All cells must lie inside ${boxWidth}x${boxHeight} bounding box for $id"
    }
  }
}

/**
 * A piece instance residing in one of the three tray slots.
 */
data class TrayPiece(
  val instanceId: Long,
  val shape: PieceShape,
  val colorId: BlockColorId,
  val isPlaced: Boolean = false,
)
