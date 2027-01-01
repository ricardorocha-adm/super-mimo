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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Seletor de espacos do Super MiMo.
 *
 * Abre uma caixa no padrao do app com todos os espacos. O espaco aberto
 * aparece destacado, com um sinal de confirmacao. Tocar em um espaco troca
 * a conversa na hora. A lista tem altura controlada: cabecalho e botoes
 * ficam sempre visiveis.
 */
public class SpaceDialogHelper {

    /** Acao disparada quando o usuario escolhe um espaco. */
    public interface AoEscolher {
        void escolher(Space espaco);
    }

    /** Acao disparada quando o usuario pede para criar um espaco novo. */
    public interface AoCriar {
        void criar();
    }

    private static final float ALTURA_MAXIMA_LISTA = 0.42f;

    /** Abre o seletor de espacos. */
    public static Dialog mostrar(final Activity activity,
                                 final AoEscolher aoEscolher,
                                 final AoCriar aoCriar) {

        if (activity == null || activity.isFinishing()) {
            return null;
        }

        try {
            final SpaceStore spaceStore = SpaceStore.get(activity);
            final MemoryStore memory = new MemoryStore(activity);

            final Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            View raiz = LayoutInflater.from(activity)
                    .inflate(R.layout.dialog_space_picker, null, false);

            final LinearLayout lista = raiz.findViewById(R.id.pickerList);
            final ScrollView scroll = raiz.findViewById(R.id.pickerScroll);
            TextView botaoFechar = raiz.findViewById(R.id.pickerClose);
            TextView botaoNovo = raiz.findViewById(R.id.pickerNew);

            String idAtivo = spaceStore.idAtivo();
            List<Space> espacos = spaceStore.listar();

            montarLista(activity, lista, espacos, idAtivo, memory, dialog, aoEscolher);

            botaoFechar.setOnClickListener(v -> fechar(dialog));

            botaoNovo.setOnClickListener(v -> {
                fechar(dialog);
                if (aoCriar != null) {
                    aoCriar.criar();
                }
            });

            dialog.setContentView(raiz);

            // Tocar fora nao fecha. O botao "voltar" do celular fecha.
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

            limitarAlturaDaLista(activity, raiz, lista, scroll);

            return dialog;

        } catch (Exception e) {
            return null;
        }
    }

    // ==================== MONTAGEM DA LISTA ====================

    private static void montarLista(final Activity activity,
                                    LinearLayout lista,
                                    List<Space> espacos,
                                    String idAtivo,
                                    MemoryStore memory,
                                    final Dialog dialog,
                                    final AoEscolher aoEscolher) {

        lista.removeAllViews();

        float d = activity.getResources().getDisplayMetrics().density;
        int margem = (int) (8 * d);

        for (int i = 0; i < espacos.size(); i++) {
            final Space espaco = espacos.get(i);
            boolean aberto = espaco.id.equals(idAtivo);

            View item = criarItem(activity, espaco, aberto, memory, d);

            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = (i == 0) ? 0 : margem;
            item.setLayoutParams(p);

            item.setOnClickListener(v -> {
                fechar(dialog);
                if (aoEscolher != null) {
                    aoEscolher.escolher(espaco);
                }
            });

            lista.addView(item);
        }
    }

    private static View criarItem(Activity activity,
                                  Space espaco,
                                  boolean aberto,
                                  MemoryStore memory,
                                  float d) {

        LinearLayout linha = new LinearLayout(activity);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        linha.setGravity(Gravity.CENTER_VERTICAL);
        linha.setBackgroundResource(aberto
                ? R.drawable.bg_space_picker_item_active
                : R.drawable.bg_space_picker_item);
        linha.setPadding((int) (14 * d), (int) (12 * d), (int) (12 * d), (int) (12 * d));
        linha.setClickable(true);
        linha.setFocusable(true);

        // ----- Icone -----
        if (espaco.ehHub()) {
            FrameLayout caixa = new FrameLayout(activity);
            LinearLayout.LayoutParams pc = new LinearLayout.LayoutParams(
                    (int) (36 * d), (int) (36 * d));
            caixa.setLayoutParams(pc);
            caixa.setBackgroundResource(R.drawable.bg_space_icon);

            ImageView icone = new ImageView(activity);
            FrameLayout.LayoutParams pi = new FrameLayout.LayoutParams(
                    (int) (20 * d), (int) (20 * d));
            pi.gravity = Gravity.CENTER;
            icone.setLayoutParams(pi);
            icone.setImageResource(R.drawable.ic_inbox);
            caixa.addView(icone);

            LinearLayout.LayoutParams pm = new LinearLayout.LayoutParams(
                    (int) (36 * d), (int) (36 * d));
            pm.rightMargin = (int) (12 * d);
            caixa.setLayoutParams(pm);

            linha.addView(caixa);
        } else {
            TextView emoji = new TextView(activity);
            LinearLayout.LayoutParams pe = new LinearLayout.LayoutParams(
                    (int) (36 * d), (int) (36 * d));
            pe.rightMargin = (int) (12 * d);
            emoji.setLayoutParams(pe);
            emoji.setBackgroundResource(R.drawable.bg_space_icon);
            emoji.setGravity(Gravity.CENTER);
            emoji.setText(espaco.icone);
            emoji.setTextSize(16f);
            emoji.setIncludeFontPadding(false);
            linha.addView(emoji);
        }

        // ----- Nome e detalhe -----
        LinearLayout textos = new LinearLayout(activity);
        textos.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pt = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textos.setLayoutParams(pt);

        TextView nome = new TextView(activity);
        nome.setText(espaco.nome);
        nome.setTextColor(activity.getResources().getColor(R.color.texto_claro, activity.getTheme()));
        nome.setTextSize(14f);
        nome.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        nome.setSingleLine(true);
        textos.addView(nome);

        int total = memory.contarMensagens(espaco.id);
        String detalhe;
        if (espaco.descricao != null && !espaco.descricao.isEmpty()) {
            detalhe = espaco.descricao;
        } else if (total == 0) {
            detalhe = "Conversa vazia";
        } else {
            detalhe = total + (total == 1 ? " mensagem" : " mensagens");
        }

        TextView sub = new TextView(activity);
        sub.setText(detalhe);
        sub.setTextColor(activity.getResources().getColor(R.color.texto_suave, activity.getTheme()));
        sub.setTextSize(11f);
        sub.setSingleLine(true);
        LinearLayout.LayoutParams ps = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ps.topMargin = (int) (2 * d);
        sub.setLayoutParams(ps);
        textos.addView(sub);

        linha.addView(textos);

        // ----- Sinal de confirmacao -----
        if (aberto) {
            ImageView check = new ImageView(activity);
            LinearLayout.LayoutParams pk = new LinearLayout.LayoutParams(
                    (int) (20 * d), (int) (20 * d));
            pk.leftMargin = (int) (8 * d);
            check.setLayoutParams(pk);
            check.setImageResource(R.drawable.ic_check);
            linha.addView(check);
        }

        return linha;
    }

    // ==================== APOIO ====================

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
