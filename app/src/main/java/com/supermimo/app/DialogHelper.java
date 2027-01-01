package com.supermimo.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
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
import android.widget.TextView;

/**
 * Padrao unico de caixas de aviso do Super MiMo.
 *
 * Todo dialogo do app nasce daqui: fundo azul profundo, borda ciana fina,
 * cantos arredondados, icone no titulo, texto com respiro e botoes pilula.
 *
 * REGRA DE COMPORTAMENTO:
 *  - Tocar fora da caixa NAO fecha. Assim o aviso nao se perde por engano.
 *  - O botao "voltar" do celular fecha. E uma saida de emergencia, para
 *    o usuario nunca ficar preso dentro de uma caixa.
 *  - Os botoes da caixa sempre fecham.
 *
 * Uso basico:
 *
 *   DialogHelper.aviso(this, "Espacos", "Texto do aviso.");
 *
 * Com acoes:
 *
 *   DialogHelper.mostrar(this)
 *       .icone(R.drawable.ic_radar)
 *       .titulo("Radar MiMo")
 *       .mensagem("Texto aqui.")
 *       .positivo("Entendi", null)
 *       .negativo("Agora nao", null)
 *       .exibir();
 *
 * Qualquer nova caixa de aviso do app deve usar esta classe.
 */
public class DialogHelper {

    /** Acao executada quando o usuario toca em um botao. */
    public interface Acao {
        void executar();
    }

    /** Acao executada quando o usuario escolhe um item da lista. */
    public interface AcaoLista {
        void executar(int posicao);
    }

    private final Activity activity;
    private int icone = 0;
    private String titulo = "";
    private String mensagem = "";

    private String textoPositivo;
    private Acao acaoPositiva;

    private String textoNegativo;
    private Acao acaoNegativa;

    private String textoNeutro;
    private Acao acaoNeutra;

    private String[] itens;
    private AcaoLista acaoLista;

    private boolean fecharAoTocarFora = false;
    private boolean fecharNoBotaoVoltar = true;

    private DialogHelper(Activity activity) {
        this.activity = activity;
    }

    // ==================== ENTRADAS RAPIDAS ====================

    /** Caixa simples de aviso, com um unico botao "Entendi". */
    public static void aviso(Activity activity, String titulo, String mensagem) {
        mostrar(activity)
                .icone(R.drawable.ic_radar)
                .titulo(titulo)
                .mensagem(mensagem)
                .positivo("Entendi", null)
                .exibir();
    }

    /** Caixa simples com icone e botao personalizados. */
    public static void aviso(Activity activity, int icone, String titulo,
                             String mensagem, String textoBotao) {
        mostrar(activity)
                .icone(icone)
                .titulo(titulo)
                .mensagem(mensagem)
                .positivo(textoBotao, null)
                .exibir();
    }

    /** Inicia a montagem de uma caixa personalizada. */
    public static DialogHelper mostrar(Activity activity) {
        return new DialogHelper(activity);
    }

    // ==================== MONTAGEM ====================

    public DialogHelper icone(int drawableRes) {
        this.icone = drawableRes;
        return this;
    }

    public DialogHelper titulo(String texto) {
        this.titulo = texto == null ? "" : texto;
        return this;
    }

    public DialogHelper mensagem(String texto) {
        this.mensagem = texto == null ? "" : texto;
        return this;
    }

    public DialogHelper positivo(String texto, Acao acao) {
        this.textoPositivo = texto;
        this.acaoPositiva = acao;
        return this;
    }

    public DialogHelper negativo(String texto, Acao acao) {
        this.textoNegativo = texto;
        this.acaoNegativa = acao;
        return this;
    }

    public DialogHelper neutro(String texto, Acao acao) {
        this.textoNeutro = texto;
        this.acaoNeutra = acao;
        return this;
    }

    public DialogHelper lista(String[] opcoes, AcaoLista acao) {
        this.itens = opcoes;
        this.acaoLista = acao;
        return this;
    }

    /**
     * Permite fechar tocando fora da caixa.
     * O padrao do Super MiMo e false: tocar fora nao fecha.
     */
    public DialogHelper fecharAoTocarFora(boolean valor) {
        this.fecharAoTocarFora = valor;
        return this;
    }

    /**
     * Permite fechar no botao "voltar" do celular.
     * O padrao e true, para o usuario nunca ficar preso.
     */
    public DialogHelper fecharNoBotaoVoltar(boolean valor) {
        this.fecharNoBotaoVoltar = valor;
        return this;
    }

    // ==================== EXIBICAO ====================

    /** Monta e mostra a caixa. Devolve o dialogo, caso precise fechar depois. */
    public Dialog exibir() {
        if (activity == null || activity.isFinishing()) {
            return null;
        }

        try {
            final Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            View raiz = LayoutInflater.from(activity)
                    .inflate(R.layout.dialog_mimo, null, false);

            // ----- Cabecalho -----
            FrameLayout caixaIcone = raiz.findViewById(R.id.dialogIconBox);
            ImageView imagemIcone = raiz.findViewById(R.id.dialogIcon);
            TextView viewTitulo = raiz.findViewById(R.id.dialogTitle);
            TextView viewMensagem = raiz.findViewById(R.id.dialogMessage);

            if (icone != 0) {
                imagemIcone.setImageResource(icone);
                caixaIcone.setVisibility(View.VISIBLE);
            } else {
                caixaIcone.setVisibility(View.GONE);
            }

            if (titulo.isEmpty()) {
                viewTitulo.setVisibility(View.GONE);
            } else {
                viewTitulo.setText(titulo);
                viewTitulo.setVisibility(View.VISIBLE);
            }

            if (mensagem.isEmpty()) {
                viewMensagem.setVisibility(View.GONE);
            } else {
                viewMensagem.setText(mensagem);
                viewMensagem.setVisibility(View.VISIBLE);
            }

            // ----- Lista de opcoes -----
            LinearLayout caixaLista = raiz.findViewById(R.id.dialogList);
            if (itens != null && itens.length > 0) {
                montarLista(caixaLista, dialog);
                caixaLista.setVisibility(View.VISIBLE);
            } else {
                caixaLista.setVisibility(View.GONE);
            }

            // ----- Botoes -----
            TextView botaoNegativo = raiz.findViewById(R.id.dialogNegative);
            TextView botaoNeutro = raiz.findViewById(R.id.dialogNeutral);
            TextView botaoPositivo = raiz.findViewById(R.id.dialogPositive);

            configurarBotao(botaoNegativo, textoNegativo, acaoNegativa, dialog);
            configurarBotao(botaoNeutro, textoNeutro, acaoNeutra, dialog);
            configurarBotao(botaoPositivo, textoPositivo, acaoPositiva, dialog);

            dialog.setContentView(raiz);

            // Tocar fora nao fecha. O botao "voltar" do celular continua funcionando,
            // para o usuario nunca ficar preso.
            dialog.setCancelable(fecharNoBotaoVoltar || fecharAoTocarFora);
            dialog.setCanceledOnTouchOutside(fecharAoTocarFora);

            Window janela = dialog.getWindow();
            if (janela != null) {
                janela.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                janela.setGravity(Gravity.CENTER);
                janela.setLayout(larguraDaTela(activity), ViewGroup.LayoutParams.WRAP_CONTENT);
                janela.setDimAmount(0.72f);
            }

            dialog.show();
            return dialog;

        } catch (Exception e) {
            return null;
        }
    }

    private void configurarBotao(final TextView botao, String texto,
                                 final Acao acao, final Dialog dialog) {
        if (texto == null || texto.trim().isEmpty()) {
            botao.setVisibility(View.GONE);
            return;
        }

        botao.setText(texto);
        botao.setVisibility(View.VISIBLE);
        botao.setOnClickListener(v -> {
            try {
                dialog.dismiss();
            } catch (Exception ignored) {
            }
            if (acao != null) {
                acao.executar();
            }
        });
    }

    private void montarLista(LinearLayout caixa, final Dialog dialog) {
        caixa.removeAllViews();
        final Context context = activity;
        float densidade = context.getResources().getDisplayMetrics().density;
        int margem = (int) (8 * densidade);
        int paddingH = (int) (16 * densidade);
        int paddingV = (int) (13 * densidade);

        for (int i = 0; i < itens.length; i++) {
            final int posicao = i;

            TextView item = new TextView(context);
            item.setText(itens[i]);
            item.setTextColor(Color.parseColor("#DCE8F2"));
            item.setTextSize(14f);
            item.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            item.setBackgroundResource(R.drawable.bg_dialog_item);
            item.setPadding(paddingH, paddingV, paddingH, paddingV);
            item.setClickable(true);
            item.setFocusable(true);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = (i == 0) ? 0 : margem;
            item.setLayoutParams(params);

            item.setOnClickListener(v -> {
                try {
                    dialog.dismiss();
                } catch (Exception ignored) {
                }
                if (acaoLista != null) {
                    acaoLista.executar(posicao);
                }
            });

            caixa.addView(item);
        }
    }

    /** Largura da caixa: quase a tela toda, com respiro nas laterais. */
    private static int larguraDaTela(Context context) {
        try {
            android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
            int largura = (int) (dm.widthPixels * 0.90f);
            int maxima = (int) (460 * dm.density);
            return Math.min(largura, maxima);
        } catch (Exception e) {
            return ViewGroup.LayoutParams.MATCH_PARENT;
        }
    }
}
