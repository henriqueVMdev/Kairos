package com.Kairos.Backend.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Transforma o texto da "faixa de faturamento" da planilha num número de referência (em reais),
// usado para ORDENAR as faixas e comparar clientes. O texto original continua salvo e é o que aparece na tela.
//
//   "Até 360 mil"              -> 180.000      (meio do intervalo 0 a 360 mil)
//   "360 mil a 4,8 milhões"    -> 2.580.000    (meio do intervalo)
//   "Acima de 4,8 milhões"     -> 7.200.000    (1,5 x o limite: estimativa)
//   "R$ 150.000" ou "150000"   -> 150.000      (valor exato)
//   "não informado"            -> null         (sem número)
//
// ponytail: heurística para o formato que ainda não conhecemos de verdade. Quando a planilha real
// chegar, ajustar as palavras-chave e os multiplicadores aqui (e o teste FaixaFaturamentoTest).
public final class FaixaFaturamento {

    private FaixaFaturamento() {}

    // Um número no formato brasileiro ou americano, seguido (opcionalmente) de uma unidade.
    // Grupo 1 = número ("4,8", "1.000.000"); grupo 2 = unidade ("mil", "milhões", "k", "mi"...).
    private static final Pattern NUMERO = Pattern.compile(
        "(\\d+(?:[.,]\\d+)*)\\s*(mil|k|milh(?:ão|ões|ao|oes)|mi|mm|m|bilh(?:ão|ões|ao|oes)|bi)?\\b",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static Double valorReferencia(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String t = texto.toLowerCase(Locale.ROOT);

        List<Double> numeros = new ArrayList<>();
        List<String> unidades = new ArrayList<>();
        Matcher m = NUMERO.matcher(t);
        while (m.find()) {
            Double n = paraNumero(m.group(1));
            if (n == null) continue;
            numeros.add(n);
            unidades.add(m.group(2));
        }
        if (numeros.isEmpty()) return null;

        // "1 a 5 milhões": o primeiro número herda a unidade do segundo.
        if (numeros.size() >= 2 && unidades.get(0) == null && unidades.get(1) != null) {
            unidades.set(0, unidades.get(1));
        }
        double a = numeros.get(0) * multiplicador(unidades.get(0));

        // (?U) = modo Unicode: sem ele, o \b do Java não reconhece "é" como letra e "até" nunca casa.
        boolean ate = t.matches("(?U).*\\b(até|ate|menos de|abaixo de|inferior a)\\b.*") || t.contains("<");
        boolean acima = t.matches("(?U).*\\b(acima de|mais de|maior que|superior a)\\b.*") || t.contains(">");

        if (numeros.size() >= 2) {
            double b = numeros.get(1) * multiplicador(unidades.get(1));
            return (a + b) / 2;          // intervalo: o meio
        }
        if (ate) return a / 2;           // de 0 até a: o meio
        if (acima) return a * 1.5;       // sem teto: estimativa acima do limite
        return a;                        // valor exato
    }

    private static double multiplicador(String unidade) {
        if (unidade == null) return 1;
        String u = unidade.toLowerCase(Locale.ROOT);
        if (u.equals("mil") || u.equals("k")) return 1_000;
        if (u.startsWith("bi")) return 1_000_000_000;
        return 1_000_000; // milhão, milhões, mi, mm, m
    }

    // "1.000.000" -> 1000000 ; "4,8" -> 4.8 ; "1.234,56" -> 1234.56 ; "4.8" -> 4.8
    private static Double paraNumero(String s) {
        String limpo;
        if (s.contains(",")) {
            limpo = s.replace(".", "").replace(",", ".");          // vírgula é o decimal
        } else if (s.matches("\\d{1,3}(\\.\\d{3})+")) {
            limpo = s.replace(".", "");                            // pontos separam milhar
        } else {
            limpo = s;                                             // "4.8" ou "150000"
        }
        try {
            return Double.parseDouble(limpo);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
