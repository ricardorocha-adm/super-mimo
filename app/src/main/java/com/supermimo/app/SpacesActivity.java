package com.supermimo.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

/**
 * Super MiMo — Tela de Espacos.
 *
 * Mostra todos os espacos, com o MiMo Hub sempre em primeiro.
 * Tocar em um espaco abre a conversa dele. Segurar um espaco criado
 * abre a tela de edicao. O botao "Novo espaco" cria um espaco novo.
 *
 * Versao corrigida: o cabecalho respeita a barra de status do sistema
 * e o botao de novo espaco usa a pilula ciano com texto branco.
 */
public class SpacesActivity extends AppCompatActivity {

    public static final String EXTRA_ABRIR_ESPACO = "abrir_espaco";

    private SpaceStore spaceStore;
    private MemoryStore memory;

    private LinearLayout spacesList;
    private TextView txtSpacesSub, txtSpacesHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_spaces);

        spaceStore = SpaceStore.get(this);
        memory = new MemoryStore(this);

        spacesList = findViewById(R.id.spacesList);
        txtSpacesSub = findViewById(R.id.txtSpacesSub);
        txtSpacesHint = findViewById(R.id.txtSpacesHint);

        ImageView btnBack = findViewById(R.id.btnBackSpaces);
        TextView btnNewSpace = findViewById(R.id.btnNewSpace);

        View navBar = findViewById(R.id.navBar);
        if (navBar != null) {
            new NavBarHelper(this, navBar, NavBarHelper.TAB_SPACES);
        }

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        if (btnNewSpace != null) {
            btnNewSpace.setOnClickListener(v ->
                    startActivity(new Intent(this, SpaceEditActivity.class)));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        montarLista();
    }

    // ==================== LISTA ====================

    private void montarLista() {
        if (spacesList == null) {
            return;
        }

        spacesList.removeAllViews();

        List<Space> espacos = spaceStore.listar();
        String idAtivo = spaceStore.idAtivo();

        int criados = spaceStore.contarCriados();

        if (txtSpacesSub != null) {
            if (criados == 0) {
                txtSpacesSub.setText("Cada assunto no seu lugar");
            } else {
                txtSpacesSub.setText(criados + (criados == 1 ? " espaço criado" : " espaços criados"));
            }
        }

        if (txtSpacesHint != null) {
            txtSpacesHint.setVisibility(criados == 0 ? View.VISIBLE : View.GONE);
        }

        float d = getResources().getDisplayMetrics().density;
        int margem = (int) (12 * d);

        for (int i = 0; i < espacos.size(); i++) {
            final Space espaco = espacos.get(i);

            View item = LayoutInflater.from(this)
                    .inflate(R.layout.item_space, spacesList, false);

            TextView emoji = item.findViewById(R.id.itemSpaceEmoji);
            View iconBox = item.findViewById(R.id.itemSpaceIconBox);
            TextView nome = item.findViewById(R.id.itemSpaceName);
            TextView descricao = item.findViewById(R.id.itemSpaceDesc);
            TextView contagem = item.findViewById(R.id.itemSpaceCount);
            TextView badge = item.findViewById(R.id.itemSpaceBadge);

            // ----- Fundo e icone -----
            if (espaco.ehHub()) {
                item.setBackgroundResource(R.drawable.bg_space_card_hub);
                emoji.setVisibility(View.GONE);
                iconBox.setVisibility(View.VISIBLE);
            } else {
                item.setBackgroundResource(R.drawable.bg_space_card);
                emoji.setVisibility(View.VISIBLE);
                iconBox.setVisibility(View.GONE);
                emoji.setText(espaco.icone);
            }

            // ----- Textos -----
            nome.setText(espaco.nome);

            if (espaco.descricao != null && !espaco.descricao.isEmpty()) {
                descricao.setText(espaco.descricao);
                descricao.setVisibility(View.VISIBLE);
            } else {
                descricao.setVisibility(View.GONE);
            }

            int total = memory.contarMensagens(espaco.id);
            if (total == 0) {
                contagem.setText("Conversa vazia");
            } else {
                contagem.setText(total + (total == 1 ? " mensagem" : " mensagens"));
            }

            // ----- Selo "Aberto" -----
            if (espaco.id.equals(idAtivo)) {
                badge.setVisibility(View.VISIBLE);
            } else {
                badge.setVisibility(View.GONE);
            }

            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            p.topMargin = (i == 0) ? 0 : margem;
            item.setLayoutParams(p);

            // ----- Acoes -----
            item.setOnClickListener(v -> abrirEspaco(espaco));

            item.setOnLongClickListener(v -> {
                if (espaco.ehHub()) {
                    DialogHelper.mostrar(this)
                            .icone(R.drawable.ic_inbox)
                            .titulo("MiMo Hub")
                            .mensagem("Este é o seu ponto de partida: tudo chega por aqui "
                                    + "antes de ser direcionado.\n\n"
                                    + "Ele é fixo e não pode ser renomeado nem apagado.")
                            .positivo("Entendi", null)
                            .exibir();
                    return true;
                }
                abrirEdicao(espaco);
                return true;
            });

            spacesList.addView(item);
        }
    }

    // ==================== ACOES ====================

    /** Abre a conversa do espaco escolhido. */
    private void abrirEspaco(Space espaco) {
        spaceStore.setAtivo(espaco.id);

        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra(EXTRA_ABRIR_ESPACO, espaco.id);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    /** Abre a tela de edicao de um espaco. */
    private void abrirEdicao(Space espaco) {
        Intent i = new Intent(this, SpaceEditActivity.class);
        i.putExtra(SpaceEditActivity.EXTRA_SPACE_ID, espaco.id);
        startActivity(i);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
