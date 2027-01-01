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
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Le os compromissos de verdade direto do calendario do celular.
 * Tudo acontece aqui dentro: nada sai do aparelho, nada vai para a internet.
 *
 * Cuidados importantes:
 *  - compromissos de DIA INTEIRO (hospedagem, viagem, ferias) nao sao
 *    tratados como "ja passou" so porque o horario marcado e 00:00;
 *  - a lista de proximos compromissos vem completa, com dia, hora e local.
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

    /** Resultado da busca na agenda. */
    public static class ProximoResultado {
        public Evento evento = null;
        public List<Evento> proximos = new ArrayList<>();
        public int totalProximos = 0;
        public boolean semPermissao = false;
        public String erro = "";
    }

    /** O usuario ja deu permissao de agenda? */
    public static boolean temPermissao(Context context) {
        int leitura = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR);
        return leitura == PackageManager.PERMISSION_GRANTED;
    }

    /** Descobre o proximo compromisso e a lista dos proximos. */
    public static ProximoResultado buscarProximoCompromisso(Context context) {
        ProximoResultado resultado = new ProximoResultado();

        if (!temPermissao(context)) {
            resultado.semPermissao = true;
            return resultado;
        }

        Cursor cursor = null;
        try {
            long agora = System.currentTimeMillis();

            // Comecamos a busca no inicio do dia de hoje, para nao perder
            // compromissos de dia inteiro que ja comecaram hoje.
            Calendar inicioDeHoje = Calendar.getInstance();
            inicioDeHoje.set(Calendar.HOUR_OF_DAY, 0);
            inicioDeHoje.set(Calendar.MINUTE, 0);
            inicioDeHoje.set(Calendar.SECOND, 0);
            inicioDeHoje.set(Calendar.MILLISECOND, 0);
            long buscaDe = inicioDeHoje.getTimeInMillis();

            // Quatro semanas a frente e suficiente para o painel e a conversa.
            long buscaAte = agora + (28L * 24L * 60L * 60L * 1000L);

            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, buscaDe);
            ContentUris.appendId(builder, buscaAte);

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

            if (cursor != null) {
                while (cursor.moveToNext()) {
                    Evento e = new Evento();
                    e.titulo = valor(cursor, CalendarContract.Instances.TITLE);
                    e.inicio = longo(cursor, CalendarContract.Instances.BEGIN);
                    e.fim = longo(cursor, CalendarContract.Instances.END);
                    e.local = valor(cursor, CalendarContract.Instances.EVENT_LOCATION);
                    e.diaInteiro = inteiro(cursor, CalendarContract.Instances.ALL_DAY) == 1;

                    // Compromisso de dia inteiro so termina no fim do dia.
                    long fimReal = e.diaInteiro ? fimDoDia(e.inicio) : e.fim;

                    if (fimReal < agora) {
                        // Ja terminou de verdade: nao entra na lista de proximos.
                        continue;
                    }

                    resultado.totalProximos++;

                    if (resultado.evento == null) {
                        resultado.evento = e;
                    }
                    if (resultado.proximos.size() < 8) {
                        resultado.proximos.add(e);
                    }
                }
            }

            // Alguns aparelhos nao expoem Instances: tentamos a rota classica.
            if (resultado.totalProximos == 0) {
                buscarRotaAlternativa(context, agora, buscaAte, resultado);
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

    private static void buscarRotaAlternativa(Context context, long agora, long buscaAte,
                                              ProximoResultado resultado) {
        Cursor c = null;
        try {
            String[] projecao = {
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND,
                    CalendarContract.Events.EVENT_LOCATION,
                    CalendarContract.Events.ALL_DAY
            };

            String selecao = CalendarContract.Events.DELETED + " != 1"
                    + " AND " + CalendarContract.Events.DTSTART + " >= ?"
                    + " AND " + CalendarContract.Events.DTSTART + " <= ?";

            String[] argumentos = { String.valueOf(agora - 86400000L), String.valueOf(buscaAte) };

            c = context.getContentResolver().query(
                    CalendarContract.Events.CONTENT_URI,
                    projecao, selecao, argumentos,
                    CalendarContract.Events.DTSTART + " ASC");

            if (c != null) {
                while (c.moveToNext()) {
                    Evento e = new Evento();
                    e.titulo = valor(c, CalendarContract.Events.TITLE);
                    e.inicio = longo(c, CalendarContract.Events.DTSTART);
                    e.fim = longo(c, CalendarContract.Events.DTEND);
                    e.local = valor(c, CalendarContract.Events.EVENT_LOCATION);
                    e.diaInteiro = inteiro(c, CalendarContract.Events.ALL_DAY) == 1;

                    long fimReal = e.diaInteiro ? fimDoDia(e.inicio) : e.fim;
                    if (fimReal < agora) {
                        continue;
                    }

                    resultado.totalProximos++;
                    if (resultado.evento == null) {
                        resultado.evento = e;
                    }
                    if (resultado.proximos.size() < 8) {
                        resultado.proximos.add(e);
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ==================== DESCRICOES LEGIVEIS ====================

    /**
     * Descreve quando um compromisso acontece, em portugues natural.
     * Exemplos: "hoje às 16:30", "amanhã às 09:00", "hoje (dia todo)", "12/01 às 14:00".
     */
    public static String descreverQuando(Evento e) {
        if (e == null || e.inicio <= 0) {
            return "";
        }
        try {
            Locale ptBr = new Locale("pt", "BR");
            SimpleDateFormat chaveDia = new SimpleDateFormat("yyyyMMdd", ptBr);
            SimpleDateFormat horaFmt = new SimpleDateFormat("HH:mm", ptBr);
            SimpleDateFormat dataFmt = new SimpleDateFormat("dd/MM", ptBr);

            Date data = new Date(e.inicio);
            Calendar hoje = Calendar.getInstance();
            Calendar amanha = Calendar.getInstance();
            amanha.add(Calendar.DAY_OF_YEAR, 1);

            String chaveEvento = chaveDia.format(data);
            String dia;

            if (chaveEvento.equals(chaveDia.format(hoje.getTime()))) {
                dia = "hoje";
            } else if (chaveEvento.equals(chaveDia.format(amanha.getTime()))) {
                dia = "amanhã";
            } else {
                dia = dataFmt.format(data);
            }

            if (e.diaInteiro) {
                return dia + " (dia todo)";
            }
            return dia + " às " + horaFmt.format(data);
        } catch (Exception ex) {
            return "";
        }
    }

    /** Mantida por compatibilidade com versoes anteriores. */
    public static String formatarQuando(long inicio, boolean diaInteiro) {
        Evento e = new Evento();
        e.inicio = inicio;
        e.diaInteiro = diaInteiro;
        return descreverQuando(e);
    }

    /**
     * Monta uma lista em texto dos proximos compromissos,
     * pronta para ser enviada ao MiMo responder com verdade.
     */
    public static String descreverLista(List<Evento> eventos) {
        if (eventos == null || eventos.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int n = 1;
        for (Evento e : eventos) {
            if (e == null) {
                continue;
            }
            String titulo = (e.titulo == null || e.titulo.trim().isEmpty())
                    ? "Compromisso sem título" : e.titulo.trim();

            sb.append("  ").append(n).append(") ").append(titulo);

            String quando = descreverQuando(e);
            if (!quando.isEmpty()) {
                sb.append(" — ").append(quando);
            }
            if (e.local != null && !e.local.trim().isEmpty()) {
                sb.append(" — em ").append(e.local.trim());
            }
            sb.append("\n");
            n++;
        }
        return sb.toString();
    }

    // ==================== APOIO ====================

    private static long fimDoDia(long instante) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(instante);
        c.set(Calendar.HOUR_OF_DAY, 23);
        c.set(Calendar.MINUTE, 59);
        c.set(Calendar.SECOND, 59);
        c.set(Calendar.MILLISECOND, 999);
        return c.getTimeInMillis();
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

    /** Fuso horario atual do aparelho, em texto legivel. */
    public static String fusoHorarioAtual() {
        try {
            TimeZone tz = TimeZone.getDefault();
            String nome = tz.getID();
            String curto = tz.getDisplayName(false, TimeZone.SHORT);
            if (curto == null || curto.isEmpty()) {
                return nome;
            }
            return nome + " (" + curto + ")";
        } catch (Exception e) {
            return "";
        }
    }
}
