package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.MonsterDesign
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MonsterForgeTest {
    private fun forged(def: SpeciesDef) = WildMonster(
        id = "t-" + def.name, species = def.name, element = def.element,
        maxHp = 30, attack = 5, bodyType = def.body.name,
        designSeed = "forge-v1"
    )

    @Test fun everySpeciesRendersOriginalArt() {
        for (def in SpeciesCatalog.all) {
            val s = MonsterDesign.sprite(forged(def))
            val opaque = s.pixels().count { (it ushr 24) != 0 }
            assertTrue(opaque > 300, def.name + " too empty: " + opaque)
        }
    }

    @Test fun forgeIsDeterministicPerSpecies() {
        val def = SpeciesCatalog.all.first()
        val a = MonsterDesign.sprite(forged(def)).pixels()
        val b = MonsterDesign.sprite(forged(def)).pixels()
        assertTrue(a.contentEquals(b))
    }

    @Test fun speciesLookDifferentFromEachOther() {
        val sprites = SpeciesCatalog.all.map {
            MonsterDesign.sprite(forged(it)).pixels()
        }
        var distinctPairs = 0; var pairs = 0
        for (i in sprites.indices) for (j in i + 1 until sprites.size) {
            pairs++
            val diff = sprites[i].indices.count {
                sprites[i][it] != sprites[j][it]
            }
            if (diff > 200) distinctPairs++
        }
        // At least 90% of species pairs must differ substantially.
        assertTrue(distinctPairs * 10 >= pairs * 9,
            "distinct " + distinctPairs + "/" + pairs)
        assertEquals(50, sprites.size)
    }
}
