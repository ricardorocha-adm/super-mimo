package com.supermimo.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Le os compromissos de verdade direto do calendario do celular.
 * Tudo acontece aqui dentro: nada sai do aparelho, nada vai para a internet.
 */
public class AgendaHelper {

    /** Um compromisso encontrado no calendario. */
    public static class Evento {
        public String titulo = "";
        public String local = "";
        public long inicio = 0;
        public long fim = 0;
        public boolean diaInteiro = false;
    }

    /** O usuario ja deu permissao de agenda? */
    public static boolean temPermissao(Context context) {
        int leitura = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR);
        return leitura == PackageManager.PERMISSION_GRANTED;
    }

    /** Descobre o proximo compromisso a partir de agora. */
    public static ProximoResultado buscarProximoCompromisso(Context context) {
        ProximoResultado resultado = new ProximoResultado();

        if (!temPermissao(context)) {
            resultado.semPermissao = true;
            return resultado;
        }

        Cursor cursor = null;
        try {
            long agora = System.currentTimeMillis();

            String[] projecao = {
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND,
                    CalendarContract.Events.EVENT_LOCATION,
                    CalendarContract.Events.ALL_DAY,
                    CalendarContract.Events.DELETED
            };

            // Procuramos compromissos que ainda vao acontecer nas proximas 4 semanas.
            long limite = agora + (28L * 24L * 60L * 60L * 1000L);

            String selecao = CalendarContract.Events.DELETED + " != 1"
                    + " AND " + CalendarContract.Events.DTSTART + " >= ?"
                    + " AND " + CalendarContract.Events.DTSTART + " <= ?";

            String[] argumentos = { String.valueOf(agora), String.valueOf(limite) };

            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, agora);
            ContentUris.appendId(builder, limite);

            cursor = context.getContentResolver().query(
                    builder.build(),
                    new String[] {
                            CalendarContract.Instances.TITLE,
                            CalendarContract.Instances.BEGIN,
                            CalendarContract.Instances.END,
                            CalendarContract.Instances.EVENT_LOCATION,
                            CalendarContract.Instances.ALL_DAY
                    },
                    null, null,
                    CalendarContract.Instances.BEGIN + " ASC");

            if (cursor == null || cursor.getCount() == 0) {
                // Tentativa alternativa: alguns aparelhos nao expoem Instances.
                cursor = context.getContentResolver().query(
                        CalendarContract.Events.CONTENT_URI,
                        projecao, selecao, argumentos,
                        CalendarContract.Events.DTSTART + " ASC");

                if (cursor != null && cursor.moveToFirst()) {
                    resultado.evento = montarEventoSimples(cursor);
                }
            } else if (cursor.moveToFirst()) {
                resultado.evento = montarEvento(cursor);
            }

            if (resultado.evento != null) {
                resultado.totalProximos = contarProximos(context, agora, limite);
            }
        } catch (Exception e) {
            resultado.erro = "Não consegui ler sua agenda agora.";
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                }
            }
        }

        return resultado;
    }

    private static Evento montarEvento(Cursor c) {
        Evento e = new Evento();
        e.titulo = valor(c, CalendarContract.Instances.TITLE);
        e.inicio = longo(c, CalendarContract.Instances.BEGIN);
        e.fim = longo(c, CalendarContract.Instances.END);
        e.local = valor(c, CalendarContract.Instances.EVENT_LOCATION);
        e.diaInteiro = inteiro(c, CalendarContract.Instances.ALL_DAY) == 1;
        return e;
    }

    private static Evento montarEventoSimples(Cursor c) {
        Evento e = new Evento();
        e.titulo = valor(c, CalendarContract.Events.TITLE);
        e.inicio = longo(c, CalendarContract.Events.DTSTART);
        e.fim = longo(c, CalendarContract.Events.DTEND);
        e.local = valor(c, CalendarContract.Events.EVENT_LOCATION);
        e.diaInteiro = inteiro(c, CalendarContract.Events.ALL_DAY) == 1;
        return e;
    }

    /** Conta quantos compromissos existem nas proximas 4 semanas. */
    private static int contarProximos(Context context, long inicio, long fim) {
        Cursor c = null;
        try {
            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, inicio);
            ContentUris.appendId(builder, fim);

            c = context.getContentResolver().query(builder.build(),
                    new String[] { CalendarContract.Instances.BEGIN },
                    null, null, null);
            return c == null ? 0 : c.getCount();
        } catch (Exception e) {
            return 0;
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static String valor(Cursor c, String coluna) {
        try {
            int i = c.getColumnIndex(coluna);
            if (i < 0) return "";
            String v = c.getString(i);
            return v == null ? "" : v;
        } catch (Exception e) {
            return "";
        }
    }

    private static long longo(Cursor c, String coluna) {
        try {
            int i = c.getColumnIndex(coluna);
            return i < 0 ? 0 : c.getLong(i);
        } catch (Exception e) {
            return 0;
        }
    }

    private static int inteiro(Cursor c, String coluna) {
        try {
            int i = c.getColumnIndex(coluna);
            return i < 0 ? 0 : c.getInt(i);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Resultado da busca na agenda. */
    public static class ProximoResultado {
        public Evento evento = null;
        public int totalProximos = 0;
        public boolean semPermissao = false;
        public String erro = "";
    }

    /** Formata o horario de um compromisso: "hoje às 16:30", "amanhã às 09:00", "12/01 às 14:00". */
    public static String formatarQuando(long inicio, boolean diaInteiro) {
        if (inicio <= 0) {
            return "";
        }

        try {
            Locale ptBr = new Locale("pt", "BR");

            SimpleDateFormat diaChave = new SimpleDateFormat("yyyyMMdd", ptBr);
            SimpleDateFormat horaFmt = new SimpleDateFormat("HH:mm", ptBr);
            SimpleDateFormat dataFmt = new SimpleDateFormat("dd/MM", ptBr);

            Date data = new Date(inicio);
            java.util.Calendar hoje = java.util.Calendar.getInstance();
            java.util.Calendar amanha = java.util.Calendar.getInstance();
            amanha.add(java.util.Calendar.DAY_OF_YEAR, 1);

            String chaveEvento = diaChave.format(data);
            String quando;

            if (chaveEvento.equals(diaChave.format(hoje.getTime()))) {
                quando = "hoje";
            } else if (chaveEvento.equals(diaChave.format(amanha.getTime()))) {
                quando = "amanhã";
            } else {
                quando = dataFmt.format(data);
            }

            if (diaInteiro) {
                return quando;
            }
            return quando + " às " + horaFmt.format(data);
        } catch (Exception e) {
            return "";
        }
    }
}
