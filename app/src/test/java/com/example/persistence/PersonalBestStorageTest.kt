package com.example.persistence

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PersonalBestStorageTest {

  @Test
  fun saveAndLoad64BitPersonalBestPersistsAcrossInstances() {
    val dir = createTempDirectory("pb_test").toFile()
    try {
      val firstStore = FilePersonalBestStorage(dir)
      assertEquals(0L, firstStore.loadPersonalBest())

      val large64BitScore = 5_000_000_123L
      firstStore.savePersonalBest(large64BitScore)

      val secondStore = FilePersonalBestStorage(dir)
      assertEquals(large64BitScore, secondStore.loadPersonalBest())
      assertFalse(File(dir, "${FilePersonalBestStorage.FILE_NAME}.tmp").exists())
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun corruptedPersonalBestFileFallsBackToZeroSafely() {
    val dir = createTempDirectory("pb_corrupt").toFile()
    try {
      File(dir, FilePersonalBestStorage.FILE_NAME).writeText("{corrupted-json")
      val store = FilePersonalBestStorage(dir)
      assertEquals(0L, store.loadPersonalBest())
    } finally {
      dir.deleteRecursively()
    }
  }
}
