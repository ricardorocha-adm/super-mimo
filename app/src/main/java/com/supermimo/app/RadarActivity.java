package com.supermimo.app;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Tela do Radar MiMo: mostra as notificacoes capturadas no celular.
 *
 * Nao confundir com a Linha do tempo (HistoryActivity), que mostra as
 * conversas do MiMo. Aqui aparecem as NOTIFICACOES que chegaram no aparelho.
 *
 * A leitura dos itens e feita por reflexao de proposito: assim esta tela
 * compila sempre, mesmo que o NotificationHelper mude de visibilidade.
 */
public class RadarActivity extends AppCompatActivity {

    private static final Locale PT_BR = new Locale("pt", "BR");

    private LinearLayout corpo;
    private TextView subtitulo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        montarTela();
    }

    @Override
    protected void onResume() {
        super.onResume();
        carregar();
    }

    private void montarTela() {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(ContextCompat.getColor(this, R.color.bg_dark));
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
        titulo.setText("Radar MiMo");
        titulo.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
        titulo.setTextSize(24);
        titulo.setTypeface(titulo.getTypeface(), Typeface.BOLD);
        titulos.addView(titulo);

        subtitulo = new TextView(this);
        subtitulo.setText("");
        subtitulo.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        subtitulo.setTextSize(13);
        titulos.addView(subtitulo);

        topo.addView(titulos);
        raiz.addView(topo);

        // Lista rolavel
        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lps.topMargin = dp(16);
        scroll.setLayoutParams(lps);
        scroll.setVerticalScrollBarEnabled(false);

        corpo = new LinearLayout(this);
        corpo.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(corpo);

        raiz.addView(scroll);
        setContentView(raiz);
    }

    // ==================== CONTEUDO ====================

    private void carregar() {
        corpo.removeAllViews();

        boolean ativo = false;
        try {
            ativo = NotificationHelper.temPermissao(this);
        } catch (Exception ignored) {
        }

        if (!ativo) {
            subtitulo.setText("Desligado");
            cartaoTexto("O Radar está desligado.",
                    "Autorize o Super MiMo a ler as notificações e eu passo a guardar um resumo de tudo que chega no seu celular.");
            acao("Ativar o Radar", () -> {
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (Exception e) {
                    finish();
                }
            });
            return;
        }

        List<?> itens = obterItens();
        int total = itens.size();

        if (total == 0) {
            int contagem = 0;
            try {
                contagem = NotificationHelper.contar(this);
            } catch (Exception ignored) {
            }
            subtitulo.setText("Ligado");
            if (contagem > 0) {
                cartaoTexto("Radar ligado.",
                        "Capturou " + contagem + (contagem == 1 ? " notificação" : " notificações")
                                + ". A lista detalhada não pôde ser lida nesta versão.");
            } else {
                cartaoTexto("Radar ligado.",
                        "Nenhuma notificação capturada ainda. Assim que chegar algo no seu celular, aparece aqui.");
            }
            rodapePrivacidade();
            return;
        }

        subtitulo.setText("Ligado • " + total + (total == 1 ? " notificação" : " notificações"));

        for (Object item : itens) {
            corpo.addView(cartaoNotificacao(item));
        }

        rodapePrivacidade();
    }

    private View cartaoNotificacao(Object item) {
        String app = campoTexto(item, "app");
        String titulo = campoTexto(item, "titulo");
        String texto = campoTexto(item, "texto");
        long quando = campoLong(item, "quando");

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_agenda_item);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setPadding(dp(14), dp(13), dp(14), dp(13));

        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        linha.setGravity(Gravity.CENTER_VERTICAL);

        TextView nomeApp = new TextView(this);
        nomeApp.setText(app.isEmpty() ? "Notificação" : app);
        nomeApp.setTextColor(ContextCompat.getColor(this, R.color.ciano));
        nomeApp.setTextSize(12);
        nomeApp.setTypeface(nomeApp.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams lpn = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        linha.addView(nomeApp, lpn);

        TextView hora = new TextView(this);
        hora.setText(quando > 0 ? new SimpleDateFormat("dd/MM HH:mm", PT_BR).format(new Date(quando)) : "");
        hora.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        hora.setTextSize(11);
        linha.addView(hora);

        card.addView(linha);

        if (!titulo.isEmpty()) {
            TextView t = new TextView(this);
            LinearLayout.LayoutParams lpt = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpt.topMargin = dp(6);
            t.setLayoutParams(lpt);
            t.setText(titulo);
            t.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
            t.setTextSize(14);
            t.setTypeface(t.getTypeface(), Typeface.BOLD);
            card.addView(t);
        }

        if (!texto.isEmpty()) {
            TextView d = new TextView(this);
            LinearLayout.LayoutParams lpd = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpd.topMargin = dp(3);
            d.setLayoutParams(lpd);
            d.setText(texto);
            d.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
            d.setTextSize(13);
            d.setMaxLines(4);
            card.addView(d);
        }

        return card;
    }

    private void cartaoTexto(String titulo, String texto) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_dialog_panel);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView t = new TextView(this);
        t.setText(titulo);
        t.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
        t.setTextSize(16);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        card.addView(t);

        TextView d = new TextView(this);
        LinearLayout.LayoutParams lpd = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpd.topMargin = dp(6);
        d.setLayoutParams(lpd);
        d.setText(texto);
        d.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        d.setTextSize(13);
        d.setLineSpacing(dp(2), 1f);
        card.addView(d);

        corpo.addView(card);
    }

    private void acao(String rotulo, Runnable aoTocar) {
        TextView b = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
        lp.bottomMargin = dp(12);
        b.setLayoutParams(lp);
        b.setText(rotulo);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(14);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setTextColor(Color.parseColor("#052430"));
        b.setBackgroundResource(R.drawable.bg_pill_cyan_filled);
        b.setPadding(dp(24), 0, dp(24), 0);
        b.setOnClickListener(v -> aoTocar.run());
        corpo.addView(b);
    }

    private void rodapePrivacidade() {
        TextView rodape = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        rodape.setLayoutParams(lp);
        rodape.setText("Tudo fica guardado apenas no seu celular. Códigos de verificação e senhas aparecem escondidos.");
        rodape.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        rodape.setTextSize(11);
        rodape.setLineSpacing(dp(2), 1f);
        corpo.addView(rodape);
    }

    // ==================== LEITURA SEGURA (REFLEXAO) ====================

    private List<?> obterItens() {
        try {
            java.lang.reflect.Method m =
                    NotificationHelper.class.getMethod("listar", Context.class);
            Object r = m.invoke(null, (Context) this);
            if (r instanceof List) {
                return (List<?>) r;
            }
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    private String campoTexto(Object objeto, String nome) {
        try {
            java.lang.reflect.Field f = objeto.getClass().getField(nome);
            Object v = f.get(objeto);
            return v == null ? "" : String.valueOf(v).trim();
        } catch (Exception e) {
            return "";
        }
    }

    private long campoLong(Object objeto, String nome) {
        try {
            java.lang.reflect.Field f = objeto.getClass().getField(nome);
            return f.getLong(objeto);
        } catch (Exception e) {
            return 0L;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
