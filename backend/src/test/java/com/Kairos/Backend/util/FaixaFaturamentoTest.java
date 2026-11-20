package com.Kairos.Backend.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// Teste de unidade: roda só esta classe, sem subir o Spring nem o banco.
//   cd backend && ./mvnw test -Dtest=FaixaFaturamentoTest
class FaixaFaturamentoTest {

    @Test
    void faixasComunsViramValorDeReferencia() {
        assertEquals(180_000, FaixaFaturamento.valorReferencia("Até 360 mil"), 1);
        assertEquals(2_580_000, FaixaFaturamento.valorReferencia("360 mil a 4,8 milhões"), 1);
        assertEquals(7_200_000, FaixaFaturamento.valorReferencia("Acima de 4,8 milhões"), 1);
        assertEquals(3_000_000, FaixaFaturamento.valorReferencia("1 a 5 milhões"), 1);
    }

    @Test
    void valoresExatosEmVariosFormatos() {
        assertEquals(150_000, FaixaFaturamento.valorReferencia("R$ 150.000"), 1);
        assertEquals(150_000, FaixaFaturamento.valorReferencia("150000"), 1);
        assertEquals(1_234.56, FaixaFaturamento.valorReferencia("1.234,56"), 0.01);
        assertEquals(4_800_000, FaixaFaturamento.valorReferencia("4,8 mi"), 1);
        assertEquals(100_000, FaixaFaturamento.valorReferencia("100k"), 1);
    }

    @Test
    void semNumeroNaoTemReferencia() {
        assertNull(FaixaFaturamento.valorReferencia("não informado"));
        assertNull(FaixaFaturamento.valorReferencia("  "));
        assertNull(FaixaFaturamento.valorReferencia(null));
    }

    @Test
    void faixasEncadeadasFicamEmOrdem() {
        double ate = FaixaFaturamento.valorReferencia("Até 360 mil");
        double meio = FaixaFaturamento.valorReferencia("De 360 mil a 4,8 milhões");
        double acima = FaixaFaturamento.valorReferencia("Acima de 4,8 milhões");
        assertTrue(ate < meio && meio < acima);
    }
}
