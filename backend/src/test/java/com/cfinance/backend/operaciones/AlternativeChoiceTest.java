package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Elección de la alternativa por defecto (documento v2.0, sección 11.4). */
class AlternativeChoiceTest {

    private static final List<String> CATALOG = List.of("A", "B", "C");

    @Test
    void theDefaultOfTheSettingsIsUsed() {
        assertEquals(Optional.of("B"), AlternativeChoice.defaultFor("X", "B", CATALOG));
    }

    @Test
    void ifItIsTheAssetItselfTheNextOneInTheCatalogIsUsed() {
        assertEquals(Optional.of("C"), AlternativeChoice.defaultFor("B", "B", CATALOG));
        assertEquals(Optional.of("B"), AlternativeChoice.defaultFor("A", "A", CATALOG));
    }

    @Test
    void theNextOneWrapsAroundTheEndOfTheCatalog() {
        assertEquals(Optional.of("A"), AlternativeChoice.defaultFor("C", "C", CATALOG));
    }

    @Test
    void withoutADefaultOrWithOneOutsideTheCatalogTheFirstOtherInstrumentIsUsed() {
        assertEquals(Optional.of("A"), AlternativeChoice.defaultFor("X", null, CATALOG));
        assertEquals(Optional.of("B"), AlternativeChoice.defaultFor("A", null, CATALOG));
        assertEquals(Optional.of("A"), AlternativeChoice.defaultFor("X", "Z", CATALOG));
        assertEquals(Optional.of("B"), AlternativeChoice.defaultFor("A", "Z", CATALOG));
    }

    @Test
    void ifTheCatalogHasNothingElseThereIsNoAlternative() {
        assertEquals(Optional.empty(), AlternativeChoice.defaultFor("A", null, List.of("A")));
        assertEquals(Optional.empty(), AlternativeChoice.defaultFor("A", "A", List.of("A")));
        assertEquals(Optional.empty(), AlternativeChoice.defaultFor("A", null, List.of()));
    }
}
