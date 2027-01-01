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

/**
 * Ponte entre o Super MiMo e a agenda real do celular.
 *
 * Le os compromissos do calendario do aparelho e organiza tudo
 * de um jeito que o MiMo entende: proximo compromisso, lista dos
 * proximos dias, compromissos de hoje e da semana.
 *
 * Tudo e lido na hora, direto do provedor de calendario do Android.
 * Nada sai do celular.
 */
public class AgendaHelper {

    private static final Locale PT_BR = new Locale("pt", "BR");

    /** Quantos dias para frente o MiMo enxerga. */
    private static final int DIAS_A_FRENTE = 30;

    /** Janela da caixa "Sua agenda", no painel. */
    public static final int DIAS_DA_CAIXA = 7;

    /** Um compromisso da agenda do usuario. */
    public static class Evento {
        public String titulo = "";
        public String local = "";
        public long inicioMillis = 0L;
        public long fimMillis = 0L;
        public boolean diaTodo = false;

        public Evento() {
        }

        public Evento(String titulo, String local, long inicioMillis, long fimMillis, boolean diaTodo) {
            this.titulo = titulo == null ? "" : titulo.trim();
            this.local = local == null ? "" : local.trim();
            this.inicioMillis = inicioMillis;
            this.fimMillis = fimMillis;
            this.diaTodo = diaTodo;
        }
    }

    /** Resultado da consulta a agenda, com o proximo compromisso em destaque. */
    public static class ProximoResultado {
        public Evento evento;
        public List<Evento> proximos = new ArrayList<>();
        public int totalProximos = 0;
        public boolean semPermissao = false;
        public String erro = "";
    }

    /** Resultado da consulta da semana, usado pela caixa da agenda. */
    public static class SemanaResultado {
        public List<Evento> eventos = new ArrayList<>();
        public boolean semPermissao = false;
        public String erro = "";
    }

    // ==================== PERMISSAO ====================

    public static boolean temPermissao(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    // ==================== CONSULTAS ====================

    /** Proximo compromisso e a lista dos que vem pela frente. */
    public static ProximoResultado buscarProximoCompromisso(Context context) {
        ProximoResultado resultado = new ProximoResultado();

        List<Evento> todos = lerEventos(context, DIAS_A_FRENTE, resultado);

        if (resultado.semPermissao || !resultado.erro.isEmpty()) {
            return resultado;
        }

        long agora = System.currentTimeMillis();

        // Guarda os que ainda vao acontecer, ou que estao acontecendo agora.
        List<Evento> futuros = new ArrayList<>();
        for (Evento e : todos) {
            long fim = e.fimMillis > 0 ? e.fimMillis : e.inicioMillis;
            if (fim >= agora) {
                futuros.add(e);
            }
        }

        ordenar(futuros);

        resultado.totalProximos = futuros.size();

        int limite = Math.min(8, futuros.size());
        for (int i = 0; i < limite; i++) {
            resultado.proximos.add(futuros.get(i));
        }

        if (!futuros.isEmpty()) {
            resultado.evento = futuros.get(0);
        }

        return resultado;
    }

    /**
     * Compromissos dos proximos 7 dias, usados pela caixa "Sua agenda".
     * Inclui o que ainda esta acontecendo hoje.
     */
    public static SemanaResultado buscarProximosDias(Context context, int dias) {
        SemanaResultado resultado = new SemanaResultado();

        if (!temPermissao(context)) {
            resultado.semPermissao = true;
            return resultado;
        }

        try {
            Calendar inicio = Calendar.getInstance();
            zerarHora(inicio);

            Calendar fim = Calendar.getInstance();
            zerarHora(fim);
            fim.add(Calendar.DAY_OF_YEAR, Math.max(1, dias));
            fim.add(Calendar.MILLISECOND, -1);

            List<Evento> todos = consultarIntervalo(context,
                    inicio.getTimeInMillis(), fim.getTimeInMillis());

            long agora = System.currentTimeMillis();
            for (Evento e : todos) {
                long fimDoEvento = e.fimMillis > 0 ? e.fimMillis : e.inicioMillis;
                if (fimDoEvento >= agora || mesmoDia(e.inicioMillis, agora)) {
                    resultado.eventos.add(e);
                }
            }

            ordenar(resultado.eventos);

        } catch (Exception e) {
            resultado.erro = "Não consegui ler sua agenda agora.";
        }

        return resultado;
    }

    // ==================== LEITURA DO CALENDARIO ====================

    private static List<Evento> lerEventos(Context context, int dias, ProximoResultado resultado) {
        List<Evento> eventos = new ArrayList<>();

        if (!temPermissao(context)) {
            resultado.semPermissao = true;
            return eventos;
        }

        try {
            long inicio = System.currentTimeMillis() - (12L * 60L * 60L * 1000L);

            Calendar fim = Calendar.getInstance();
            fim.add(Calendar.DAY_OF_YEAR, dias);

            eventos = consultarIntervalo(context, inicio, fim.getTimeInMillis());

        } catch (SecurityException e) {
            resultado.semPermissao = true;
        } catch (Exception e) {
            resultado.erro = "Não consegui ler sua agenda agora.";
        }

        return eventos;
    }

    /** Consulta o provedor de calendario do Android em um intervalo. */
    private static List<Evento> consultarIntervalo(Context context, long inicio, long fim) {
        List<Evento> eventos = new ArrayList<>();
        Cursor cursor = null;

        try {
            String[] projecao = {
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.EVENT_LOCATION,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.EVENT_ID
            };

            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, inicio);
            ContentUris.appendId(builder, fim);

            cursor = context.getContentResolver().query(
                    builder.build(),
                    projecao,
                    null,
                    null,
                    CalendarContract.Instances.BEGIN + " ASC"
            );

            if (cursor == null) {
                return eventos;
            }

            int iTitulo = cursor.getColumnIndex(CalendarContract.Instances.TITLE);
            int iLocal = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION);
            int iInicio = cursor.getColumnIndex(CalendarContract.Instances.BEGIN);
            int iFim = cursor.getColumnIndex(CalendarContract.Instances.END);
            int iDiaTodo = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY);

            while (cursor.moveToNext()) {
                String titulo = iTitulo >= 0 ? cursor.getString(iTitulo) : "";
                String local = iLocal >= 0 ? cursor.getString(iLocal) : "";
                long comeca = iInicio >= 0 ? cursor.getLong(iInicio) : 0L;
                long termina = iFim >= 0 ? cursor.getLong(iFim) : 0L;
                boolean diaTodo = iDiaTodo >= 0 && cursor.getInt(iDiaTodo) == 1;

                if (comeca <= 0L) {
                    continue;
                }

                if (titulo == null || titulo.trim().isEmpty()) {
                    titulo = "Compromisso sem título";
                }

                eventos.add(new Evento(titulo, local, comeca, termina, diaTodo));
            }

        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Exception ignored) {
                }
            }
        }

        return eventos;
    }

    // ==================== DESCRICOES PARA O APP E PARA A IA ====================

    /** Descreve quando um compromisso acontece, em portugues natural. */
    public static String descreverQuando(Evento evento) {
        if (evento == null) {
            return "";
        }

        try {
            if (acontecendoAgora(evento)) {
                return "acontecendo agora";
            }

            String dia = descreverDia(evento.inicioMillis);

            if (evento.diaTodo) {
                return dia + ", dia todo";
            }

            SimpleDateFormat hora = new SimpleDateFormat("HH:mm", PT_BR);
            return dia + " às " + hora.format(new Date(evento.inicioMillis));

        } catch (Exception e) {
            return "";
        }
    }

    /** Escreve o dia em portugues: hoje, amanha, ou a data por extenso. */
    public static String descreverDia(long millis) {
        try {
            Calendar dia = Calendar.getInstance();
            dia.setTimeInMillis(millis);
            zerarHora(dia);

            Calendar hoje = Calendar.getInstance();
            zerarHora(hoje);

            long diferenca = (dia.getTimeInMillis() - hoje.getTimeInMillis())
                    / (24L * 60L * 60L * 1000L);

            if (diferenca == 0) {
                return "hoje";
            }
            if (diferenca == 1) {
                return "amanhã";
            }
            if (diferenca == -1) {
                return "ontem";
            }

            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);
            return fmt.format(new Date(millis));

        } catch (Exception e) {
            return "em breve";
        }
    }

    /** Lista formatada dos compromissos, pronta para a IA ler. */
    public static String descreverLista(List<Evento> eventos) {
        StringBuilder sb = new StringBuilder();

        if (eventos == null || eventos.isEmpty()) {
            return "- Nenhum compromisso encontrado.\n";
        }

        for (Evento e : eventos) {
            sb.append("- ").append(e.titulo.isEmpty() ? "Compromisso sem título" : e.titulo);
            sb.append(" | ").append(descreverQuando(e));

            if (!e.local.isEmpty()) {
                sb.append(" | local: ").append(e.local);
            }

            if (acontecendoAgora(e)) {
                sb.append(" | ACONTECENDO AGORA");
            }

            sb.append("\n");
        }

        return sb.toString();
    }

    /** Verdadeiro quando o compromisso esta acontecendo neste momento. */
    public static boolean acontecendoAgora(Evento evento) {
        if (evento == null) {
            return false;
        }
        try {
            long agora = System.currentTimeMillis();
            long fim = evento.fimMillis > 0 ? evento.fimMillis : evento.inicioMillis;
            return evento.inicioMillis <= agora && fim >= agora;
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== APOIO ====================

    private static void ordenar(List<Evento> eventos) {
        try {
            eventos.sort((a, b) -> Long.compare(a.inicioMillis, b.inicioMillis));
        } catch (Exception ignored) {
        }
    }

    private static void zerarHora(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    private static boolean mesmoDia(long a, long b) {
        try {
            Calendar ca = Calendar.getInstance();
            ca.setTimeInMillis(a);
            zerarHora(ca);

            Calendar cb = Calendar.getInstance();
            cb.setTimeInMillis(b);
            zerarHora(cb);

            return ca.getTimeInMillis() == cb.getTimeInMillis();
        } catch (Exception e) {
            return false;
        }
    }
}
