package com.aring.service;

import com.aring.model.InformeTablero;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class OrdenTablerosPorPiso {

    private static final Pattern NUMERO_PISO = Pattern.compile("[-+]?\\d+(?:[.,]\\d+)?");

    private OrdenTablerosPorPiso() { }

    static Comparator<InformeTablero> ascendente() {
        return Comparator.comparing((InformeTablero informe) -> numeroPiso(informe.getNivel()),
                        Comparator.nullsLast(BigDecimal::compareTo))
                .thenComparing(InformeTablero::getId, Comparator.nullsLast(Long::compareTo));
    }

    private static BigDecimal numeroPiso(String nivel) {
        if (nivel == null || nivel.isBlank()) return null;
        Matcher matcher = NUMERO_PISO.matcher(nivel.trim());
        if (!matcher.find()) return null;
        try {
            return new BigDecimal(matcher.group().replace(',', '.'));
        } catch (NumberFormatException ignorado) {
            return null;
        }
    }
}
