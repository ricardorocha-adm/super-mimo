package com.supermimo.app;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Responde na hora perguntas sobre data, hora e fuso horario,
 * sem depender da IA. Assim o MiMo nunca erra o dia nem o horario,
 * e se ajusta sozinho quando o usuario viaja para outro pais.
 *
 * Detalhe importante: o rotulo do fuso (GMT-03:00, por exemplo) e
 * calculado a mao, somando o fuso base e o horario de verao. Em alguns
 * aparelhos, incluindo o Xiaomi, o metodo pronto do Android devolve o
 * fuso base e ignora o horario de verao, mostrando uma hora de diferenca.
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
                "em que dia estamos", "que dia estamos");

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

    /** Hora atual do aparelho, com o fuso correto entre parenteses. */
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
            String nomeBonito = nomeDoFuso();

            StringBuilder sb = new StringBuilder();
            sb.append("Seu celular está em ");
            if (!nomeBonito.isEmpty()) {
                sb.append(nomeBonito).append(", ");
            }
            sb.append("no fuso ").append(id);
            if (!curto.isEmpty()) {
                sb.append(" (").append(curto).append(")");
            }
            sb.append(", e agora são ").append(hora).append(" por aí.\n\n");

            if (emHorarioDeVerao()) {
                sb.append("O horário de verão está ativo agora, por isso o deslocamento ")
                  .append("é uma hora menor que o fuso base. ");
            }
            sb.append("Se você viajar e o aparelho ajustar o fuso sozinho, eu acompanho ")
              .append("automaticamente: minha data e minha hora sempre seguem o seu celular.");
            return sb.toString();
        } catch (Exception e) {
            return "Não consegui ler o fuso horário agora.";
        }
    }

    // ==================== CALCULO REAL DO FUSO ====================

    /**
     * Devolve o deslocamento real do aparelho, ja com horario de verao,
     * no formato GMT-03:00 ou GMT+05:30.
     */
    public static String fusoCurto() {
        try {
            long deslocamento = TimeZone.getDefault().getOffset(System.currentTimeMillis());

            // Arredonda para o minuto mais proximo (alguns fusos tem 30 ou 45 min).
            long minutosTotais = Math.round(deslocamento / 60000.0);
            boolean negativo = minutosTotais < 0;
            long absoluto = Math.abs(minutosTotais);

            long horas = absoluto / 60;
            long minutos = absoluto % 60;

            String sinal = negativo ? "-" : "+";
            return String.format(PT_BR, "GMT%s%02d:%02d", sinal, horas, minutos);
        } catch (Exception e) {
            return "";
        }
    }

    /** Fuso completo, como America/Santiago (GMT-03:00). */
    public static String fusoCompleto() {
        try {
            String id = TimeZone.getDefault().getID();
            String curto = fusoCurto();
            if (curto.isEmpty()) {
                return id;
            }
            return id + " (" + curto + ")";
        } catch (Exception e) {
            return "";
        }
    }

    /** O aparelho esta em horario de verao agora? */
    public static boolean emHorarioDeVerao() {
        try {
            return TimeZone.getDefault().inDaylightTime(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    /** Nome legivel do fuso, como "Horário de Verão do Chile" ou "Horário de Brasília". */
    public static String nomeDoFuso() {
        try {
            TimeZone tz = TimeZone.getDefault();
            String nome = tz.getDisplayName(emHorarioDeVerao(), TimeZone.LONG, PT_BR);
            return nome == null ? "" : nome;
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
