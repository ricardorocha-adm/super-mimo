package com.supermimo.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Tela de exportacao do backup.
 *
 * Um lugar so, claro e no visual do app, com o estado atual a vista e dois
 * botoes grandes. Usa o ExportacaoPainel, que e o caminho ja testado e
 * aprovado pelo Ricardo.
 */
public class ExportarActivity extends AppCompatActivity {

    private static final Locale PT_BR = new Locale("pt", "BR");

    private ExportacaoPainel painel;
    private TextView txtPasta, txtAuto, txtUltima;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        painel = new ExportacaoPainel(this);
        montarTela();
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarEstado();
    }

    @Override
    protected void onDestroy() {
        if (painel != null) painel.fechar();
        super.onDestroy();
    }

    private void montarTela() {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(ContextCompat.getColor(this, R.color.bg_dark));
        raiz.setFitsSystemWindows(true);
        raiz.setPadding(dp(18), dp(18), dp(18), dp(18));

        // Cabecalho
        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);

        TextView voltar = new TextView(this);
        voltar.setText("‹");
        voltar.setTextColor(ContextCompat.getColor(this, R.color.ciano));
        voltar.setTextSize(28);
        voltar.setPadding(0, 0, dp(14), 0);
        voltar.setOnClickListener(v -> finish());
        topo.addView(voltar);

        LinearLayout titulos = new LinearLayout(this);
        titulos.setOrientation(LinearLayout.VERTICAL);

        TextView titulo = new TextView(this);
        titulo.setText("Exportar backup");
        titulo.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
        titulo.setTextSize(24);
        titulo.setTypeface(titulo.getTypeface(), Typeface.BOLD);
        titulos.addView(titulo);

        TextView sub = new TextView(this);
        sub.setText("Seus dados guardados fora do app");
        sub.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        sub.setTextSize(13);
        titulos.addView(sub);

        topo.addView(titulos);
        raiz.addView(topo);

        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lps.topMargin = dp(18);
        scroll.setLayoutParams(lps);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout corpo = new LinearLayout(this);
        corpo.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(corpo);

        // Cartao de estado
        LinearLayout estado = new LinearLayout(this);
        estado.setOrientation(LinearLayout.VERTICAL);
        estado.setBackgroundResource(R.drawable.bg_dialog_panel);
        LinearLayout.LayoutParams lpe = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpe.bottomMargin = dp(18);
        estado.setLayoutParams(lpe);
        estado.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView rotuloEstado = new TextView(this);
        rotuloEstado.setText("Como está agora");
        rotuloEstado.setTextColor(ContextCompat.getColor(this, R.color.ciano));
        rotuloEstado.setTextSize(12);
        rotuloEstado.setTypeface(rotuloEstado.getTypeface(), Typeface.BOLD);
        estado.addView(rotuloEstado);

        txtPasta = linha(estado);
        txtAuto = linha(estado);
        txtUltima = linha(estado);

        corpo.addView(estado);

        // Botoes grandes
        corpo.addView(botao("Exportar agora", true, () -> painel.abrirMenuExportacao()));

        TextView espaco = new TextView(this);
        espaco.setHeight(dp(10));
        corpo.addView(espaco);

        corpo.addView(botao("Programar exportação", false, () -> painel.abrirMenuProgramacao()));

        // Explicacao
        TextView ajuda = new TextView(this);
        LinearLayout.LayoutParams lpa = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpa.topMargin = dp(18);
        ajuda.setLayoutParams(lpa);
        ajuda.setText("O backup é salvo em um único arquivo, sempre com o mesmo nome. "
                + "A cada exportação o arquivo anterior é substituído, para não criar "
                + "uma pilha de arquivos repetidos.\n\n"
                + "Escolha uma pasta dentro de Documentos, e não a raiz do aparelho.");
        ajuda.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        ajuda.setTextSize(12);
        ajuda.setLineSpacing(dp(2), 1f);
        corpo.addView(ajuda);

        raiz.addView(scroll);
        setContentView(raiz);
    }

    private TextView linha(LinearLayout pai) {
        TextView t = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        t.setLayoutParams(lp);
        t.setText("");
        t.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
        t.setTextSize(14);
        pai.addView(t);
        return t;
    }

    private TextView botao(String rotulo, boolean cheio, Runnable acao) {
        TextView b = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        b.setLayoutParams(lp);
        b.setText(rotulo);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(15);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        if (cheio) {
            b.setTextColor(Color.parseColor("#052430"));
            b.setBackgroundResource(R.drawable.bg_pill_cyan_filled);
        } else {
            b.setTextColor(ContextCompat.getColor(this, R.color.ciano));
            b.setBackgroundResource(R.drawable.bg_pill_cyan_ghost);
        }
        b.setOnClickListener(v -> acao.run());
        return b;
    }

    private void atualizarEstado() {
        txtPasta.setText("Pasta: " + PastaBackupHelper.nomeDaPasta(this));
        txtAuto.setText("Automático: " + nomeDaFrequencia(frequenciaAtual()));
        txtUltima.setText("Última exportação: " + dataDaUltima());
    }

    private int frequenciaAtual() {
        try {
            Method m = BackupExportHelper.class.getMethod("frequencia", Context.class);
            Object r = m.invoke(null, (Context) this);
            if (r instanceof Integer) return (Integer) r;
        } catch (Exception ignored) {
        }
        return 0;
    }

    private String nomeDaFrequencia(int f) {
        if (f == 1) return "Todo dia";
        if (f == 2) return "Toda semana";
        return "Somente quando eu tocar";
    }

    private String dataDaUltima() {
        try {
            Method m = BackupExportHelper.class.getMethod("ultimaExportacao", Context.class);
            Object r = m.invoke(null, (Context) this);
            if (r instanceof Long && (Long) r > 0L) {
                return new SimpleDateFormat("dd/MM/yyyy HH:mm", PT_BR).format(new Date((Long) r));
            }
        } catch (Exception ignored) {
        }
        return "nunca";
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
