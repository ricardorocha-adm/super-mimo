package com.supermimo.app;

import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Super MiMo — Tela de criar e editar espaco.
 *
 * Aqui o usuario escolhe o icone, escreve o nome e, se quiser, uma descricao.
 * A mesma tela serve para criar um espaco novo e para editar um que ja existe.
 * O MiMo Hub nunca chega aqui: ele e fixo.
 *
 * Versao corrigida: os quadradinhos de icone sao criados direto no codigo,
 * sem depender de nenhum arquivo de layout separado. Assim o erro de
 * conversao entre LinearLayout e TextView nao acontece mais.
 */
public class SpaceEditActivity extends AppCompatActivity {

    public static final String EXTRA_SPACE_ID = "space_id";

    private SpaceStore spaceStore;
    private MemoryStore memory;

    private String spaceId = null;
    private String iconeEscolhido = SpaceStore.ICONES[0];

    private TextView txtTitle, txtIconPreview, btnSave, btnDelete;
    private EditText edtName, edtDesc;
    private GridLayout gridIcons;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_space_edit);

        spaceStore = SpaceStore.get(this);
        memory = new MemoryStore(this);

        txtTitle = findViewById(R.id.txtEditSpaceTitle);
        txtIconPreview = findViewById(R.id.txtIconPreview);
        edtName = findViewById(R.id.edtSpaceName);
        edtDesc = findViewById(R.id.edtSpaceDesc);
        gridIcons = findViewById(R.id.gridIcons);
        btnSave = findViewById(R.id.btnSaveSpace);
        btnDelete = findViewById(R.id.btnDeleteSpace);

        ImageView btnBack = findViewById(R.id.btnBackEditSpace);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        spaceId = getIntent().getStringExtra(EXTRA_SPACE_ID);

        carregarEspaco();
        montarGradeDeIcones();
        atualizarPreviaDoIcone();

        btnSave.setOnClickListener(v -> salvar());
        btnDelete.setOnClickListener(v -> confirmarExclusao());
    }

    // ==================== CARREGAR ====================

    private void carregarEspaco() {
        if (spaceId == null || spaceId.isEmpty()) {
            txtTitle.setText("Novo espaço");
            btnSave.setText("Criar espaço");
            btnDelete.setVisibility(View.GONE);
            iconeEscolhido = SpaceStore.ICONES[0];
            return;
        }

        Space espaco = spaceStore.buscar(spaceId);

        if (espaco == null || espaco.ehHub()) {
            // O MiMo Hub nao pode ser editado.
            finish();
            return;
        }

        txtTitle.setText("Editar espaço");
        btnSave.setText("Salvar alterações");
        btnDelete.setVisibility(View.VISIBLE);

        iconeEscolhido = espaco.icone;
        edtName.setText(espaco.nome);
        edtDesc.setText(espaco.descricao);
    }

    // ==================== GRADE DE ICONES ====================

    /**
     * Monta a grade de icones criando cada quadradinho aqui mesmo.
     * Nao usa nenhum arquivo de layout externo.
     */
    private void montarGradeDeIcones() {
        if (gridIcons == null) {
            return;
        }

        gridIcons.removeAllViews();

        int colunas = 6;
        gridIcons.setColumnCount(colunas);
        gridIcons.setRowCount(GridLayout.UNDEFINED);

        int altura = dp(46);
        int margem = dp(5);

        for (int i = 0; i < SpaceStore.ICONES.length; i++) {
            final String emoji = SpaceStore.ICONES[i];
            final boolean escolhido = emoji.equals(iconeEscolhido);

            TextView botao = new TextView(this);
            botao.setText(emoji);
            botao.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            botao.setGravity(Gravity.CENTER);
            botao.setIncludeFontPadding(false);

            if (escolhido) {
                botao.setBackgroundResource(R.drawable.bg_space_icon_pick);
                botao.setAlpha(1.0f);
            } else {
                botao.setBackgroundResource(R.drawable.bg_space_icon);
                botao.setAlpha(0.9f);
            }

            botao.setClickable(true);
            botao.setFocusable(true);

            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = 0;
            p.height = altura;
            p.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            p.setMargins(margem, margem, margem, margem);
            botao.setLayoutParams(p);

            botao.setOnClickListener(v -> {
                iconeEscolhido = emoji;
                atualizarPreviaDoIcone();
                montarGradeDeIcones();
            });

            gridIcons.addView(botao);
        }
    }

    private void atualizarPreviaDoIcone() {
        if (txtIconPreview != null) {
            txtIconPreview.setText(iconeEscolhido);
        }
    }

    private int dp(int valor) {
        float d = getResources().getDisplayMetrics().density;
        return (int) (valor * d + 0.5f);
    }

    // ==================== SALVAR ====================

    private void salvar() {
        String nome = edtName.getText().toString().trim();
        String descricao = edtDesc.getText().toString().trim();

        if (nome.isEmpty()) {
            DialogHelper.mostrar(this)
                    .icone(R.drawable.ic_folder)
                    .titulo("Falta o nome")
                    .mensagem("Dê um nome ao espaço para continuar.\n\n"
                            + "Pode ser algo simples, como Trabalho, Viagem ou Estudos.")
                    .positivo("Entendi", null)
                    .exibir();
            return;
        }

        if (spaceStore.nomeRepetido(nome, spaceId)) {
            DialogHelper.mostrar(this)
                    .icone(R.drawable.ic_folder)
                    .titulo("Nome já usado")
                    .mensagem("Você já tem um espaço com o nome \"" + nome + "\".\n\n"
                            + "Escolha outro nome para não confundir as conversas.")
                    .positivo("Entendi", null)
                    .exibir();
            return;
        }

        if (spaceId == null || spaceId.isEmpty()) {
            Space novo = spaceStore.criar(nome, iconeEscolhido, descricao);
            Toast.makeText(this, "Espaço \"" + novo.nome + "\" criado", Toast.LENGTH_SHORT).show();
        } else {
            boolean ok = spaceStore.atualizar(spaceId, nome, iconeEscolhido, descricao);
            if (!ok) {
                Toast.makeText(this, "Não consegui salvar agora.", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, "Espaço atualizado", Toast.LENGTH_SHORT).show();
        }

        finish();
    }

    // ==================== APAGAR ====================

    private void confirmarExclusao() {
        final Space espaco = spaceStore.buscar(spaceId);

        if (espaco == null || espaco.ehHub()) {
            return;
        }

        int total = memory.contarMensagens(espaco.id);

        String mensagem;
        if (total == 0) {
            mensagem = "O espaço \"" + espaco.nome + "\" será apagado.\n\n"
                    + "Ele está vazio, então nada será perdido.";
        } else {
            mensagem = "O espaço \"" + espaco.nome + "\" será apagado junto com "
                    + total + (total == 1 ? " mensagem" : " mensagens") + " da conversa dele.\n\n"
                    + "Não é possível desfazer. Deseja continuar?";
        }

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_folder)
                .titulo("Apagar espaço")
                .mensagem(mensagem)
                .positivo("Apagar", () -> apagarEspaco(espaco))
                .negativo("Cancelar", null)
                .exibir();
    }

    private void apagarEspaco(Space espaco) {
        try {
            memory.apagarConversaDoEspaco(espaco.id);
            spaceStore.apagar(espaco.id);
            Toast.makeText(this, "Espaço apagado", Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui apagar agora.", Toast.LENGTH_SHORT).show();
        }
    }
}
