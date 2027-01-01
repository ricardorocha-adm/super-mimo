package com.supermimo.app;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Responde na hora perguntas sobre data, hora e fuso horario,
 * sem depender da IA. Assim o MiMo nunca erra o dia nem o horario,
 * e se ajusta sozinho quando o usuario viaja para outro pais.
 */
public class TimeHelper {

    private static final Locale PT_BR = new Locale("pt", "BR");

    /** Tipos de pergunta que sabemos responder com exatidao. */
    public enum Tipo { NENHUM, DATA, HORA, FUSO, DATA_E_HORA }

    /** Descobre se a pergunta e sobre data, hora ou fuso horario. */
    public static Tipo identificar(String pergunta) {
        if (pergunta == null) {
            return Tipo.NENHUM;
        }

        String t = normalizar(pergunta);
        if (t.isEmpty() || t.length() > 120) {
            return Tipo.NENHUM;
        }

        // Se a pergunta fala de agenda, o assunto e outro: deixamos com a IA.
        if (contemAlgum(t, "agenda", "compromisso", "reuniao", "voo", "voos",
                "evento", "calendario", "horario do voo", "minha consulta")) {
            return Tipo.NENHUM;
        }

        boolean querFuso = contemAlgum(t, "fuso", "timezone", "gmt", "utc");

        boolean querData = contemAlgum(t,
                "que dia e hoje", "que dia hoje", "dia e hoje",
                "que dia da semana", "dia da semana",
                "qual a data", "que data e hoje", "data de hoje", "data de agora",
                "em que dia estamos", "que dia estamos", "data de hoje");

        boolean querHora = contemAlgum(t,
                "que horas sao", "que horas e", "que horas",
                "horas sao", "hora atual", "qual a hora", "que hora e",
                "me diz a hora", "horario atual", "que horario e agora",
                "horario de agora", "que horas seriam");

        if (querFuso) {
            return Tipo.FUSO;
        }
        if (querData && querHora) {
            return Tipo.DATA_E_HORA;
        }
        if (querData) {
            return Tipo.DATA;
        }
        if (querHora) {
            return Tipo.HORA;
        }
        return Tipo.NENHUM;
    }

    /** Monta a resposta exata, pronta para aparecer na conversa. */
    public static String responder(Tipo tipo, String nomeUsuario) {
        if (tipo == null) {
            return "";
        }
        switch (tipo) {
            case DATA:
                return "Hoje é " + dataCompleta() + ".";
            case HORA:
                return "Agora são " + horaAtual() + ", no horário do seu celular.";
            case DATA_E_HORA:
                return "Hoje é " + dataCompleta() + ", e agora são " + horaAtual() + ".";
            case FUSO:
                return fusoDetalhado();
            default:
                return "";
        }
    }

    /** Data completa por extenso, sempre do aparelho. */
    public static String dataCompleta() {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", PT_BR);
            return fmt.format(new Date());
        } catch (Exception e) {
            return "";
        }
    }

    /** Hora atual do aparelho, com o fuso entre parenteses. */
    public static String horaAtual() {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", PT_BR);
            String hora = fmt.format(new Date());
            String curto = fusoCurto();
            return curto.isEmpty() ? hora : hora + " (" + curto + ")";
        } catch (Exception e) {
            return "";
        }
    }

    /** Explica o fuso horario em que o celular esta agora. */
    public static String fusoDetalhado() {
        try {
            TimeZone tz = TimeZone.getDefault();
            String id = tz.getID();
            String curto = fusoCurto();
            String hora = new SimpleDateFormat("HH:mm", PT_BR).format(new Date());

            StringBuilder sb = new StringBuilder();
            sb.append("Seu celular está no fuso ").append(id);
            if (!curto.isEmpty()) {
                sb.append(" (").append(curto).append(")");
            }
            sb.append(", e agora são ").append(hora).append(" por aí.\n\n");
            sb.append("Se você viajar e o aparelho ajustar o fuso sozinho, eu acompanho ")
              .append("automaticamente: minha data e minha hora sempre seguem o seu celular.");
            return sb.toString();
        } catch (Exception e) {
            return "Não consegui ler o fuso horário agora.";
        }
    }

    /** Nome curto do fuso, como GMT-04:00. */
    public static String fusoCurto() {
        try {
            String curto = TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT);
            return curto == null ? "" : curto;
        } catch (Exception e) {
            return "";
        }
    }

    /** Fuso completo, como America/Santiago (GMT-04:00). */
    public static String fusoCompleto() {
        try {
            TimeZone tz = TimeZone.getDefault();
            String curto = fusoCurto();
            if (curto.isEmpty()) {
                return tz.getID();
            }
            return tz.getID() + " (" + curto + ")";
        } catch (Exception e) {
            return "";
        }
    }

    // ==================== APOIO ====================

    /** Minusculas e sem acentos, para comparar com seguranca. */
    private static String normalizar(String texto) {
        try {
            String s = texto.toLowerCase(PT_BR);
            s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD);
            s = s.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
            s = s.replaceAll("[?!.,;:]", " ");
            s = s.replaceAll("\\s+", " ").trim();
            return s;
        } catch (Exception e) {
            return texto.toLowerCase(PT_BR);
        }
    }

    private static boolean contemAlgum(String texto, String... trechos) {
        for (String t : trechos) {
            if (texto.contains(t)) {
                return true;
            }
        }
        return false;
    }
}
