package com.Kairos.Backend.util;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

// Números e datas escritos como o brasileiro lê, para textos montados no backend (briefing do cliente).
public final class Formatos {

    private static final Locale BRASIL = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Formatos() {}

    // 12000 -> "R$ 12.000"
    public static String moeda(double valor) {
        NumberFormat f = NumberFormat.getCurrencyInstance(BRASIL);
        f.setMaximumFractionDigits(0);
        return f.format(valor).replace(' ', ' ');
    }

    // 215000 -> "R$ 215 mil" ; 1450000 -> "R$ 1,5 milhão"
    public static String moedaCurta(double valor) {
        if (valor >= 1_000_000) {
            double mi = Math.round(valor / 100_000) / 10.0;
            String n = NumberFormat.getNumberInstance(BRASIL).format(mi);
            return "R$ " + n + (mi < 2 ? " milhão" : " milhões");
        }
        if (valor >= 1_000) {
            return "R$ " + NumberFormat.getNumberInstance(BRASIL).format(Math.round(valor / 1_000)) + " mil";
        }
        return moeda(valor);
    }

    public static String data(LocalDate data) {
        return data == null ? "" : data.format(DATA);
    }
}
