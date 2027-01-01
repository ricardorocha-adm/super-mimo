package com.supermimo.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Caixa da agenda do Super MiMo.
 *
 * Mostra os compromissos dos proximos 7 dias, agrupados por dia.
 * Cada compromisso e tocavel: ao tocar, o MiMo prepara aquele compromisso
 * na conversa. Clicar fora nao fecha a caixa: apenas os botoos fecham.
 */
public class AgendaDialogHelper {

    /** Acao disparada quando o usuario escolhe um compromisso. */
    public interface AoEscolher {
        void escolher(AgendaHelper.Evento evento, String descricaoCompleta);
    }

    /** Acao disparada quando o usuario pede o resumo da semana. */
    public interface AoPedirResumo {
        void pedir();
    }

    private static final Locale PT_BR = new Locale("pt", "BR");

    /**
     * Abre a caixa da agenda.
     *
     * @param activity      tela atual
     * @param eventos       compromissos dos proximos 7 dias
     * @param aoEscolher    o que fazer ao tocar em um compromisso
     * @param aoPedirResumo o que fazer ao tocar em "Resumo da semana"
     */
    public static Dialog mostrar(Activity activity,
                                 List<AgendaHelper.Evento> eventos,
                                 AoEscolher aoEscolher,
                                 AoPedirResumo aoPedirResumo) {

        if (activity == null || activity.isFinishing()) {
            return null;
        }

        try {
            final Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            View raiz = LayoutInflater.from(activity)
                    .inflate(R.layout.dialog_agenda, null, false);

            TextView subtitulo = raiz.findViewById(R.id.agendaDialogSub);
            LinearLayout lista = raiz.findViewById(R.id.agendaDialogList);
            TextView vazio = raiz.findViewById(R.id.agendaDialogEmpty);
            TextView dica = raiz.findViewById(R.id.agendaDialogHint);
            TextView botaoFechar = raiz.findViewById(R.id.agendaDialogClose);
            TextView botaoResumo = raiz.findViewById(R.id.agendaDialogSummary);

            Date hoje = new Date();
            SimpleDateFormat cabecalho = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);

            boolean temEventos = eventos != null && !eventos.isEmpty();

            if (!temEventos) {
                subtitulo.setText(capitalizar(cabecalho.format(hoje)));
                lista.setVisibility(View.GONE);
                vazio.setVisibility(View.VISIBLE);
                dica.setVisibility(View.GONE);
            } else {
                int total = eventos.size();
                subtitulo.setText(capitalizar(cabecalho.format(hoje)) + " • "
                        + total + (total == 1 ? " compromisso" : " compromissos"));
                lista.setVisibility(View.VISIBLE);
                vazio.setVisibility(View.GONE);
                dica.setVisibility(View.VISIBLE);

                montarLista(activity, lista, eventos, dialog, aoEscolher);
            }

            botaoFechar.setOnClickListener(v -> fechar(dialog));

            botaoResumo.setOnClickListener(v -> {
                fechar(dialog);
                if (aoPedirResumo != null) {
                    aoPedirResumo.pedir();
                }
            });

            dialog.setContentView(raiz);

            // Regra do app: a caixa so fecha nos botoes.
            dialog.setCancelable(false);
            dialog.setCanceledOnTouchOutside(false);

            Window janela = dialog.getWindow();
            if (janela != null) {
                janela.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                janela.setLayout(larguraDaTela(activity), ViewGroup.LayoutParams.WRAP_CONTENT);
                janela.setDimAmount(0.72f);
            }

            dialog.show();
            return dialog;

        } catch (Exception e) {
            return null;
        }
    }

    // ==================== MONTAGEM DA LISTA ====================

    private static void montarLista(Activity activity,
                                    LinearLayout lista,
                                    List<AgendaHelper.Evento> eventos,
                                    final Dialog dialog,
                                    final AoEscolher aoEscolher) {

        lista.removeAllViews();

        float d = activity.getResources().getDisplayMetrics().density;
        int margemItem = (int) (8 * d);
        int margemDia = (int) (16 * d);

        String diaAtual = null;
        boolean primeiro = true;

        for (final AgendaHelper.Evento evento : eventos) {

            String diaDoEvento = chaveDoDia(evento);

            if (!diaDoEvento.equals(diaAtual)) {
                diaAtual = diaDoEvento;

                TextView etiqueta = criarEtiquetaDoDia(activity, evento, d);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                p.topMargin = primeiro ? 0 : margemDia;
                etiqueta.setLayoutParams(p);
                lista.addView(etiqueta);

                primeiro = false;
            }

            View item = criarItemDeEvento(activity, evento, d);

            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = margemItem;
            item.setLayoutParams(p);

            item.setOnClickListener(v -> {
                fechar(dialog);
                if (aoEscolher != null) {
                    aoEscolher.escolher(evento, descricaoCompleta(evento));
                }
            });

            lista.addView(item);
        }
    }

    private static TextView criarEtiquetaDoDia(Activity activity,
                                               AgendaHelper.Evento evento,
                                               float d) {
        TextView etiqueta = new TextView(activity);
        etiqueta.setText(rotuloDoDia(evento));
        etiqueta.setTextColor(activity.getResources().getColor(R.color.ciano, activity.getTheme()));
        etiqueta.setTextSize(10f);
        etiqueta.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        etiqueta.setLetterSpacing(0.10f);
        etiqueta.setBackgroundResource(R.drawable.bg_dialog_day);
        etiqueta.setPadding((int) (10 * d), (int) (5 * d), (int) (10 * d), (int) (5 * d));
        return etiqueta;
    }

    private static View criarItemDeEvento(Activity activity,
                                          AgendaHelper.Evento evento,
                                          float d) {
        View item = LayoutInflater.from(activity)
                .inflate(R.layout.item_dialog_event, null, false);

        TextView hora = item.findViewById(R.id.eventHour);
        TextView titulo = item.findViewById(R.id.eventTitle);
        TextView local = item.findViewById(R.id.eventPlace);
        TextView agora = item.findViewById(R.id.eventNow);
        View seta = item.findViewById(R.id.eventChevron);

        // ----- Horario -----
        String textoHora;
        if (evento.diaTodo) {
            textoHora = "Dia todo";
            hora.setTextSize(11f);
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", PT_BR);
            textoHora = fmt.format(new Date(evento.inicioMillis));
            hora.setTextSize(13f);
        }
        hora.setText(textoHora);

        // ----- Titulo -----
        String t = evento.titulo == null || evento.titulo.trim().isEmpty()
                ? "Compromisso sem título"
                : evento.titulo.trim();
        titulo.setText(t);

        // ----- Local -----
        if (evento.local != null && !evento.local.trim().isEmpty()) {
            local.setText(evento.local.trim());
            local.setVisibility(View.VISIBLE);
        } else {
            local.setVisibility(View.GONE);
        }

        // ----- Acontecendo agora -----
        boolean acontecendo = acontecendoAgora(evento);
        if (acontecendo) {
            agora.setVisibility(View.VISIBLE);
            item.setBackgroundResource(R.drawable.bg_dialog_event_now);
        } else {
            agora.setVisibility(View.GONE);
            item.setBackgroundResource(R.drawable.bg_dialog_event);
        }

        seta.setAlpha(acontecendo ? 1.0f : 0.85f);

        return item;
    }

    // ==================== APOIO ====================

    private static boolean acontecendoAgora(AgendaHelper.Evento evento) {
        try {
            long agora = System.currentTimeMillis();
            long fim = evento.fimMillis > 0 ? evento.fimMillis : evento.inicioMillis;
            return evento.inicioMillis <= agora && fim >= agora;
        } catch (Exception e) {
            return false;
        }
    }

    /** Chave que identifica o dia de um compromisso. */
    private static String chaveDoDia(AgendaHelper.Evento evento) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMdd", PT_BR);
        return fmt.format(new Date(evento.inicioMillis));
    }

    /** Rotulo humano do dia: HOJE, AMANHA ou SEGUNDA-FEIRA, 4. */
    private static String rotuloDoDia(AgendaHelper.Evento evento) {
        try {
            Calendar eventoDia = Calendar.getInstance();
            eventoDia.setTimeInMillis(evento.inicioMillis);
            zerarHora(eventoDia);

            Calendar hoje = Calendar.getInstance();
            zerarHora(hoje);

            long diferenca = (eventoDia.getTimeInMillis() - hoje.getTimeInMillis())
                    / (24L * 60L * 60L * 1000L);

            if (diferenca == 0) {
                return "HOJE";
            }
            if (diferenca == 1) {
                return "AMANHÃ";
            }

            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);
            return fmt.format(new Date(evento.inicioMillis)).toUpperCase(PT_BR);

        } catch (Exception e) {
            return "EM BREVE";
        }
    }

    private static void zerarHora(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    /** Descricao completa do compromisso, usada na pergunta enviada ao MiMo. */
    private static String descricaoCompleta(AgendaHelper.Evento evento) {
        StringBuilder sb = new StringBuilder();

        String titulo = evento.titulo == null || evento.titulo.trim().isEmpty()
                ? "compromisso sem título"
                : evento.titulo.trim();
        sb.append(titulo);

        String dia = rotuloDoDia(evento).toLowerCase(PT_BR);
        if ("hoje".equals(dia) || "amanhã".equals(dia)) {
            sb.append(", ").append(dia);
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);
            sb.append(", em ").append(fmt.format(new Date(evento.inicioMillis)));
        }

        if (evento.diaTodo) {
            sb.append(", dia todo");
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", PT_BR);
            sb.append(", às ").append(fmt.format(new Date(evento.inicioMillis)));
        }

        if (evento.local != null && !evento.local.trim().isEmpty()) {
            sb.append(", em ").append(evento.local.trim());
        }

        return sb.toString();
    }

    private static String capitalizar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        return texto.substring(0, 1).toUpperCase(PT_BR) + texto.substring(1);
    }

    private static void fechar(Dialog dialog) {
        try {
            dialog.dismiss();
        } catch (Exception ignored) {
        }
    }

    private static int larguraDaTela(Activity activity) {
        try {
            android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int largura = (int) (dm.widthPixels * 0.92f);
            int maxima = (int) (480 * dm.density);
            return Math.min(largura, maxima);
        } catch (Exception e) {
            return ViewGroup.LayoutParams.MATCH_PARENT;
        }
    }
}
