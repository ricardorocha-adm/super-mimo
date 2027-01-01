package com.supermimo.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Caixa da agenda do Super MiMo.
 *
 * Mostra os compromissos dos proximos 7 dias, agrupados por dia.
 * Cada compromisso e tocavel: ao tocar, o MiMo prepara aquele compromisso
 * na conversa.
 *
 * Cuidados importantes:
 *  - A lista tem altura maxima real, calculada em codigo. Assim o cabecalho
 *    e os botoes ficam SEMPRE visiveis, mesmo com muitos compromissos.
 *  - Clicar fora nao fecha a caixa, mas o botao "voltar" do celular fecha.
 *    O usuario nunca fica preso.
 *  - Compromissos que comecaram antes e seguem valendo entram em HOJE.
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

    /** Fracao da altura da tela que a lista pode ocupar. */
    private static final float ALTURA_MAXIMA_LISTA = 0.44f;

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
            final LinearLayout lista = raiz.findViewById(R.id.agendaDialogList);
            final ScrollView scroll = raiz.findViewById(R.id.agendaDialogScroll);
            TextView vazio = raiz.findViewById(R.id.agendaDialogEmpty);
            TextView dica = raiz.findViewById(R.id.agendaDialogHint);
            TextView botaoFechar = raiz.findViewById(R.id.agendaDialogClose);
            TextView botaoResumo = raiz.findViewById(R.id.agendaDialogSummary);

            Date hoje = new Date();
            SimpleDateFormat cabecalho = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);

            // Copia e ordena usando o dia em que o compromisso realmente vale.
            List<AgendaHelper.Evento> organizados = organizar(eventos);
            boolean temEventos = !organizados.isEmpty();

            if (!temEventos) {
                subtitulo.setText(capitalizar(cabecalho.format(hoje)));
                scroll.setVisibility(View.GONE);
                vazio.setVisibility(View.VISIBLE);
                dica.setVisibility(View.GONE);
            } else {
                int total = organizados.size();
                subtitulo.setText(capitalizar(cabecalho.format(hoje)) + " • "
                        + total + (total == 1 ? " compromisso" : " compromissos"));
                scroll.setVisibility(View.VISIBLE);
                vazio.setVisibility(View.GONE);
                dica.setVisibility(View.VISIBLE);

                montarLista(activity, lista, organizados, dialog, aoEscolher);
            }

            botaoFechar.setOnClickListener(v -> fechar(dialog));

            botaoResumo.setOnClickListener(v -> {
                fechar(dialog);
                if (aoPedirResumo != null) {
                    aoPedirResumo.pedir();
                }
            });

            dialog.setContentView(raiz);

            // Tocar fora nao fecha. O botao "voltar" do celular fecha:
            // assim o usuario nunca fica preso dentro da caixa.
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(false);

            Window janela = dialog.getWindow();
            if (janela != null) {
                janela.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                janela.setGravity(Gravity.CENTER);
                janela.setLayout(larguraDaTela(activity), ViewGroup.LayoutParams.WRAP_CONTENT);
                janela.setDimAmount(0.72f);
            }

            dialog.show();

            // Limita a altura da lista DEPOIS de medir o conteudo.
            // Assim os botoes nunca saem da tela, mesmo com muitos eventos.
            limitarAlturaDaLista(activity, raiz, lista, scroll);

            return dialog;

        } catch (Exception e) {
            return null;
        }
    }

    /** Impoe a altura maxima da lista, mantendo cabecalho e botoos sempre a vista. */
    private static void limitarAlturaDaLista(final Activity activity,
                                             View raiz,
                                             final LinearLayout lista,
                                             final ScrollView scroll) {
        try {
            final int alturaMaxima = (int) (activity.getResources()
                    .getDisplayMetrics().heightPixels * ALTURA_MAXIMA_LISTA);

            raiz.post(() -> {
                try {
                    int alturaConteudo = lista.getHeight();

                    if (alturaConteudo <= 0) {
                        return;
                    }

                    ViewGroup.LayoutParams params = scroll.getLayoutParams();
                    params.height = Math.min(alturaConteudo, alturaMaxima);
                    scroll.setLayoutParams(params);
                    scroll.requestLayout();
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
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

        Long diaAtual = null;
        boolean primeiro = true;

        for (final AgendaHelper.Evento evento : eventos) {

            long diaDoEvento = diaEfetivo(evento);

            if (diaAtual == null || diaAtual != diaDoEvento) {
                diaAtual = diaDoEvento;

                TextView etiqueta = criarEtiquetaDoDia(activity, diaDoEvento, d);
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

    private static TextView criarEtiquetaDoDia(Activity activity, long diaMillis, float d) {
        TextView etiqueta = new TextView(activity);
        etiqueta.setText(rotuloDoDia(diaMillis));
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

        boolean emCurso = comecouAntesDeHoje(evento);
        boolean emAndamento = acontecendoAgora(evento) && !evento.diaTodo;

        // ----- Horario -----
        if (emCurso && !evento.diaTodo) {
            hora.setText("Em curso");
            hora.setTextSize(10f);
        } else if (evento.diaTodo) {
            hora.setText("Dia todo");
            hora.setTextSize(11f);
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", PT_BR);
            hora.setText(fmt.format(new Date(evento.inicioMillis)));
            hora.setTextSize(13f);
        }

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

        // ----- Selo "Agora": apenas para compromissos com horario em andamento -----
        if (emAndamento) {
            agora.setVisibility(View.VISIBLE);
            item.setBackgroundResource(R.drawable.bg_dialog_event_now);
        } else {
            agora.setVisibility(View.GONE);
            item.setBackgroundResource(R.drawable.bg_dialog_event);
        }

        seta.setAlpha(emAndamento ? 1.0f : 0.85f);

        return item;
    }

    // ==================== DIA EFETIVO E ORDENACAO ====================

    /**
     * Dia em que o compromisso realmente vale.
     * Quem comecou antes e segue valendo conta como HOJE.
     */
    private static long diaEfetivo(AgendaHelper.Evento evento) {
        try {
            long inicioDoEvento = inicioDoDia(evento.inicioMillis);
            long hoje = inicioDeHoje();
            return Math.max(inicioDoEvento, hoje);
        } catch (Exception e) {
            return inicioDeHoje();
        }
    }

    private static List<AgendaHelper.Evento> organizar(List<AgendaHelper.Evento> eventos) {
        List<AgendaHelper.Evento> copia = new ArrayList<>();

        if (eventos == null) {
            return copia;
        }

        for (AgendaHelper.Evento e : eventos) {
            if (e != null && e.inicioMillis > 0) {
                copia.add(e);
            }
        }

        Collections.sort(copia, new Comparator<AgendaHelper.Evento>() {
            @Override
            public int compare(AgendaHelper.Evento a, AgendaHelper.Evento b) {
                long diaA = diaEfetivo(a);
                long diaB = diaEfetivo(b);

                if (diaA != diaB) {
                    return Long.compare(diaA, diaB);
                }

                if (a.diaTodo != b.diaTodo) {
                    return a.diaTodo ? -1 : 1;
                }

                return Long.compare(a.inicioMillis, b.inicioMillis);
            }
        });

        return copia;
    }

    private static boolean comecouAntesDeHoje(AgendaHelper.Evento evento) {
        try {
            return inicioDoDia(evento.inicioMillis) < inicioDeHoje();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean acontecendoAgora(AgendaHelper.Evento evento) {
        try {
            long agora = System.currentTimeMillis();
            long fim = evento.fimMillis > 0 ? evento.fimMillis : evento.inicioMillis;
            return evento.inicioMillis <= agora && fim >= agora;
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== DATAS ====================

    private static long inicioDoDia(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        zerarHora(c);
        return c.getTimeInMillis();
    }

    private static long inicioDeHoje() {
        Calendar c = Calendar.getInstance();
        zerarHora(c);
        return c.getTimeInMillis();
    }

    private static long inicioDeAmanha() {
        Calendar c = Calendar.getInstance();
        zerarHora(c);
        c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    private static void zerarHora(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    /** Rotulo humano do dia: HOJE, AMANHA ou SEXTA-FEIRA, 3 DE JANEIRO. */
    private static String rotuloDoDia(long diaMillis) {
        try {
            long hoje = inicioDeHoje();
            long amanha = inicioDeAmanha();

            if (diaMillis == hoje) {
                return "HOJE";
            }
            if (diaMillis == amanha) {
                return "AMANHÃ";
            }

            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);
            return fmt.format(new Date(diaMillis)).toUpperCase(PT_BR);

        } catch (Exception e) {
            return "EM BREVE";
        }
    }

    /** Descricao completa do compromisso, usada na pergunta enviada ao MiMo. */
    private static String descricaoCompleta(AgendaHelper.Evento evento) {
        StringBuilder sb = new StringBuilder();

        String titulo = evento.titulo == null || evento.titulo.trim().isEmpty()
                ? "compromisso sem título"
                : evento.titulo.trim();
        sb.append(titulo);

        long dia = diaEfetivo(evento);
        String rotulo = rotuloDoDia(dia);

        if ("HOJE".equals(rotulo)) {
            sb.append(", hoje");
        } else if ("AMANHÃ".equals(rotulo)) {
            sb.append(", amanhã");
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, d 'de' MMMM", PT_BR);
            sb.append(", em ").append(fmt.format(new Date(dia)));
        }

        if (evento.diaTodo) {
            sb.append(", dia todo");
        } else if (comecouAntesDeHoje(evento)) {
            sb.append(", em andamento desde então");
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
